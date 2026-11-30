package feralmod.spawnproof;

import baritone.api.BaritoneAPI;
import baritone.api.IBaritone;
import baritone.api.pathing.goals.GoalBlock;
import baritone.api.process.IBaritoneProcess;
import baritone.api.process.PathingCommand;
import baritone.api.process.PathingCommandType;
import net.minecraft.client.MinecraftClient;
import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.hit.BlockHitResult;
import baritone.api.utils.RotationUtils;
import baritone.api.utils.input.Input;
import java.util.function.BooleanSupplier;

import java.util.*;

/** Uses only Baritone's public API. Terrain intents come from pre-prediction Minecraft hooks. */
public final class BaritoneNavigation implements Navigation, IBaritoneProcess {
    private final IBaritone baritone = BaritoneAPI.getProvider().getPrimaryBaritone();
    private final MinecraftClient mc = MinecraftClient.getInstance();
    private final NavigationMutations<BlockPos, BlockState> mutations = new NavigationMutations<>(8192);
    private final Set<BlockPos> changed = new HashSet<>();
    private final Set<BlockPos> placed = new HashSet<>();
    private baritone.api.pathing.goals.Goal goal;
    private volatile boolean active, route;
    private boolean failed, safe;
    private String failure = "";
    private int settleTicks;
    private long ticks;
    private static BaritoneNavigation registered;
    private final PlacementGate gate = new PlacementGate();
    private Object mutationPath;
    private int mutationIndex = -1;
    private final RouteRecovery recovery = new RouteRecovery();
    private boolean routeUnreachable, retryCancel;
    private net.minecraft.util.math.Vec3d progressPosition;
    private Object progressPath;
    private int progressIndex;
    private DebugReport debug;
    private long holdStarted = -1;
    private String lastCommand = "none";
    private boolean retireRequested;
    private final List<AutoCloseable> overrides = new ArrayList<>();
    @Override public void configureTerrain(boolean breaking, boolean building, boolean dry, List<net.minecraft.item.Item> items) {
        var s = BaritoneAPI.getSettings();
        overrides.add(new TemporaryOverride<>(() -> s.allowBreak.value, v -> s.allowBreak.value = v, breaking));
        overrides.add(new TemporaryOverride<>(() -> s.allowPlace.value, v -> s.allowPlace.value = v, building));
        overrides.add(new TemporaryOverride<>(() -> s.acceptableThrowawayItems.value, v -> s.acceptableThrowawayItems.value = v, new ArrayList<>(items)));
        if (dry) {
            overrides.add(new TemporaryOverride<>(() -> s.strictLiquidCheck.value, v -> s.strictLiquidCheck.value = v, true));
            overrides.add(new TemporaryOverride<>(() -> s.allowPlaceInFluidsSource.value, v -> s.allowPlaceInFluidsSource.value = v, false));
            overrides.add(new TemporaryOverride<>(() -> s.allowPlaceInFluidsFlow.value, v -> s.allowPlaceInFluidsFlow.value = v, false));
        }
        log("Terrain permissions: break=" + breaking + ", build=" + building + ", liquidSafety=" + dry + ", items=" + items);
        if (debug != null) debug.detail("Navigation terrain settings", "break=" + s.allowBreak.value + ", build=" + s.allowPlace.value
            + ", strictLiquidCheck=" + s.strictLiquidCheck.value + ", throwaway=" + items);
    }
    private final IdleRouteWatch idleWatch = new IdleRouteWatch();
    private void log(String text) { if (debug != null) debug.event(ticks, text); }
    @Override public void debug(DebugReport report) { debug = report; }
    @Override public String snapshot() {
        return "route=" + route + ", safe=" + safe + ", gate=" + gate.granted()
            + ", pathing=" + baritone.getPathingBehavior().isPathing() + ", calculating=" + baritone.getPathingBehavior().getInProgress().isPresent()
            + ", goal=" + goal + ", pendingMutations=" + mutations.pending() + ", recoveryWaiting=" + recovery.waiting()
            + ", owner=" + baritone.getPathingControlManager().mostRecentInControl().map(p -> p.displayName0()).orElse("none")
            + ", placementHold=" + gate.granted() + ", executor=" + (baritone.getPathingBehavior().getCurrent() != null)
            + ", minecraftFeet=" + (mc.player == null ? "none" : mc.player.getBlockPos()) + ", baritoneFeet=" + feet()
            + ", command=" + lastCommand;
    }


