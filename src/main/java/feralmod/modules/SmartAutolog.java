package feralmod.modules;

import feralmod.Feralmod;
import feralmod.HealthRecovery;
import dev.phonk.event.impl.network.PacketEvent;
import dev.phonk.event.impl.entity.player.TickEvent;
import feralmod.compat.settings.*;
import feralmod.compat.Module;
import feralmod.compat.Modules;
import dev.phonk.features.modules.misc.AutoReconnect;
import feralmod.compat.Threats;
import dev.phonk.event.system.Subscribe;
import net.minecraft.entity.*;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.packet.s2c.play.*;
import net.minecraft.network.packet.s2c.common.DisconnectS2CPacket;
import net.minecraft.text.Text;
import java.util.*;

/** All trigger categories share one recovery gate and one disconnect latch. */
public final class SmartAutolog extends Module {
    private final SettingGroup general = settings.getDefaultGroup();
    private final Setting<Integer> health = integer("health", "Disconnect at or below raw health; 0 disables.", 6, 0, 19);
    private final Setting<Integer> rearm = integer("rearm-health", "Raw health points required after joining (20 = ten hearts). Must exceed logout health.", 20, 1, 100);
    private final Setting<Integer> stable = integer("rearm-stable-ticks", "Consecutive healthy ticks required after server health synchronization.", 20, 1, 1200);
    private final Setting<Boolean> predict = bool("predict-incoming-damage", "Disconnect if predicted damage would put you below the health threshold.", true);
    private final Setting<Integer> popLimit = integer("totem-pops", "Disconnect after this many pops while armed; 0 disables.", 0, 0, 100);
    private final Setting<Boolean> trusted = bool("only-trusted", "Disconnect when a non-friend player is rendered.", false);
    private final Setting<Boolean> instantDeath = bool("32K", "Disconnect for a nearby potentially lethal player attack.", false);
    private final Setting<Boolean> stopReconnect = bool("toggle-auto-reconnect", "Disable Phonkware AutoReconnect when Smart Autolog disconnects.", true);
    private final Setting<Set<EntityType<?>>> entities = general.add(new EntityTypeListSetting.Builder().name("entities")
        .description("Entity types to count near you while armed.").defaultValue(EntityType.END_CRYSTAL).build());
    private final Setting<Boolean> combined = bool("use-total-count", "Count all selected entity types together.", true);
    private final Setting<Integer> total = integer("combined-entity-threshold", "Combined entity count that triggers logout.", 10, 1, 1000);
    private final Setting<Integer> individual = integer("individual-entity-threshold", "Per-type count that triggers logout.", 2, 1, 1000);
    private final Setting<Integer> radius = integer("range", "Entity detection distance.", 5, 1, 128);
    private final HealthRecovery recovery = new HealthRecovery();
    private Object connection, player;
    private int generation, pops;
    private boolean disconnecting, conflictWarned;
    private String status = "Waiting for session", recoveryConfig = "";

