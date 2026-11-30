package feralmod.modules;

import feralmod.Feralmod;
import feralmod.spawnproof.Navigation;
import feralmod.spawnproof.Region;
import feralmod.spawnproof.PlacementPolicy;
import feralmod.spawnproof.DebugReport;
import feralmod.spawnproof.PlacementEngine;
import feralmod.spawnproof.CoverageLedger;
import dev.phonk.event.impl.entity.player.TickEvent;
import feralmod.compat.settings.*;
import feralmod.compat.Module;
import feralmod.compat.InvUtils;
import dev.phonk.event.system.Subscribe;
import dev.phonk.event.impl.network.PacketEvent;
import net.minecraft.network.packet.s2c.play.BlockUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.ChunkDeltaUpdateS2CPacket;
import net.minecraft.block.*;
import net.minecraft.block.enums.SlabType;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.*;
import net.minecraft.world.RaycastContext;

import java.util.*;

/** Incremental surface scanner with route-level exclusion between navigation and capping. */
public final class AdvancedSpawnProofer extends Module {
    private final SettingGroup terrainSettings = settings.createGroup("Navigation Terrain");
    private final Setting<Boolean> navigationBreak = terrainSettings.add(new BoolSetting.Builder().name("allow-breaking")
        .description("Allow Baritone to break terrain to reach work. Destructive: test in a disposable world.").defaultValue(true).build());
    private final Setting<Boolean> navigationBuild = terrainSettings.add(new BoolSetting.Builder().name("allow-building")
        .description("Allow Baritone to bridge/pillar using navigation blocks.").defaultValue(true).build());
    private final Setting<Boolean> liquidSafety = terrainSettings.add(new BoolSetting.Builder().name("liquid-safety")
        .description("Reject fluid-filled viewpoints; strict adjacent-liquid mining checks and no building into fluids. Not a no-swimming guarantee.").defaultValue(true).build());
    private final Setting<List<Block>> navigationBlocks = terrainSettings.add(new BlockListSetting.Builder().name("navigation-blocks")
        .description("Full opaque blocks Baritone may consume for bridges/pillars; stock hotbar/inventory as Baritone requires.")
        .defaultValue(Blocks.COBBLESTONE, Blocks.DIRT, Blocks.NETHERRACK, Blocks.GLOWSTONE, Blocks.SEA_LANTERN, Blocks.SHROOMLIGHT)
        .filter(b -> b.getDefaultState().isOpaqueFullCube()).build());
    public enum Method { Cover, Lighting }
    private final Setting<Method> method = settings.getDefaultGroup().add(new EnumSetting.Builder<Method>()
        .name("method").description("Cover dry surfaces or illuminate them with block light.").defaultValue(Method.Cover).build());
    private final SettingGroup lightingSettings = settings.createGroup("Lighting");
    private final Setting<List<Block>> lightBlocks = lightingSettings.add(new BlockListSetting.Builder().name("light-blocks")
        .description("Floor torches and supported always-lit solid blocks; hotbar/offhand only.").defaultValue(Blocks.TORCH)
        .filter(AdvancedSpawnProofer::supportedLight).build());
    private final Setting<Integer> minimumLight = lightingSettings.add(new IntSetting.Builder().name("minimum-block-light")
        .description("Dry surfaces below this block-light level need lighting; sunlight does not count.").defaultValue(8).range(1,15).build());
    private final Setting<Integer> spacing = lightingSettings.add(new IntSetting.Builder().name("preferred-spacing")
        .description("Soft distance preference between lights; dark pockets may receive closer lights.").defaultValue(10).range(1,20).build());
    private final LinkedHashSet<BlockPos> lightPositions = new LinkedHashSet<>();
    private final LinkedHashSet<BlockPos> relightJobs = new LinkedHashSet<>();
    private int relightCursor, lightSettlingUntil;
    private int globalRelightCursor = -1;
    private boolean finalLightVerification;
    private final feralmod.spawnproof.RouteLightingPolicy routeLighting = new feralmod.spawnproof.RouteLightingPolicy();
    private List<BlockPos> activeViewpoints = List.of();
    private final Map<BlockPos, Integer> settlingLights = new HashMap<>();
    private final Map<BlockPos, Double> localScores = new HashMap<>();
    private int scoreTick = -1;
    public final Setting<feralmod.compat.Keybind> setPos1 = settings.createGroup("Position Hotkeys").add(new KeybindSetting.Builder()
        .name("set-pos-1").description("Save support block below your feet as corner 1, even while disabled.").build());
    public final Setting<feralmod.compat.Keybind> setPos2 = settings.getGroup("Position Hotkeys").add(new KeybindSetting.Builder()
        .name("set-pos-2").description("Save support block below your feet as corner 2, even while disabled.").build());