    public static Navigation create() {
        if (registered == null) registered = new BaritoneNavigation();
        var owner = registered.baritone.getPathingControlManager().mostRecentInControl().orElse(null);
        if (owner != null && owner != registered || registered.baritone.getPathingBehavior().isPathing()
            || registered.baritone.getPathingBehavior().getInProgress().isPresent()) {
            throw new IllegalStateException("Baritone is already busy. Stop its other task first.");
        }
        // registerProcess invokes onLostControl as an initialization/reset callback.
        // Activate only AFTER registration, on every run including the first.
        registered.mutations.clear();
        registered.changed.clear(); registered.placed.clear();
        registered.goal = null;
        registered.route = false;
        registered.failed = registered.safe = false;
        registered.failure = "";
        registered.ticks = registered.settleTicks = 0;
        registered.active = true;
        registered.gate.reset();
        registered.mutationPath = null;
        registered.mutationIndex = -1;
        registered.recovery.reset();
        registered.routeUnreachable = registered.retryCancel = false;
        registered.progressPosition = null;
        registered.debug = null;
        registered.holdStarted = -1;
        registered.idleWatch.reset();
        registered.retireRequested = false;
        return registered;
    }

    private BaritoneNavigation() {
        if (baritone.getPathingControlManager().mostRecentInControl().isPresent()
            || baritone.getPathingBehavior().isPathing() || baritone.getPathingBehavior().getInProgress().isPresent()) {
            throw new IllegalStateException("Baritone is already busy. Stop its other task first.");
        }
        baritone.getPathingControlManager().registerProcess(this);
    }

    @Override public void moveTo(BlockPos feet) {
        if (!active || failed) return;
        goal = new GoalBlock(feet);
        log("route goal " + feet);
        if (debug != null) debug.count("route goals");
        route = true;
        safe = false;
        settleTicks = 0;
        recovery.reset();
        routeUnreachable = retryCancel = false;
        progressPosition = null;
    }

    @Override public void moveToPlacement(List<BlockPos> feet) {
        moveTo(feet.getFirst());
        goal = new PlacementGoal(List.copyOf(feet));
        log("placement-aware goal " + goal);
    }

    @Override public void tick() {
        if (!active || mc.world == null) return;
        ticks++;
        if (debug != null && ticks % 20 == 0) log(snapshot());
        var updates = mutations.drain(ticks);
        for (var update : updates) {
            changed.add(update.position());
            if (update.placement() && update.before().isReplaceable() && !update.after().isReplaceable()) placed.add(update.position());
        }
        if (mutations.pending() || !updates.isEmpty()) settleTicks = 0;
        else settleTicks++;
        if (mutations.overflowed() || placed.size() > 8192 || changed.size() > 8192) fail("Navigation mutation tracking limit reached");
        if (route && mc.player != null) {
            var executor = baritone.getPathingBehavior().getCurrent();
            var position = mc.player.getEntityPos();
            boolean progress = progressPosition == null || position.squaredDistanceTo(progressPosition) >= .25
                || executor != null && executor.getPath() == progressPath && executor.getPosition() > progressIndex;
            if (progress) {
                progressPosition = position;
                progressPath = executor == null ? null : executor.getPath();
                progressIndex = executor == null ? 0 : executor.getPosition();
            }
            boolean waiting = recovery.waiting();
            BlockPos f = feet();
            boolean arrived = goal != null && goal.isInGoal(f.getX(), f.getY(), f.getZ());
            if (!waiting && idleWatch.tick(route, executor != null, baritone.getPathingBehavior().getInProgress().isPresent(), gate.granted(), arrived)) {
                log("Idle route: no executor/calculation and goal not reached; bounded recovery");
                if (debug != null) debug.count("idle route recoveries");
                recovery.failure(); retryCancel = true;
            }
            recovery.tick(gate.granted(), progress);
            if (!waiting && recovery.waiting()) retryCancel = true;
        }
    }