    public SmartAutolog() {
        super(Feralmod.CATEGORY, "smart-autolog", "AutoLog-style protection that waits for confirmed health recovery after each connection.");
    }
    private Setting<Integer> integer(String name, String description, int value, int min, int max) {
        return general.add(new IntSetting.Builder().name(name).description(description).defaultValue(value).range(min, max).build());
    }
    private Setting<Boolean> bool(String name, String description, boolean value) {
        return general.add(new BoolSetting.Builder().name(name).description(description).defaultValue(value).build());
    }
    @Override public void onActivate() {
        reset();
        warning("Logout protection disarmed until fresh server health reaches the recovery threshold. Disable other AutoLog modules.");
    }
    @Override public void onDeactivate() { reset(); }
    public void reset() {
        generation++; recovery.reset(); pops = 0; disconnecting = false;
        serverHealth = Float.NaN;
        connection = mc.getNetworkHandler(); player = mc.player;
        recoveryConfig = health.get() + ":" + rearm.get() + ":" + stable.get();
        status = "Waiting for health";
    }
    @Subscribe private void receive(PacketEvent.Receive event) {
        var handler = mc.getNetworkHandler();
        if (handler == null) return;
        int token = generation;
        if (event.getPacket() instanceof HealthUpdateS2CPacket packet) {
            mc.execute(() -> {
                if (!isActive() || token != generation || mc.getNetworkHandler() != handler || mc.player == null) return;
                if (connection != handler || player != mc.player) { reset(); connection = handler; player = mc.player; }
                // Require world-applied health to agree before ticking recovery.
                serverHealth = packet.getHealth();
                recovery.synchronizedHealth();
            });
        } else if (event.getPacket() instanceof EntityStatusS2CPacket packet && packet.getStatus() == EntityStatuses.USE_TOTEM_OF_UNDYING) {
            mc.execute(() -> {
                if (!isActive() || token != generation || mc.getNetworkHandler() != handler || mc.world == null || !recovery.armed() || disconnecting) return;
                if (packet.getEntity(mc.world) == mc.player && popLimit.get() > 0 && ++pops >= popLimit.get()) disconnect("Totem pop limit reached");
            });
        }
    }
    private float serverHealth = Float.NaN;
    @Subscribe private void tick(TickEvent.Post event) {
        if (mc.player == null || mc.world == null || mc.getNetworkHandler() == null) { status = "Waiting for session"; return; }
        if (connection != mc.getNetworkHandler() || player != mc.player) { reset(); serverHealth = Float.NaN; }
        String config = health.get() + ":" + rearm.get() + ":" + stable.get();
        if (!config.equals(recoveryConfig)) { reset(); serverHealth = Float.NaN; }
        if (disconnecting) return;
        float hp = mc.player.getHealth();
        if (hp <= 0) { recovery.reset(); status = "Waiting for living player"; return; }
        if (!recovery.armed()) {
            status = rearm.get() <= health.get() && health.get() > 0 ? "Invalid recovery threshold" : "Waiting for health";
            if (Float.isNaN(serverHealth) || hp != serverHealth) { recovery.tick(0, health.get(), rearm.get(), stable.get()); return; }
            if (recovery.tick(hp, health.get(), rearm.get(), stable.get())) { pops = 0; status = "Armed"; info("Health recovered; logout protection armed."); }
            return;
        }
        status = "Armed";
        if (health.get() > 0 && hp <= health.get()) { disconnect("Low health: " + hp); return; }
        if (health.get() > 0 && predict.get() && hp + mc.player.getAbsorptionAmount() - Threats.possibleHealthReductions() < health.get()) {
            disconnect("Predicted incoming damage"); return;
        }
        Map<EntityType<?>, Integer> counts = new HashMap<>();
        int count = 0;
        for (Entity entity : mc.world.getEntities()) {
            if (entity instanceof PlayerEntity other && other != mc.player) {
                if (trusted.get() && !dev.phonk.Phonk.friendManager.isFriend(other.getName().getString())) { disconnect("Non-trusted player appeared"); return; }
                if (instantDeath.get() && mc.player.distanceTo(other) <= 8 && Threats.attackDamage(other) > hp + mc.player.getAbsorptionAmount()) {
                    disconnect("Potentially lethal player attack"); return;
                }
            }
            if (entities.get().contains(entity.getType()) && mc.player.distanceTo(entity) <= radius.get()) {
                count++;
                int typeCount = counts.merge(entity.getType(), 1, Integer::sum);
                if (!combined.get() && typeCount >= individual.get()) { disconnect("Selected entity count exceeded"); return; }
            }
        }
        if (combined.get() && count >= total.get()) disconnect("Combined entity count exceeded");
    }
    private void disconnect(String reason) {
        if (!isActive() || !recovery.armed() || disconnecting || mc.getNetworkHandler() == null) return;
        disconnecting = true;
        status = "Disconnecting";
        var reconnect = Modules.get().get(AutoReconnect.class);
        if (stopReconnect.get() && reconnect != null && reconnect.isEnabled()) reconnect.disable();
        mc.getNetworkHandler().onDisconnect(new DisconnectS2CPacket(Text.literal("[Smart Autolog] " + reason)));
    }
    @Override public String getInfoString() { return status; }
}