    public void captureCorner(boolean first) {
        if (mc.player == null) return;
        BlockPos support = mc.player.getBlockPos().down();
        if (isActive()) toggle();
        (first ? x1 : x2).set(support.getX());
        (first ? y1 : y2).set(support.getY());
        (first ? z1 : z2).set(support.getZ());
        info("Position %d support: %s", first ? 1 : 2, support.toShortString());
    }
    public enum Phase { SCAN_LOCAL, SERVICE_LOCAL_CANDIDATES, PREPARE_PLACEMENTS, WAIT_CONFIRMATIONS, NAVIGATE_TO_PLACEMENT, NAVIGATE_TO_UNCHECKED_REGION, COMPLETE, INCOMPLETE }
    private final Setting<Boolean> pathfinding = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("pathfinding").description("Travel with Baritone; off continuously caps nearby surfaces as you walk.").defaultValue(true).build());
    private final Setting<Integer> batch = settings.getDefaultGroup().add(new IntSetting.Builder()
        .name("placements-per-batch").description("Maximum independent rotation/interaction requests per safe batch; one is recommended.").defaultValue(1).range(1, 4).build());
    private final Setting<Integer> maxPending = settings.getDefaultGroup().add(new IntSetting.Builder()
        .name("max-pending").description("Maximum caps awaiting server confirmation.").defaultValue(4).range(1, 16).build());
    private final PlacementEngine engine = new PlacementEngine();
    private final feralmod.spawnproof.PlacementSchedule placementSchedule = new feralmod.spawnproof.PlacementSchedule();
    private static final int TARGET_LIMIT = 8192;
    private CoverageLedger coverage;
    private Phase phase = Phase.SCAN_LOCAL;
    private int coverageCursor;
    private int explorationCursor;
    private BlockPos explorationNearest;
    private double explorationDistance;
    private final Map<BlockPos, Integer> deferred = new HashMap<>();
    private final java.util.concurrent.ConcurrentLinkedQueue<BlockPos> updates = new java.util.concurrent.ConcurrentLinkedQueue<>();
    private final java.util.concurrent.atomic.AtomicInteger updateCount = new java.util.concurrent.atomic.AtomicInteger();
    private final SettingGroup regionSettings = settings.createGroup("Region (Support Blocks)");
    private final Setting<Integer> x1 = coordinate("x1", regionSettings), y1 = coordinate("y1", regionSettings), z1 = coordinate("z1", regionSettings);
    private final Setting<Integer> x2 = coordinate("x2", regionSettings), y2 = coordinate("y2", regionSettings), z2 = coordinate("z2", regionSettings);
    private final Setting<List<Block>> blocks = settings.getDefaultGroup().add(new BlockListSetting.Builder()
        .name("blocks").description("Allowed caps, tried in list order; uses hotbar or offhand supplies.")
        .defaultValue(Blocks.STONE_SLAB).filter(AdvancedSpawnProofer::supported).build());
    private final Setting<Integer> delay = settings.getDefaultGroup().add(new IntSetting.Builder()
        .name("place-delay").description("Minimum client ticks between bounded printer batches.").defaultValue(4).range(1, 40).build());
    private final Setting<Double> range = settings.getDefaultGroup().add(new DoubleSetting.Builder()
        .name("place-range").description("Maximum reach; actual player interaction reach is also enforced.").defaultValue(4.5).range(1.0, 4.5).build());
    private final Setting<Integer> budget = settings.getDefaultGroup().add(new IntSetting.Builder()
        .name("scan-budget").description("Maximum support cells inspected each tick.").defaultValue(2048).range(64, 16384).build());
    private final Setting<Boolean> rotate = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("rotate").description("Use Phonkware's ordered server rotations; off requires manually aiming at the support.").defaultValue(true).build());
    private final Setting<Boolean> debug = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("debug").description("Write a Markdown run report to generated/feralmod when the module deactivates.").defaultValue(false).build());

    private Navigation navigation;
    private ClientWorld runWorld;
    private Region region;
    private String configuration, status = "Idle";
    private long cursor, volume, passPlaced, confirmed, outside;
    private int tick, nextPlacement, generation, passes, routeAttempts;
    private final LinkedHashSet<BlockPos> targets = new LinkedHashSet<>();
    private final Set<Long> unknownChunks = new HashSet<>();
    private final Set<Long> failedChunks = new HashSet<>();
    private final Set<BlockPos> unresolved = new HashSet<>();
    private final Set<BlockPos> dirty = new HashSet<>();
    private final Set<BlockPos> outsideSupports = new HashSet<>();
    private final Map<BlockPos, Integer> attempts = new HashMap<>();
    private final Map<BlockPos, Integer> capCycles = new HashMap<>();
    private BlockPos target;
    private static final class PendingPlacement {
        final int since;
        final feralmod.spawnproof.PlacementAttempt timing;
        volatile BlockState desired, server;
        PendingPlacement(int since) { this.since = since; timing = new feralmod.spawnproof.PlacementAttempt(since); }
    }
    private record PlacementResult(int generation, BlockPos support, PlacementEngine.Outcome outcome) {}
    private final java.util.ArrayDeque<PlacementResult> placementResults = new java.util.ArrayDeque<>();
    private final Map<BlockPos, Integer> localFailures = new HashMap<>();
    private final Set<BlockPos> rejectedViewpoints = new HashSet<>();
    private final Map<BlockPos, PendingPlacement> pending = new java.util.concurrent.ConcurrentHashMap<>();
    private BlockPos lastRoute;
    private DebugReport debugReport;
    private String deactivationReason = "Module deactivated";

    public AdvancedSpawnProofer() {
        super(Feralmod.CATEGORY, "advanced-spawn-proofer", "Caps spawnable surfaces as you walk, optionally travelling with Baritone.");
    }

    private Setting<Integer> coordinate(String name, SettingGroup group) {
        return group.add(new IntSetting.Builder().name(name).description("Inclusive support-block coordinate; cap is placed above it.")
            .defaultValue(0).noSlider().build());
    }

    private static boolean supported(Block block) {
        return block instanceof SlabBlock || block instanceof CarpetBlock || block instanceof ButtonBlock;
    }
    private static boolean supportedLight(Block block) {
        return block == Blocks.TORCH || block == Blocks.SOUL_TORCH || block == Blocks.GLOWSTONE
            || block == Blocks.SEA_LANTERN || block == Blocks.SHROOMLIGHT || block == Blocks.JACK_O_LANTERN
            || block == Blocks.OCHRE_FROGLIGHT || block == Blocks.VERDANT_FROGLIGHT || block == Blocks.PEARLESCENT_FROGLIGHT;
    }
    private boolean lighting() { return method.get() == Method.Lighting; }
    private List<Block> materials() { return lighting() ? lightBlocks.get() : blocks.get(); }

    private String configuration() {
        return List.of(x1.get(), y1.get(), z1.get(), x2.get(), y2.get(), z2.get(), materials().toString(), pathfinding.get(), method.get(), minimumLight.get(), spacing.get(),
            navigationBreak.get(), navigationBuild.get(), liquidSafety.get(), navigationBlocks.get().toString()).toString();
    }

    @Override public void onActivate() {
        generation++;
        placementSchedule.reset();
        lightPositions.clear(); relightJobs.clear(); relightCursor = lightSettlingUntil = 0;
        globalRelightCursor = -1; finalLightVerification = false;
        routeLighting.reset(); activeViewpoints = List.of();
        settlingLights.clear(); localScores.clear(); scoreTick = -1;
        placementResults.clear(); localFailures.clear(); rejectedViewpoints.clear();
        engine.cancel(); deferred.clear(); updates.clear(); updateCount.set(0); coverageCursor = explorationCursor = 0;
        explorationNearest = null; explorationDistance = Double.POSITIVE_INFINITY;
        targets.clear(); unknownChunks.clear(); failedChunks.clear(); unresolved.clear(); dirty.clear();
        attempts.clear(); capCycles.clear(); outsideSupports.clear();
        cursor = confirmed = passPlaced = outside = 0;
        tick = nextPlacement = passes = routeAttempts = 0;
        target = lastRoute = null;
        pending.clear();
        deactivationReason = "Manual toggle or external module deactivation";
        debugReport = debug.get() ? new DebugReport() : null;
        if (debugReport != null) {
            debugReport.detail("Version", net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("feralmod")
                .map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse("unknown"));
            debugReport.detail("Environment", "Minecraft=" + net.minecraft.SharedConstants.getGameVersion().name()
                + ", Java=" + System.getProperty("java.version") + ", OS=" + System.getProperty("os.name"));
            debugReport.detail("Loaded mods", net.fabricmc.loader.api.FabricLoader.getInstance().getAllMods().stream()
                .map(mod -> mod.getMetadata().getId() + "=" + mod.getMetadata().getVersion().getFriendlyString()).sorted().toList());
            debugReport.detail("Configuration", configuration());
            debugReport.detail("Region", Region.between(x1.get(), y1.get(), z1.get(), x2.get(), y2.get(), z2.get()));
            debugReport.detail("Settings", "method=" + method.get() + ", minimum-block-light=" + minimumLight.get() + ", preferred-spacing=" + spacing.get() + ", fluids=excluded, delay=" + delay.get() + ", range=" + range.get() + ", budget=" + budget.get() + ", rotate=" + rotate.get()
                + ", placements-per-batch=" + batch.get() + ", max-pending=" + maxPending.get() + ", pathfinding=" + pathfinding.get());
        }
        runWorld = mc.world;
        if (mc.world == null || mc.player == null) { stop("Join a world before enabling this module."); return; }
        Region raw = Region.between(x1.get(), y1.get(), z1.get(), x2.get(), y2.get(), z2.get());
        int bottom = Math.max(raw.minY(), mc.world.getBottomY());
        int top = Math.min(raw.maxY(), mc.world.getTopYInclusive() - 1);
        if (bottom > top || materials().isEmpty() || materials().stream().anyMatch(b -> lighting() ? !supportedLight(b) : !supported(b))) {
            stop("Select valid support coordinates and supported materials for the selected method."); return;
        }
        region = new Region(raw.minX(), bottom, raw.minZ(), raw.maxX(), top, raw.maxZ());
        try {
            volume = region.volume();
            if (volume > 100_000_000L || Math.abs((long) region.minX()) > 29_999_984L || Math.abs((long) region.maxX()) > 29_999_984L
                || Math.abs((long) region.minZ()) > 29_999_984L || Math.abs((long) region.maxZ()) > 29_999_984L) {
                stop("Region exceeds the 100 million cell/world-coordinate limit. Select a smaller region."); return;
            }
            coverage = new CoverageLedger(Math.toIntExact(volume));
            navigation = pathfinding.get()
                ? (Navigation) Class.forName("feralmod.spawnproof.BaritoneNavigation").getMethod("create").invoke(null)
                : new feralmod.spawnproof.ManualNavigation();
            if (debugReport != null) navigation.debug(debugReport);
            if (pathfinding.get()) navigation.configureTerrain(navigationBreak.get(), navigationBuild.get(), liquidSafety.get(),
                navigationBlocks.get().stream().filter(b -> b.getDefaultState().isOpaqueFullCube()).map(Block::asItem).toList());
        } catch (ReflectiveOperationException | LinkageError | ArithmeticException e) {
            if (debugReport != null) debugReport.exception(tick, e);
            Throwable cause = e.getCause() == null ? e : e.getCause();
            stop("Cannot start Baritone: " + cause.getMessage() + ". Install the documented 1.21.11 build and stop other tasks."); return;
        }
        configuration = configuration();
        status = "Scanning";
    }

    @Override public void onDeactivate() {
        String reason = deactivationReason;
        if (debugReport != null) {
            debugReport.detail("Final status", status);
            try { debugReport.detail("Final navigation", navigation == null ? "none" : navigation.snapshot()); }
            catch (RuntimeException | LinkageError e) { debugReport.exception(tick, e); }
            debugReport.detail("Player", mc.player == null ? "unavailable" : mc.player.getEntityPos());
            debugReport.detail("Pending placements", pending.entrySet().stream().map(entry -> entry.getKey()
                + ": age=" + (tick - entry.getValue().since) + ", desired=" + entry.getValue().desired
                + ", server=" + entry.getValue().server).toList());
            debugReport.detail("Unresolved sample (up to 100)", unresolved.stream().limit(100).toList());
            debugReport.detail("Counts", "confirmed=" + confirmed + ", passPlaced=" + passPlaced + ", pending=" + pending.size()
                + ", targets=" + targets.size() + ", unresolved=" + unresolved.size() + ", unknownChunks=" + unknownChunks.size()
                + ", failedChunks=" + failedChunks.size() + ", attempts=" + attempts.size());
            try {
                java.nio.file.Path directory = mc.runDirectory.toPath().resolve("generated").resolve("feralmod");
                java.nio.file.Path report = debugReport.write(directory, reason);
                if (report != null) info("Debug report written: " + report);
            } catch (Exception e) { warning("Could not write debug report: " + e.getMessage()); }
        }
        generation++;
        engine.cancel();
        if (navigation != null) {
            try { navigation.close(); }
            catch (RuntimeException | LinkageError e) { warning("Navigation cleanup failed: " + e.getClass().getSimpleName() + ": " + e.getMessage()); }
        }
        navigation = null;
        target = null;
        pending.clear();
        runWorld = null;
    }

    private void stop(String reason) {
        status = "Stopped";
        deactivationReason = reason;
        if (debugReport != null) { debugReport.detail("Stop reason", reason); debugReport.event(tick, "STOP: " + reason); }
        warning(reason);
        if (isActive()) toggle();
    }

    @Subscribe private void onGameLeft(dev.phonk.event.impl.network.DisconnectEvent event) {
        stop("Disconnected; navigation stopped.");
    }

    @Subscribe private void onTick(TickEvent.Post event) {
        try { tickRun(); }
        catch (RuntimeException | LinkageError e) {
            if (debugReport != null) debugReport.exception(tick, e);
            stop("Navigation integration stopped safely: " + e.getClass().getSimpleName() + ": " + e.getMessage() + ". Coverage is incomplete.");
        }
    }

    private void tickRun() {
        if (navigation == null) return;
        tick++;
        if (mc.world != runWorld || mc.player == null || !mc.player.isAlive()) { stop("World changed or player died; run stopped."); return; }
        if (!configuration.equals(configuration())) { stop("Region or materials changed; toggle on to start a new run."); return; }
        navigation.tick();
        while (!placementResults.isEmpty()) {
            PlacementResult result = placementResults.removeFirst();
            if (result.generation() != generation) continue;
            if (debugReport != null) { debugReport.count("placement outcome " + result.outcome()); debugReport.event(tick, "Outcome " + result.support() + ": " + result.outcome()); }
            if (result.outcome() != PlacementEngine.Outcome.INTERACTION_ACCEPTED && result.outcome() != PlacementEngine.Outcome.INTERACTION_OTHER) {
                pending.remove(result.support());
                int failures = localFailures.merge(result.support(), 1, Integer::sum);
                if (failures >= 8) { unresolved.add(result.support()); coverage.mark(index(result.support()), CoverageLedger.State.DEFERRED); }
                else { deferred.put(result.support(), tick + 10); coverage.mark(index(result.support()), CoverageLedger.State.NEEDS_CAP); offerTarget(result.support()); }
            }
        }
        if (debugReport != null) {
            debugReport.count("phase ticks " + phase);
            debugReport.count("observed status ticks " + status);
            if (tick % 20 == 0) {
                debugReport.event(tick, "player=" + mc.player.getEntityPos() + ", pose=" + mc.player.getPose()
                    + ", grounded=" + mc.player.isOnGround() + ", physicalForward=" + mc.options.forwardKey.isPressed()
                    + ", physicalBack=" + mc.options.backKey.isPressed() + ", pathfinding=" + pathfinding.get());
                debugReport.detail("Coverage", coverage.summary());
            }
        }
        for (int n = 0; n < budget.get(); n++) {
            BlockPos changed = updates.poll();
            if (changed == null) break;
            updateCount.decrementAndGet();
            invalidate(changed); invalidate(changed.down());
            if (lighting()) queueRelight(changed);
            for (Direction direction : Direction.values()) invalidate(changed.offset(direction));
        }
        if (debugReport != null && tick % 20 == 0) {
            debugReport.detail("Last tick navigation", navigation.snapshot());
            debugReport.detail("Scanner", "cursor=" + cursor + "/" + volume + ", target=" + target + ", targets=" + targets.size()
                + ", pending=" + pending.size() + ", routeAttempts=" + routeAttempts);
        }
        if (navigation.failed()) { stop(navigation.status() + ". Coverage is incomplete."); return; }
        if (navigation.consumeRouteFailure()) {
            if (lighting()) {
                if (rejectedViewpoints.size() < 128) rejectedViewpoints.addAll(activeViewpoints);
                activeViewpoints = List.of();
                if (debugReport != null) debugReport.event(tick, "Lighting approach exhausted; exclude failed viewpoint group");
            }
            warning("Route retries exhausted; trying another approach or deferring this target.");
            if (target == null && lastRoute != null) {
                long chunk = ChunkPos.toLong(lastRoute.getX() >> 4, lastRoute.getZ() >> 4);
                failedChunks.add(chunk);
                unknownChunks.remove(chunk);
            }
        }
        for (BlockPos pos : navigation.drainChanges()) {
            dirty.add(pos); dirty.add(pos.down());
        }
        for (BlockPos pos : navigation.drainPlaced()) {
            dirty.add(pos);
            if (!contains(pos)) outsideSupports.add(pos);
            if (!lighting() && (capCycles.containsKey(pos) || capCycles.containsKey(pos.down()))) {
                stop("Navigation rebuilt a previously capped support at " + pos.toShortString() + "; stopped to prevent a build/cap loop."); return;
            }
        }
        if (dirty.size() > 16384 || outsideSupports.size() > 8192 || unresolved.size() > 16384) {
            stop("Tracking limit reached; select a smaller region. Coverage is incomplete."); return;
        }
        if (attempts.size() > 32768 || capCycles.size() > 32768 || unknownChunks.size() > 65536) {
            stop("Run history limit reached; split the region into smaller selections. Coverage is incomplete."); return;
        }
        if (mc.currentScreen != null) { stop("Screen opened; stopped navigation. Toggle on after closing it."); return; }
        verifyPending();
        if (!isActive()) return;
        if (lighting()) {
            serviceRelight();
            settlingLights.entrySet().removeIf(e -> feralmod.spawnproof.LightingReservation.settled(tick, e.getValue()));
            if (target != null && navigation.travelling() && loaded(target) && !pending.containsKey(target)
                && mc.world.getLightLevel(net.minecraft.world.LightType.BLOCK, target.up()) >= minimumLight.get()) {
                navigation.retireRoute();
                if (debugReport != null) debugReport.count("illuminated route retirement requests");
            }
            if (target != null && !pending.containsKey(target) && loaded(target) && !eligible(target) && !navigation.travelling()) target = null;
            // Confirmation/settlement excludes only the affected neighborhood, never all movement/work.
            if (engine.queued() == 0 && placementSchedule.holding() && pending.values().stream().anyMatch(p -> p.timing.invoked()))
                requestPlacementPause(false, "Interaction invoked; release movement while confirmation is pending");
        }
        if (engine.queued() > 0) { status = "Preparing printer batch"; return; }
        scanNearby();
        scanCoverage();
        targets.removeIf(p -> unresolved.contains(p) || attempts.getOrDefault(p, 0) >= 3 || pending.containsKey(p) || !loaded(p) || !eligible(p));
        if (target != null && !pending.containsKey(target) && loaded(target) && eligible(target) && hit(target) != null)
            offerTarget(target);
        // Service currently reachable cells before continuing a distant navigation goal.
        BlockPos nearby = targets.stream().filter(p -> !pending.containsKey(p) && !unresolved.contains(p)
            && p.getSquaredDistance(mc.player.getBlockPos()) <= 64 && !lightingReserved(p)
            && attempts.getOrDefault(p, 0) < 3 && deferred.getOrDefault(p, 0) <= tick && loaded(p) && eligible(p) && !protectedByPlayer(p)
            && !navigation.protects(p) && hit(p) != null)
            .min(Comparator.comparingDouble(this::localPriority)).orElse(null);
        boolean travelling = pathfinding.get() && navigation.travelling();
        if (placementSchedule.yieldToTravel(tick, travelling)) {
            requestPlacementPause(false, "Bounded service episode; resume retained route");
            phase = Phase.NAVIGATE_TO_PLACEMENT; status = "Resuming retained route"; return;
        }
        Vec3d currentPosition = mc.player.getEntityPos();
        boolean routeLightingReady = lighting() && routeLighting.ready(tick, currentPosition.x, currentPosition.y, currentPosition.z);
        if (travelling && nearby != null && !placementSchedule.holding() && !routeLightingReady && debugReport != null)
            debugReport.count("nearby service deferred for active travel");
        if (nearby != null && (routeLightingReady || feralmod.spawnproof.SurfacePolicy.serviceNearby(travelling, placementSchedule.holding())) && pending.size() < maxPending.get()
            && placementSchedule.ready(tick, nextPlacement, travelling)) {
            // Simulate before taking ownership of movement: reach alone does not guarantee a viable cap.
            if (engine.supply(materials()) == null) { stop("No configured materials in hotbar/offhand; coverage incomplete."); return; }
            if (engine.simulate(nearby, materials(), Math.min(range.get(), mc.player.getBlockInteractionRange())) == null) {
                deferred.put(nearby, tick + 10);
                requestPlacementPause(false, "Candidate simulation failed");
                return;
            }
            requestPlacementPause(true, "Validated nearby batch ready");
            if (!navigation.safeToPlace()) { status = "Waiting for safe placement boundary"; return; }
            phase = Phase.PREPARE_PLACEMENTS;
            int queued = 0;
            // Do not sort/simulate the entire 8,192-entry regional backlog for a local batch.
            for (BlockPos support : targets.stream().filter(p -> p.getSquaredDistance(mc.player.getBlockPos()) <= 64)
                .sorted(Comparator.comparingDouble(this::localPriority)).toList()) {
                if (queued >= (lighting() ? 1 : batch.get()) || pending.size() >= maxPending.get()) break;
                if (pending.containsKey(support) || unresolved.contains(support) || deferred.getOrDefault(support, 0) > tick
                    || lightingReserved(support) || protectedByPlayer(support) || navigation.protects(support) || !loaded(support) || !eligible(support)) continue;
                var candidate = engine.simulate(support, materials(), Math.min(range.get(), mc.player.getBlockInteractionRange()));
                if (candidate == null) { deferred.put(support, tick + 10); continue; }
                targets.remove(support);
                placeCandidate(candidate); queued++;
            }
            if (queued > 0) nextPlacement = tick + delay.get();
            else requestPlacementPause(false, "No candidates queued");
            return;
        }
        // Preserve an active target's handshake; releasing it here and re-requesting below starves acknowledgement.
        if (navigation.travelling() || !placementSchedule.holding() || target == null || pending.containsKey(target))
            requestPlacementPause(false, "Cooldown, travel interval, or no actionable local work");
        if (!pathfinding.get()) { phase = Phase.SCAN_LOCAL; status = "Walking printer (waiting for nearby work)"; return; }
        if (navigation.busy()) { status = navigation.status(); return; }
        for (var iterator = dirty.iterator(); iterator.hasNext();) {
            BlockPos pos = iterator.next();
            if (!contains(pos)) { iterator.remove(); continue; }
            if (!loaded(pos)) continue;
            if (eligible(pos)) offerTarget(pos);
            else unresolved.remove(pos);
            iterator.remove();
        }
        if (target != null) {
            if (lightingReserved(target)) { offerTarget(target); target = null; requestPlacementPause(false, "Local lighting reservation; choose independent work"); return; }
            if (pending.containsKey(target)) { target = null; return; }
            if (deferred.getOrDefault(target, 0) > tick) { offerTarget(target); target = null; requestPlacementPause(false, "Target deferred"); return; }
            if (attempts.getOrDefault(target, 0) >= 3) { unresolved.add(target); coverage.mark(index(target), CoverageLedger.State.DEFERRED); target = null; requestPlacementPause(false, "Target retries exhausted"); return; }
            if (!loaded(target)) { target = null; requestPlacementPause(false, "Target unloaded"); return; }
            if (!eligible(target)) { attempts.remove(target); unresolved.remove(target); target = null; requestPlacementPause(false, "Target no longer eligible"); return; }
            if (protectedByPlayer(target) || navigation.protects(target)) { deferred.put(target, tick + 20); offerTarget(target); target = null; requestPlacementPause(false, "Temporary clearance exclusion"); return; }
            BlockHitResult hit = hit(target);
            if (hit != null) {
                if (tick < nextPlacement || pending.size() >= maxPending.get()) return;
                if (!placementSchedule.ready(tick, nextPlacement, false)) return;
                var supply = engine.supply(materials());
                if (supply == null) { stop("No configured caps; coverage incomplete."); return; }
                var candidate = engine.simulate(target, materials(), Math.min(range.get(), mc.player.getBlockInteractionRange()));
                if (candidate == null) {
                    rejectedViewpoints.add(navigation.feet().toImmutable());
                    requestPlacementPause(false, "Route target simulation failed");
                } else {
                    requestPlacementPause(true, "Validated route target ready");
                    if (navigation.safeToPlace()) { placeCandidate(candidate); nextPlacement = tick + delay.get(); }
                }
                if (candidate != null) return;
            }
            if (routeAttempts++ < 3) {
                List<BlockPos> viewpoints = standingPositions(target);
                if (!viewpoints.isEmpty() && (lighting() || viewpoints.size() >= routeAttempts)) {
                    lastRoute = viewpoints.get(lighting() ? 0 : routeAttempts - 1);
                    activeViewpoints = viewpoints.stream().skip(lighting() ? 0 : routeAttempts - 1L).limit(16).toList();
                    navigation.moveToPlacement(activeViewpoints);
                    phase = Phase.NAVIGATE_TO_PLACEMENT; status = "Moving to validated placement viewpoint"; return;
                }
            }
            unresolved.add(target); coverage.mark(index(target), CoverageLedger.State.DEFERRED); target = null;
        }
        if (!targets.isEmpty()) {
            target = targets.stream().filter(p -> deferred.getOrDefault(p, 0) <= tick && !protectedByPlayer(p) && !lightingReserved(p))
                .min(Comparator.comparingDouble(p -> lighting()
                    ? feralmod.spawnproof.RouteLightingPolicy.destinationScore(p.getSquaredDistance(mc.player.getBlockPos()), p.getY() - mc.player.getBlockY())
                    : p.getSquaredDistance(mc.player.getBlockPos()))).orElse(null);
            if (target != null) { targets.remove(target); routeAttempts = 0; rejectedViewpoints.clear(); }
            return;
        }
        if (!pending.isEmpty()) { status = "Awaiting " + pending.size() + " placement confirmations"; return; }
        exploreOrFinish();
    }

    private void requestPlacementPause(boolean requested, String reason) {
        boolean travelling = pathfinding.get() && navigation.travelling();
        if (!requested && placementSchedule.holding() && lighting() && travelling) {
            Vec3d position = mc.player.getEntityPos();
            routeLighting.released(tick, position.x, position.y, position.z);
            if (debugReport != null) debugReport.count("lighting route service releases");
        }
        if (placementSchedule.request(requested, tick, travelling) && debugReport != null) {
            debugReport.count(requested ? "placement hold requests" : "placement hold releases");
            debugReport.event(tick, (requested ? "Request hold: " : "Release hold: ") + reason);
        }
        navigation.requestPlacementPause(requested);
    }

    /** Overflow remains in the coverage ledger for later discovery; never lose work or grow the queue. */
    private void offerTarget(BlockPos support) {
        if (targets.contains(support) || pending.containsKey(support) || unresolved.contains(support)) return;
        if (lighting() && targets.size() >= TARGET_LIMIT && support.getSquaredDistance(mc.player.getBlockPos()) <= 64) {
            // Regional scanning must not crowd newly discovered route-local work out of the bounded queue.
            BlockPos distant = targets.stream().filter(p -> p.getSquaredDistance(mc.player.getBlockPos()) > 64).findFirst().orElse(null);
            if (distant != null) { targets.remove(distant); coverage.mark(index(distant), CoverageLedger.State.NEEDS_CAP); }
        }
        if (targets.size() < TARGET_LIMIT) targets.add(support);
        else {
            coverage.mark(index(support), CoverageLedger.State.NEEDS_CAP);
            if (debugReport != null) debugReport.count("target queue deferrals");
        }
    }

    private void scanNearby() {
        // This bounded local pass runs even while a distant route is active.
        BlockPos feet = mc.player.getBlockPos();
        for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) for (int dy = -3; dy <= 2; dy++) {
            BlockPos support = feet.add(dx, dy, dz);
            if (lighting() && loaded(support) && mc.world.getBlockState(support).getLuminance() > 0 && lightPositions.size() < 8192)
                lightPositions.add(support.toImmutable());
            if (!pending.containsKey(support) && contains(support) && loaded(support) && eligible(support) && !unresolved.contains(support)
                && PlacementPolicy.retryable(attempts.getOrDefault(support, 0))) offerTarget(support);
        }
    }

    private boolean contains(BlockPos p) { return region.contains(p.getX(), p.getY(), p.getZ()); }
    private int index(BlockPos p) {
        long width = (long) region.maxX() - region.minX() + 1, depth = (long) region.maxZ() - region.minZ() + 1;
        return Math.toIntExact((p.getY() - region.minY()) * width * depth + (p.getZ() - region.minZ()) * width + p.getX() - region.minX());
    }
    private BlockPos position(int index) {
        int width = region.maxX() - region.minX() + 1, depth = region.maxZ() - region.minZ() + 1;
        long plane = (long) width * depth;
        return new BlockPos(region.minX() + index % width, region.minY() + (int) (index / plane), region.minZ() + (int) (index % plane / width));
    }
    private void invalidate(BlockPos pos) {
        if (!contains(pos) || pending.containsKey(pos)) return;
        coverage.invalidate(index(pos)); unresolved.remove(pos); attempts.remove(pos); deferred.remove(pos);
    }
    private void scanCoverage() {
        for (int n = 0; n < budget.get(); n++) {
            if (targets.size() >= TARGET_LIMIT) {
                if (debugReport != null) debugReport.count("coverage scan backpressure ticks");
                return;
            }
            int i = coverageCursor++;
            if (coverageCursor >= volume) coverageCursor = 0;
            if (coverage.checked(i)) continue;
            BlockPos pos = position(i);
            if (!loaded(pos)) continue;
            boolean needs = eligible(pos);
            coverage.mark(i, needs ? CoverageLedger.State.NEEDS_CAP : CoverageLedger.State.CLEAR);
            if (needs) offerTarget(pos);
        }
    }
    private void exploreOrFinish() {
        if (!pending.isEmpty()) { phase = Phase.WAIT_CONFIRMATIONS; return; }
        if (lighting() && (!relightJobs.isEmpty() || globalRelightCursor >= 0 || tick < lightSettlingUntil)) return;
        // A complete cycle must finish inspecting the selected volume, not merely the render radius.
        if (coverage.unchecked() > 0) {
            // Find the nearest unchecked region over a complete budgeted sweep before choosing a route.
            for (int n = 0; n < budget.get() && explorationCursor < volume; n++) {
                int i = explorationCursor++;
                if (coverage.checked(i)) continue;
                BlockPos pos = position(i);
                if (loaded(pos)) continue; // scanCoverage will inspect it before travelling
                double d = pos.getSquaredDistance(mc.player.getBlockPos());
                if (d < explorationDistance) { explorationDistance = d; explorationNearest = pos; }
            }
            if (explorationCursor < volume) return;
            BlockPos nearest = explorationNearest;
            explorationCursor = 0; explorationNearest = null; explorationDistance = Double.POSITIVE_INFINITY;
            if (nearest != null && loaded(nearest)) return;
            if (nearest != null) {
                long chunk = ChunkPos.toLong(nearest.getX() >> 4, nearest.getZ() >> 4);
                if (failedChunks.contains(chunk)) { stop("Unchecked region unreachable; coverage incomplete. " + coverage.summary()); return; }
                lastRoute = new BlockPos(nearest.getX(), mc.player.getBlockY(), nearest.getZ());
                navigation.moveTo(lastRoute); phase = Phase.NAVIGATE_TO_UNCHECKED_REGION;
            }
            return;
        }
        // Exhaustively revisit known eligible cells even if bounded target collection previously filled.
        if (coverage.count(CoverageLedger.State.NEEDS_CAP) > 0) {
            for (int n = 0; n < Math.min(volume, budget.get()) && targets.size() < 2048; n++) {
                int i = coverageCursor++;
                if (coverageCursor >= volume) coverageCursor = 0;
                BlockPos p = position(i);
                if (unresolved.contains(p)) { coverage.mark(i, CoverageLedger.State.DEFERRED); continue; }
                if (loaded(p) && eligible(p)) offerTarget(p);
                else if (loaded(p)) coverage.mark(i, CoverageLedger.State.CLEAR);
            }
            return;
        }
        if (updateCount.get() > 0) return;
        if (lighting() && !finalLightVerification) {
            finalLightVerification = true; globalRelightCursor = 0;
            if (debugReport != null) debugReport.event(tick, "Final block-light verification sweep");
            return;
        }
        unresolved.removeIf(p -> loaded(p) && !eligible(p));
        phase = coverage.complete() && unresolved.isEmpty() ? Phase.COMPLETE : Phase.INCOMPLETE;
        status = phase.toString(); deactivationReason = status;
        info("%s: %d server-confirmed caps; %s", status, confirmed, coverage.summary());
        toggle();
    }
    private boolean loaded(BlockPos p) { return mc.world.isChunkLoaded(p.getX() >> 4, p.getZ() >> 4); }
    private boolean eligible(BlockPos support) {
        BlockPos cell = support.up();
        BlockState floor = mc.world.getBlockState(support), above = mc.world.getBlockState(cell);
        // Existing caps/occupied cells are not replaced. Ignore illumination, including nearby fire/daylight.
        boolean drySurface = feralmod.spawnproof.SurfacePolicy.needsCap(!floor.getFluidState().isEmpty(), !above.getFluidState().isEmpty(),
            floor.isOpaqueFullCube(), floor.isSideSolidFullSquare(mc.world, support, Direction.UP),
            above.getCollisionShape(mc.world, cell).isEmpty() && (!lighting() || above.getLuminance() == 0));
        return !lighting() ? drySurface : feralmod.spawnproof.LightingPolicy.dark(drySurface,
            mc.world.getLightLevel(net.minecraft.world.LightType.BLOCK, cell), minimumLight.get());
    }

    private double localPriority(BlockPos support) {
        double distance = support.getSquaredDistance(mc.player.getBlockPos());
        if (!lighting()) return distance;
        if (scoreTick != tick) { localScores.clear(); scoreTick = tick; }
        Double cached = localScores.get(support);
        if (cached != null) return cached;
        double nearest = lightPositions.stream().filter(p -> mc.world.getBlockState(p).getLuminance() > 0)
            .mapToDouble(p -> p.getSquaredDistance(support.up())).min().orElse(Double.POSITIVE_INFINITY);
        double score = distance + feralmod.spawnproof.LightingPolicy.spacingPenalty(nearest, spacing.get());
        localScores.put(support.toImmutable(), score);
        return score;
    }

    private boolean lightingReserved(BlockPos support) {
        if (!lighting()) return false;
        return pending.keySet().stream().anyMatch(p -> feralmod.spawnproof.LightingReservation.blocks(p.getSquaredDistance(support)))
            || settlingLights.keySet().stream().anyMatch(p -> feralmod.spawnproof.LightingReservation.blocks(p.getSquaredDistance(support)));
    }

    private void queueRelight(BlockPos changed) {
        BlockPos tile = new BlockPos(Math.floorDiv(changed.getX(), 16) * 16, Math.floorDiv(changed.getY(), 16) * 16,
            Math.floorDiv(changed.getZ(), 16) * 16);
        if (relightJobs.size() < 32) relightJobs.add(tile);
        else if (globalRelightCursor < 0) globalRelightCursor = 0;
        // World changes request background reconciliation, not a global placement freeze.
        if (debugReport != null) debugReport.count("lighting invalidations");
    }

    /** Merged 16-cell tiles plus 15-block influence margins; client-thread, budgeted work. */
    private void serviceRelight() {
        if (tick < lightSettlingUntil) return;
        // Reserve most of the tick budget for current local work/navigation rather than old regional rechecks.
        int work = Math.max(64, budget.get() / 4);
        while (work-- > 0 && (!relightJobs.isEmpty() || globalRelightCursor >= 0)) {
            BlockPos support;
            if (!relightJobs.isEmpty()) {
                BlockPos origin = relightJobs.iterator().next();
                int i = relightCursor++;
                support = origin.add(i % 46 - 15, i / (46 * 46) - 15, (i / 46) % 46 - 15);
                if (relightCursor == 46 * 46 * 46) { relightJobs.remove(origin); relightCursor = 0; }
            } else {
                support = position(globalRelightCursor++);
                if (globalRelightCursor >= volume) globalRelightCursor = -1;
            }
            if (!contains(support) || !loaded(support) || pending.containsKey(support)) continue;
            if (eligible(support)) {
                if (!unresolved.contains(support)) { coverage.mark(index(support), CoverageLedger.State.NEEDS_CAP); offerTarget(support); }
            } else {
                targets.remove(support); unresolved.remove(support);
                coverage.mark(index(support), CoverageLedger.State.CLEAR);
            }
        }
        if (debugReport != null) debugReport.detail("Lighting", "sources=" + lightPositions.size() + ", relightJobs=" + relightJobs.size()
            + ", globalSweep=" + globalRelightCursor + ", settlingUntil=" + lightSettlingUntil);
    }

    private boolean protectedByPlayer(BlockPos support) {
        // Do not cap a foothold or the cell the player currently occupies.
        return new Box(support.up()).expand(0.05).intersects(mc.player.getBoundingBox())
            || support.equals(mc.player.getBlockPos().down());
    }

    private BlockHitResult hit(BlockPos support) {
        return PlacementEngine.hitFrom(support, mc.player.getEyePos(), Math.min(range.get(), mc.player.getBlockInteractionRange()));
    }

    private List<BlockPos> standingPositions(BlockPos support) {
        List<BlockPos> candidates = new ArrayList<>();
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) for (int dy = -2; dy <= 2; dy++) {
            if (dx == 0 && dz == 0) continue;
            BlockPos feet = support.add(dx, dy + 1, dz);
            if (!loaded(feet) || feet.getSquaredDistance(support.up()) > 16) continue;
            BlockPos floorPos = mc.world.getBlockState(feet).getCollisionShape(mc.world, feet).isEmpty() ? feet.down() : feet;
            BlockState floor = mc.world.getBlockState(floorPos);
            if (liquidSafety.get() && (!mc.world.getFluidState(feet).isEmpty() || !mc.world.getFluidState(feet.up()).isEmpty())) continue;
            var shape = floor.getCollisionShape(mc.world, floorPos);
            if (shape.isEmpty() || !floor.getFluidState().isEmpty()) continue;
            double surface = floorPos.getY() + shape.getMax(Direction.Axis.Y);
            if (surface >= feet.getY() + 1) continue;
            Box body = new Box(feet.getX() + .2, surface + .001, feet.getZ() + .2,
                feet.getX() + .8, surface + 1.8, feet.getZ() + .8);
            Vec3d eye = new Vec3d(feet.getX() + .5, surface + mc.player.getEyeHeight(mc.player.getPose()), feet.getZ() + .5);
            BlockPos goalFeet = navigation.viewpointFeet(feet.getX() + .5, surface, feet.getZ() + .5);
            if (!rejectedViewpoints.contains(goalFeet) && !goalFeet.equals(navigation.feet())
                && mc.world.isSpaceEmpty(mc.player, body) && !navigation.protects(support)
                && PlacementEngine.hitFrom(support, eye, Math.min(range.get(), mc.player.getBlockInteractionRange())) != null
                && !candidates.contains(goalFeet)) candidates.add(goalFeet);
        }
        candidates.sort(Comparator.comparingDouble(p -> p.getSquaredDistance(mc.player.getBlockPos())));
        return candidates;
    }

    private void placeCandidate(PlacementEngine.Candidate candidate) {
        BlockPos support = candidate.support();
        if (attempts.getOrDefault(support, 0) >= 3 || pending.size() >= maxPending.get() || pending.containsKey(support)) return;
        int token = generation;
        PendingPlacement placement = new PendingPlacement(tick);
        placement.desired = candidate.desired();
        pending.put(support, placement);
        coverage.mark(index(support), CoverageLedger.State.PENDING);
        if (debugReport != null) { debugReport.count("queued caps"); debugReport.event(tick, "Queue cap " + support); }
        engine.submit(candidate, rotate.get(), () -> token == generation && isActive() && mc.currentScreen == null
            && navigation.safeToPlace() && eligible(support) && !protectedByPlayer(support) && !navigation.protects(support)
            && PlacementEngine.hitFrom(support, mc.player.getEyePos(), Math.min(range.get(), mc.player.getBlockInteractionRange())) != null,
             refreshed -> { placement.desired = refreshed.desired(); placement.timing.interacted(tick); attempts.merge(support, 1, Integer::sum);
                 if (debugReport != null) debugReport.event(tick, "Interaction invoked " + support + "; queued age=" + (tick - placement.since)); },
             outcome -> placementResults.addLast(new PlacementResult(token, support, outcome)), debugReport, tick, range.get());
        status = "Placing";
    }

    private void verifyPending() {
        for (var iterator = pending.entrySet().iterator(); iterator.hasNext();) {
            var entry = iterator.next();
            BlockPos support = entry.getKey();
            PendingPlacement placement = entry.getValue();
            BlockState actual = mc.world.getBlockState(support.up());
            boolean valid = placement.desired != null && placement.server != null && placement.server.equals(actual)
                && actual.getBlock() == placement.desired.getBlock()
                && (!(actual.getBlock() instanceof SlabBlock) || actual.get(SlabBlock.TYPE) == SlabType.BOTTOM);
            if (valid && (lighting() || !eligible(support))) {
                if (debugReport != null) { debugReport.count("confirmed caps"); debugReport.event(tick, "Server confirmed " + support); }
                confirmed++; passPlaced++;
                coverage.mark(index(support), CoverageLedger.State.CONFIRMED);
                if (lighting()) {
                    settlingLights.put(support.toImmutable(), tick + 5);
                    localScores.clear();
                    lightSettlingUntil = Math.max(lightSettlingUntil, tick + 5);
                    if (lightPositions.size() < 8192) lightPositions.add(support.up().toImmutable());
                    queueRelight(support.up());
                }
                if (capCycles.merge(support, 1, Integer::sum) > 2) {
                    stop("Repeated capping at " + support.toShortString() + "; stopping a possible navigation loop."); return;
                }
                unresolved.remove(support);
                if (support.equals(target)) target = null;
                iterator.remove();
            } else if (placement.timing.expired(tick) || placement.timing.queueExpired(tick)) {
                if (debugReport != null) { debugReport.count("expired cap confirmations"); debugReport.event(tick, "Confirmation timeout " + support + ", desired=" + placement.desired + ", server=" + placement.server + ", world=" + actual); }
                iterator.remove();
                if (attempts.getOrDefault(support, 0) < 3) { deferred.put(support, tick + 20); rejectedViewpoints.add(navigation.feet().toImmutable()); offerTarget(support); coverage.mark(index(support), CoverageLedger.State.NEEDS_CAP); }
                else { unresolved.add(support); coverage.mark(index(support), CoverageLedger.State.DEFERRED); }
            }
        }
    }

    @Subscribe private void onReceive(PacketEvent.Receive event) {
        try { receiveUpdate(event); }
        catch (RuntimeException | LinkageError e) {
            // Packet events may run off-thread. Schedule lifecycle changes on the client.
            int token = generation;
            mc.execute(() -> { if (isActive() && token == generation) stop("Navigation packet integration failed: " + e.getClass().getSimpleName()); });
        }
    }

    /** Called before Minecraft predicts an interaction, not after sending its packet. */
    public void onNavigationInteraction(BlockPos pos, boolean placement) {
        if (!isActive() || navigation == null) return;
        try { navigation.onInteraction(pos, placement); }
        catch (RuntimeException | LinkageError e) { stop("Navigation interaction integration failed: " + e.getClass().getSimpleName()); }
    }

    private void receiveUpdate(PacketEvent.Receive event) {
        Navigation current = navigation;
        if (event.getPacket() instanceof BlockUpdateS2CPacket update) {
            queueUpdate(update.getPos());
            if (current != null) current.onServerUpdate(update.getPos(), update.getState());
            PendingPlacement placement = pending.get(update.getPos().down());
            if (placement != null) placement.server = update.getState();
        }
        else if (event.getPacket() instanceof ChunkDeltaUpdateS2CPacket delta) {
            delta.visitUpdates((pos, state) -> {
                queueUpdate(pos);
                if (current != null) current.onServerUpdate(pos, state);
                PendingPlacement placement = pending.get(pos.down());
                if (placement != null) placement.server = state;
            });
        }
    }

    private void queueUpdate(BlockPos pos) {
        if (updateCount.incrementAndGet() <= 16384) updates.add(pos.toImmutable());
        else {
            updateCount.decrementAndGet();
            int token = generation;
            mc.execute(() -> { if (token == generation && isActive()) stop("World-update queue overflow; coverage incomplete."); });
        }
    }

    @Override public String getInfoString() { return status; }
}