    @Override public void onInteraction(BlockPos pos, boolean placement) {
        // Observe only interactions issued while our route owns Baritone. Feralmod cap
        // packets occur with route=false and cannot be mistaken for navigation blocks.
        if (!active || !route || mc.world == null) return;
        if (!mc.isOnThread()) { fail("Navigation interaction arrived off the client thread"); return; }
        if (baritone.getPathingControlManager().mostRecentInControl().orElse(null) != this) return;
        if (gate.granted()) return; // Our own cap interaction during an acknowledged hold.
        gate.mutationStarted();
        log("Navigation " + (placement ? "place" : "break") + " intent " + pos);
        if (debug != null) debug.count(placement ? "navigation place intents" : "navigation break intents");
        var executor = baritone.getPathingBehavior().getCurrent();
        if (executor != null) {
            mutationPath = executor.getPath();
            mutationIndex = executor.getPosition();
        }
        settleTicks = 0;
        BlockPos immutable = pos.toImmutable();
        if (mc.world.isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4))
            mutations.expect(immutable, mc.world.getBlockState(immutable), placement, ticks);
    }

    @Override public void onServerUpdate(BlockPos pos, BlockState state) {
        if (active) mutations.confirm(pos.toImmutable(), state);
    }

    private void fail(String message) { failed = true; failure = message; }

    @Override public PathingCommand onTick(boolean calcFailed, boolean isSafeToCancel) {
        try {
            safe = isSafeToCancel;
            if (mc.player == null || mc.world == null) fail("Player/world unavailable");
            if (calcFailed && route && !recovery.waiting()) { log("route calculation failed"); if (debug != null) debug.count("route calculation failures"); recovery.failure(); retryCancel = true; }
            if (failed) { lastCommand = "REQUEST_PAUSE: failure"; return new PathingCommand(null, PathingCommandType.REQUEST_PAUSE); }
            if (retireRequested && isSafeToCancel) {
                retireRequested = false; route = false; goal = null; gate.request(false); recovery.reset(); retryCancel = false;
                lastCommand = "CANCEL_AND_SET_GOAL: destination no longer needs lighting";
                log(lastCommand);
                return new PathingCommand(null, PathingCommandType.CANCEL_AND_SET_GOAL);
            }
            if (route && recovery.exhausted() && isSafeToCancel) {
                log("route recovery exhausted");
                route = false;
                goal = null;
                routeUnreachable = true;
                return new PathingCommand(null, PathingCommandType.CANCEL_AND_SET_GOAL);
            }
            if (retryCancel && isSafeToCancel) {
                log("route retry cancellation requested");
                retryCancel = false;
                return new PathingCommand(goal, PathingCommandType.CANCEL_AND_SET_GOAL);
            }
            if (recovery.waiting()) return new PathingCommand(null, PathingCommandType.REQUEST_PAUSE);
            var executor = baritone.getPathingBehavior().getCurrent();
            // A quiet input tick is not maneuver completion. Require movement advancement
            // (or route completion) as well as a safe executor boundary and settled updates.
            boolean advanced = executor == null || executor.getPath() != mutationPath || executor.getPosition() > mutationIndex;
            BlockPos actualFeet = feet();
            boolean atGoal = route && goal != null && goal.isInGoal(actualFeet.getX(), actualFeet.getY(), actualFeet.getZ());
            if (gate.mutating() && (advanced || atGoal || !route) && isSafeToCancel && !mutations.pending() && settleTicks >= 5) {
                gate.mutationFinished();
                mutationPath = null;
            }
            if (atGoal && isSafeToCancel) {
                log("Arrived at Baritone feet=" + actualFeet + ", minecraftFeet=" + mc.player.getBlockPos());
                route = false;
                goal = null;
                settleTicks = 0;
            }
            if (gate.acknowledge(isSafeToCancel, mutations.pending() || settleTicks < 5)) {
                lastCommand = "REQUEST_PAUSE: placement";
                if (holdStarted < 0) { holdStarted = ticks; log("Placement hold granted; retained route=" + route); }
                if (debug != null) debug.count("placement hold ticks");
                return new PathingCommand(null, PathingCommandType.REQUEST_PAUSE);
            }
            if (!route) { lastCommand = "REQUEST_PAUSE: idle/arrived"; return new PathingCommand(null, PathingCommandType.REQUEST_PAUSE); }
            // Do not force a fresh path calculation every tick. Baritone retains and
            // advances the existing route; it will recalculate when its executor needs it.
            lastCommand = "REVALIDATE_GOAL_AND_PATH";
            return new PathingCommand(goal, PathingCommandType.REVALIDATE_GOAL_AND_PATH);
        } catch (RuntimeException | LinkageError e) {
            if (debug != null) debug.exception(ticks, e);
            fail("Baritone process incompatibility: " + e.getClass().getSimpleName() + ": " + e.getMessage());
            return new PathingCommand(null, PathingCommandType.REQUEST_PAUSE);
        }
    }

    @Override public boolean busy() { return route || !safe || settleTicks < 5 || mutations.pending(); }
    @Override public boolean travelling() { return route; }
    @Override public void retireRoute() { if (route) retireRequested = true; }
    @Override public BlockPos feet() {
        return mc.player == null ? BlockPos.ORIGIN : baritone.getPlayerContext().playerFeet();
    }
    @Override public BlockPos viewpointFeet(double x, double y, double z) {
        BlockPos base = BlockPos.ofFloored(x, y + .1251, z);
        return mc.world.getBlockState(base).getBlock() instanceof net.minecraft.block.SlabBlock ? base.up() : base;
    }
    @Override public void requestPlacementPause(boolean requested) {
        // Caps on retained path cells are excluded by protects(); no blanket recalc per batch.
        if (!requested && holdStarted >= 0) {
            log("Placement hold released after " + (ticks - holdStarted) + " ticks; retained route=" + route);
            holdStarted = -1;
        }
        gate.request(requested);
    }
    @Override public boolean protects(BlockPos support) {
        // Keep the retained route's feet/head clearance intact. Public path positions only.
        var executor = baritone.getPathingBehavior().getCurrent();
        if (!route || executor == null) return false;
        var positions = executor.getPath().positions();
        BlockPos cap = support.up();
        for (int i = Math.max(0, executor.getPosition() - 1); i < positions.size(); i++) {
            BlockPos feet = positions.get(i);
            if (feet.getX() == cap.getX() && feet.getZ() == cap.getZ()
                && cap.getY() >= feet.getY() - 1 && cap.getY() <= feet.getY() + 1) return true;
        }
        return false;
    }
    @Override public boolean failed() { return failed || !active; }
    @Override public boolean consumeRouteFailure() {
        boolean result = routeUnreachable;
        routeUnreachable = false;
        return result;
    }
    @Override public String status() {
        if (failed) return failure;
        if (!active) return "Baritone control lost or cancelled";
        if (recovery.waiting()) return "Route recovery backoff";
        if (gate.mutating()) return "Terrain-changing maneuver (capping paused)";
        if (gate.granted()) return "Safe placement hold";
        if (route) return "Navigating; checking nearby caps";
        if (!safe) return "Waiting for Baritone safe pause";
        if (mutations.pending() || settleTicks < 5) return "Waiting for navigation block confirmations";
        return "Ready to scan/cap";
    }
    @Override public boolean safeToPlace() {
        // The control manager temporarily clears its owner while calling processes.
        // The safe pre-execution acknowledgement is authoritative inside this callback.
        return active && !failed && safe && gate.granted();
    }
    @Override public Set<BlockPos> drainChanges() {
        Set<BlockPos> result = Set.copyOf(changed); changed.clear(); return result;
    }
    @Override public Set<BlockPos> drainPlaced() {
        Set<BlockPos> result = Set.copyOf(placed); placed.clear(); return result;
    }
    @Override public void close() {
        // Explicit user policy: turning this module off must behave like #stop.
        active = route = false;
        gate.reset();
        goal = null;
        mutations.clear(); changed.clear(); placed.clear();
        try { baritone.getPathingBehavior().cancelEverything(); }
        finally {
            try { baritone.getInputOverrideHandler().clearAllKeys(); }
            finally { restoreOverrides(); }
        }
    }
    private void restoreOverrides() {
            for (int i = overrides.size() - 1; i >= 0; i--) {
                try { overrides.get(i).close(); }
                catch (Exception e) { if (debug != null) debug.exception(ticks, e); }
            }
            overrides.clear();
    }
    @Override public boolean isActive() { return active; }
    @Override public boolean isTemporary() { return false; }
    @Override public void onLostControl() { active = false; route = false; fail("Baritone control lost or cancelled"); }
    @Override public String displayName0() { return "Feralmod Spawn Proofer"; }
}
