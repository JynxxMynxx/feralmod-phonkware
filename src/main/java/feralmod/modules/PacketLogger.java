package feralmod.modules;

import com.google.gson.Gson;
import feralmod.Feralmod;
import feralmod.logging.EncounterWriter;
import dev.phonk.event.impl.entity.player.TickEvent;
import dev.phonk.event.impl.network.PacketEvent;
import dev.phonk.event.impl.network.DisconnectEvent;
import feralmod.compat.settings.*;
import feralmod.compat.Module;
import dev.phonk.event.system.Subscribe;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.packet.s2c.play.*;
import net.minecraft.registry.Registries;
import net.minecraft.util.math.*;
import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;

/** Observational recorder. No send handler and no packet mutation. */
public final class PacketLogger extends Module {
    private final Setting<Integer> debounce = settings.getDefaultGroup().add(new IntSetting.Builder().name("empty-debounce")
        .description("Empty client ticks before closing an encounter.").defaultValue(40).range(0, 200).build());
    private final Setting<Integer> storage = settings.getDefaultGroup().add(new IntSetting.Builder().name("encounter-megabytes")
        .description("Maximum JSONL bytes per encounter; pauses rather than deleting old reports.").defaultValue(128).range(1, 1024).build());
    private final Setting<Boolean> export = settings.getDefaultGroup().add(new BoolSetting.Builder().name("export-current")
        .description("Export/rotate this encounter on the next tick; resets automatically.").defaultValue(false).build());
    private static final Gson GSON = new Gson();
    private record Identity(UUID uuid, String name, boolean self) {}
    private record Update(Object world, int id, Identity identity, String type, long nanos, Map<String, Object> fields) {}
    private record Seen(UUID uuid, Vec3d position, float yaw, float pitch, long tick) {}
    private final ConcurrentLinkedQueue<Update> inbound = new ConcurrentLinkedQueue<>();
    private final AtomicInteger queued = new AtomicInteger();
    private final Map<Integer, PlayerEntity> qualifying = new HashMap<>();
    private final Map<UUID, Seen> last = new HashMap<>();
    private volatile Map<Integer, Identity> identities = Map.of();
    private final Set<UUID> discontinuities = new HashSet<>();
    private EncounterWriter writer;
    private Object world;
    private long tick, sequence;
    private final java.util.concurrent.atomic.AtomicLong dropped = new java.util.concurrent.atomic.AtomicLong();
    private int empty;
    private String status = "Armed";
    public PacketLogger() {
        super(Feralmod.CATEGORY, "packet-logger", "Per-tick player movement and inbound entity updates; local reports only.");
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(client -> finish("Client shutdown"));
    }
    @Override public void onActivate() { status = "Armed"; }
    @Override public void onDeactivate() { finish("Module disabled"); }
    @Subscribe private void left(DisconnectEvent e) { finish("Disconnected"); world = null; }
    public synchronized void finish(String reason) {
        if (writer != null) {
            writer.finish(reason + "; inbound queue drops=" + dropped.get());
            info("Encounter report: " + writer.directory()); writer = null;
        }
        qualifying.clear(); last.clear(); identities = Map.of(); discontinuities.clear();
        Update u; while ((u = inbound.poll()) != null) queued.decrementAndGet();
        empty = 0; status = "Armed";
    }
    private void record(PlayerEntity p, String source, String type, long nanos, Map<String, Object> fields) {
        if (writer == null) return;
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("sequence", ++sequence); event.put("clientTick", tick); event.put("monotonicNanos", nanos);
        event.put("source", source); event.put("type", type); event.put("entityId", p.getId()); event.put("uuid", p.getUuidAsString()); event.put("fields", fields);
        writer.event(p.getUuid(), GSON.toJson(p.getName().getString()), p == mc.player, GSON.toJson(event));
    }
    @Subscribe private void tick(TickEvent.Post event) {
        tick++;
        if (world != mc.world) { finish("World/dimension changed"); world = mc.world; }
        if (mc.world == null || mc.player == null) return;
        if (writer != null && writer.error() != null) { warning(writer.error()); finish("Paused/Error"); status = "Paused/Error"; if (isActive()) toggle(); return; }
        if (export.get()) { export.set(false); finish("Manual export"); }
        double radius = mc.options.getViewDistance().getValue() * 16.0;
        Map<Integer, PlayerEntity> current = new HashMap<>();
        for (PlayerEntity p : mc.world.getPlayers()) {
            double dx = p.getX() - mc.player.getX(), dz = p.getZ() - mc.player.getZ();
            if (p != mc.player && p.getId() >= 0 && dx * dx + dz * dz <= radius * radius) current.put(p.getId(), p);
        }
        if (!current.isEmpty()) {
            empty = 0; current.put(mc.player.getId(), mc.player);
            if (writer == null) { writer = new EncounterWriter(mc.runDirectory.toPath().resolve("generated/feralmod/packet-logger"),
                storage.get() * 1024L * 1024L, "Minecraft 1.21.11; dimension=" + mc.world.getRegistryKey().getValue() + "; radius=" + radius + "; sampling=every client tick"); sequence = 0; dropped.set(0); }
        } else if (writer != null && ++empty >= debounce.get()) { finish("No other tracked players in render-distance radius"); return; }
        // Consume receipt snapshots before replacing entity IDs: never attribute old traffic to a reused ID.
        Update update;
        while ((update = inbound.poll()) != null) {
            queued.decrementAndGet();
            PlayerEntity p = current.get(update.id);
            if (p == null) p = qualifying.get(update.id);
            if (p == null || update.world != mc.world) continue;
            if (update.identity != null && !p.getUuid().equals(update.identity.uuid)) continue;
            if (Boolean.TRUE.equals(update.fields.get("discontinuity"))) discontinuities.add(p.getUuid());
            record(p, "server_to_client", update.type, update.nanos, update.fields);
        }
        for (PlayerEntity old : qualifying.values()) if (!current.containsKey(old.getId()) || !current.get(old.getId()).getUuid().equals(old.getUuid())) {
            record(old, "client_sampled", "exit", System.nanoTime(), Map.of("discontinuity", true)); last.remove(old.getUuid());
        }
        for (PlayerEntity p : current.values()) {
            Seen previous = last.get(p.getUuid());
            Map<String, Object> f = new LinkedHashMap<>();
            Vec3d pos = p.getEntityPos(), v = p.getVelocity();
            f.put("x", pos.x); f.put("y", pos.y); f.put("z", pos.z); f.put("yaw", p.getYaw()); f.put("pitch", p.getPitch()); f.put("headYaw", p.getHeadYaw());
            f.put("velocityX", v.x); f.put("velocityY", v.y); f.put("velocityZ", v.z);
            f.put("pose", p.getPose().name()); f.put("sampledOnGround", p.isOnGround()); f.put("sampledSprinting", p.isSprinting());
            f.put("sampledSneaking", p.isSneaking()); f.put("swimming", p.isSwimming()); f.put("gliding", p.isGliding()); f.put("usingItem", p.isUsingItem());
            f.put("vehicleId", p.getVehicle() == null ? -1 : p.getVehicle().getId());
            f.put("equipmentTypes", java.util.Arrays.stream(net.minecraft.entity.EquipmentSlot.values())
                .filter(s -> s != net.minecraft.entity.EquipmentSlot.BODY && s != net.minecraft.entity.EquipmentSlot.SADDLE)
                .map(s -> Map.of("slot", s.name(), "item", Registries.ITEM.getId(p.getEquippedStack(s).getItem()).toString())).toList());
            f.put("effects", p.getStatusEffects().stream().map(s -> Map.of("id", Registries.STATUS_EFFECT.getId(s.getEffectType().value()).toString(), "amplifier", s.getAmplifier())).toList());
            boolean gap = previous == null || previous.tick != tick - 1 || discontinuities.remove(p.getUuid());
            f.put("gapOrEntry", gap); f.put("localPrediction", p == mc.player);
            if (!gap) {
                Vec3d delta = pos.subtract(previous.position); f.put("dx", delta.x); f.put("dy", delta.y); f.put("dz", delta.z);
                f.put("deltaYaw", MathHelper.wrapDegrees(p.getYaw() - previous.yaw)); f.put("deltaPitch", p.getPitch() - previous.pitch);
                f.put("horizontalBlocksPerClientTick", Math.hypot(delta.x, delta.z));
            }
            record(p, "client_sampled", "tick", System.nanoTime(), f);
            last.put(p.getUuid(), new Seen(p.getUuid(), pos, p.getYaw(), p.getPitch(), tick));
        }
        qualifying.clear(); qualifying.putAll(current);
        Map<Integer, Identity> snapshot = new HashMap<>();
        current.forEach((id, p) -> snapshot.put(id, new Identity(p.getUuid(), p.getName().getString(), p == mc.player)));
        identities = Map.copyOf(snapshot);
        status = writer == null ? "Armed" : "Recording " + Math.max(0, current.size() - 1) + "; dropped=" + (dropped.get() + writer.dropped());
    }
    @Subscribe private void receive(PacketEvent.Receive event) {
        if (mc.world == null || mc.getNetworkHandler() == null) return;
        Object packet = event.getPacket(); int id = -1; Map<String, Object> f = new LinkedHashMap<>();
        if (packet instanceof EntityS2CPacket p) {
            // getEntity is resolved only on the client thread; immutable packet values are copied here.
            id = ((feralmod.mixin.EntityPacketAccessor) p).feralmod$id();
            f.put("hasPosition", p.isPositionChanged()); f.put("hasRotation", p.hasRotation()); f.put("onGround", p.isOnGround());
            if (p.isPositionChanged()) { f.put("rawDx", p.getDeltaX()); f.put("rawDy", p.getDeltaY()); f.put("rawDz", p.getDeltaZ());
                f.put("dx", p.getDeltaX() / 4096.0); f.put("dy", p.getDeltaY() / 4096.0); f.put("dz", p.getDeltaZ() / 4096.0); f.put("absoluteBaseline", "not reconstructed"); }
            if (p.hasRotation()) { f.put("yaw", p.getYaw()); f.put("pitch", p.getPitch()); }
        } else if (packet instanceof EntityPositionS2CPacket p) {
            id = p.entityId(); f.put("position", vector(p.change().position())); f.put("velocity", vector(p.change().deltaMovement()));
            f.put("yaw", p.change().yaw()); f.put("pitch", p.change().pitch()); f.put("flags", p.relatives().stream().map(Enum::name).toList()); f.put("discontinuity", true);
        } else if (packet instanceof EntityPositionSyncS2CPacket p) {
            id = p.id(); f.put("position", vector(p.values().position())); f.put("velocity", vector(p.values().deltaMovement()));
            f.put("yaw", p.values().yaw()); f.put("pitch", p.values().pitch()); f.put("onGround", p.onGround()); f.put("absolutePosition", true);
        } else if (packet instanceof PlayerPositionLookS2CPacket p) {
            id = identities.entrySet().stream().filter(entry -> entry.getValue().self).mapToInt(Map.Entry::getKey).findFirst().orElse(-1);
            f.put("position", vector(p.change().position())); f.put("velocity", vector(p.change().deltaMovement()));
            f.put("yaw", p.change().yaw()); f.put("pitch", p.change().pitch()); f.put("flags", p.relatives().stream().map(Enum::name).toList());
            f.put("teleportId", p.teleportId()); f.put("discontinuity", true);
        } else if (packet instanceof EntitySpawnS2CPacket p && p.getEntityType() == net.minecraft.entity.EntityType.PLAYER) {
            id = p.getEntityId(); f.put("uuid", p.getUuid().toString());
            f.put("position", Map.of("x", p.getX(), "y", p.getY(), "z", p.getZ())); f.put("velocity", vector(p.getVelocity()));
            f.put("yaw", p.getYaw()); f.put("pitch", p.getPitch()); f.put("headYaw", p.getHeadYaw()); f.put("discontinuity", true);
        } else if (packet instanceof EntitySetHeadYawS2CPacket p) {
            id = ((feralmod.mixin.HeadYawPacketAccessor) p).feralmod$id(); f.put("headYaw", p.getHeadYaw());
        } else if (packet instanceof EntityStatusS2CPacket p) {
            id = ((feralmod.mixin.StatusPacketAccessor) p).feralmod$id(); f.put("status", p.getStatus());
        } else if (packet instanceof EntityDamageS2CPacket p) {
            id = p.entityId(); f.put("sourceCauseId", p.sourceCauseId()); f.put("sourceDirectId", p.sourceDirectId());
        } else if (packet instanceof EntityEquipmentUpdateS2CPacket p) {
            id = p.getEntityId(); f.put("equipmentTypes", p.getEquipmentList().stream().map(pair ->
                Map.of("slot", pair.getFirst().name(), "item", Registries.ITEM.getId(pair.getSecond().getItem()).toString())).toList());
        } else if (packet instanceof EntityTrackerUpdateS2CPacket p) {
            id = p.id();
            // Only primitive movement flags and pose; never serialize arbitrary tracked values/text/components.
            f.put("movementMetadata", p.trackedValues().stream().filter(entry -> entry.id() == 0 && entry.value() instanceof Byte
                || entry.id() == 6 && entry.value() instanceof net.minecraft.entity.EntityPose)
                .map(entry -> Map.of("fieldId", entry.id(), "value", entry.value() instanceof Enum<?> e ? e.name() : entry.value())).toList());
        } else if (packet instanceof EntityVelocityUpdateS2CPacket p) { id = p.getEntityId(); f.put("velocity", vector(p.getVelocity())); }
        else if (packet instanceof EntityAnimationS2CPacket p) { id = p.getEntityId(); f.put("animationId", p.getAnimationId()); }
        else if (packet instanceof EntityPassengersSetS2CPacket p) { id = p.getEntityId(); f.put("passengers", p.getPassengerIds().clone()); }
        else if (packet instanceof EntitiesDestroyS2CPacket p) {
            for (int entityId : p.getEntityIds()) offer(entityId, "removal", Map.of("discontinuity", true)); return;
        } else return;
        offer(id, packet.getClass().getSimpleName(), f);
    }
    private static Map<String, Double> vector(Vec3d p) { return Map.of("x", p.x, "y", p.y, "z", p.z); }
    private void offer(int id, String type, Map<String, Object> fields) {
        Identity identity = identities.get(id);
        // Unknown IDs only retained for spawn: avoids unrelated entity floods and attribution after ID reuse.
        if (identity == null && !fields.containsKey("uuid")) return;
        if (identity == null) identity = new Identity(UUID.fromString((String) fields.get("uuid")), "unknown", false);
        if (queued.incrementAndGet() > 4096) { queued.decrementAndGet(); dropped.incrementAndGet(); return; }
        inbound.add(new Update(mc.world, id, identity, type, System.nanoTime(), Map.copyOf(fields)));
    }
    @Override public String getInfoString() { return status; }
}
