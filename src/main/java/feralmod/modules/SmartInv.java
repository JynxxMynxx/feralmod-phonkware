package feralmod.modules;

import feralmod.Feralmod;
import feralmod.inventory.HotbarCycle;
import feralmod.spawnproof.DebugReport;
import dev.phonk.event.impl.network.DisconnectEvent;
import dev.phonk.event.impl.entity.player.TickEvent;
import feralmod.compat.settings.*;
import feralmod.compat.Module;
import dev.phonk.event.system.Subscribe;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.screen.slot.SlotActionType;
import java.util.*;

public final class SmartInv extends Module implements dev.phonk.api.addon.InventoryClaim {
    private static SmartInv instance;
    private final List<Setting<Boolean>> locks = new ArrayList<>();
    private final Setting<Boolean> components = settings.getDefaultGroup().add(new BoolSetting.Builder().name("component-aware")
        .description("Treat different components (including durability, names and contents) as unique items. Changes reset the cycle.").defaultValue(false).build());
    private final Setting<Integer> delay = settings.getDefaultGroup().add(new IntSetting.Builder().name("swap-delay")
        .description("Minimum client ticks between vanilla SWAP clicks. Limiter can impose a longer wait.").defaultValue(2).range(1, 100).build());
    private final Setting<Boolean> debug = settings.getDefaultGroup().add(new BoolSetting.Builder().name("debug")
        .description("Capture a bounded local Markdown debug report; enable before activating. Reports include inventory item identifiers.").defaultValue(false).build());
    private HotbarCycle cycle;
    private final ArrayDeque<HotbarCycle.Swap> pending = new ArrayDeque<>();
    private ItemStack[] expected;
    private List<Object> identityLayout;
    private Set<Object> unique;
    private boolean[] lockSnapshot;
    private boolean componentSnapshot;
    private Object player, world;
    private int request, cooldown, blockedTicks;
    private long tick;
    private DebugReport report;
    private String status = "Ready";
    @Override public boolean claimsInventorySlot(int slot) {
        // Protect the active permutation between paced clicks. Screen edits remain manual.
        if (!isActive() || mc.player == null || mc.currentScreen != null || cycle == null) return false;
        return slot >= 0 && slot < 36 && (slot >= 9 ? !pending.isEmpty() : !locks.get(slot).get());
    }

    public SmartInv() {
        super(Feralmod.CATEGORY, "smart-inv", "Scroll past either hotbar end to cycle unlocked slots through unique inventory items.");
        var group = settings.createGroup("Locked Hotbar Slots");
        for (int i = 1; i <= 9; i++) locks.add(group.add(new BoolSetting.Builder().name("lock-slot-" + i)
            .description("Never move this slot's contents; it remains selectable.").defaultValue(false).build()));
        instance = this;
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(client -> finish("Client shutdown"));
    }
    @Override public void onActivate() { reset("Activated"); startReport(); }
    @Override public void onDeactivate() { finish("Module disabled"); reset("Disabled"); }
    @Override public String getInfoString() { return status; }
    private void startReport() {
        if (!debug.get() || report != null) return;
        report = new DebugReport("Smart Inv", "smart-inv");
        report.detail("Version", "Feralmod Phonkware 2.0.0; Minecraft 1.21.11");
        report.detail("Settings", "locks=" + Arrays.toString(locked()) + "; components=" + components.get() + "; delay=" + delay.get());
        report.detail("Loaded mods", net.fabricmc.loader.api.FabricLoader.getInstance().getAllMods().stream()
            .map(m -> m.getMetadata().getId() + "=" + m.getMetadata().getVersion().getFriendlyString()).sorted().toList());
    }
    private void event(String message) { if (report != null) report.event(tick, message); }
    private void count(String name) { if (report != null) report.count(name); }
    private void finish(String reason) {
        if (report == null) return;
        report.detail("Final state", status + "; pending=" + pending.size() + "; page=" + (cycle == null ? "none" : cycle.page()));
        try {
            var path = report.write(mc.runDirectory.toPath().resolve("generated/feralmod"), reason);
            if (path != null) info("Smart Inv debug report: " + path);
        } catch (java.io.IOException e) { warning("Could not write Smart Inv debug report: " + e.getMessage()); }
        report = null;
    }
    @Subscribe private void left(DisconnectEvent e) { finish("Disconnected"); reset("Disconnected"); player = world = null; }
    private boolean[] locked() {
        boolean[] result = new boolean[9];
        for (int i = 0; i < 9; i++) result[i] = locks.get(i).get()
            || dev.phonk.util.inventory.SlotClaims.claimedExcept(i, this);
        return result;
    }
    private void reset(String reason) {
        event("Cycle invalidated: " + reason); count("resets");
        cycle = null; pending.clear(); expected = null; identityLayout = null; unique = null;
        request = cooldown = blockedTicks = 0; status = reason;
    }
    public static void scrolled(double amount, int selected, int size) {
        SmartInv m = instance;
        if (m == null || !m.isActive() || amount == 0 || size != 9 || dev.phonk.pingbypass.PingBypassModules.isViewer()) return;
        if (m.mc.player == null || m.mc.currentScreen != null || !m.mc.isWindowFocused() || !m.mc.mouse.isCursorLocked()
            || UnfocusedInputGuard.blocked() || m.mc.player.isSpectator()) return;
        // Vanilla Scroller subtracts sign(amount), not the raw wheel magnitude.
        int direction = amount > 0 ? -1 : 1;
        if ((selected == 0 && direction < 0) || (selected == 8 && direction > 0)) {
            if (!m.pending.isEmpty() || m.request != 0) { m.count("busy-scrolls-ignored"); return; }
            m.request = direction;
            m.event("Boundary request direction=" + direction); m.count("boundary-requests");
        }
    }
    private ItemStack[] snapshot() {
        ItemStack[] result = new ItemStack[36];
        for (int i = 0; i < 36; i++) result[i] = mc.player.getInventory().getStack(i).copy();
        return result;
    }
    private Object identity(ItemStack stack) {
        if (stack.isEmpty()) return null;
        return components.get() ? new Identity(stack.copyWithCount(1)) : stack.getItem();
    }
    private record Identity(ItemStack stack) {
        @Override public boolean equals(Object other) { return other instanceof Identity i && ItemStack.areItemsAndComponentsEqual(stack, i.stack); }
        @Override public int hashCode() { return ItemStack.hashCode(stack); }
    }
    private List<Object> identities(ItemStack[] stacks) {
        List<Object> result = new ArrayList<>();
        for (ItemStack stack : stacks) result.add(identity(stack));
        return result;
    }
    private Set<Object> types(List<Object> identities) { Set<Object> out = new HashSet<>(identities); out.remove(null); return out; }
    private boolean sameStacks(ItemStack[] actual) {
        for (int i = 0; i < 36; i++) {
            ItemStack a = actual[i].copyWithCount(1), b = expected[i].copyWithCount(1);
            if (!components.get()) {
                a.remove(net.minecraft.component.DataComponentTypes.DAMAGE);
                b.remove(net.minecraft.component.DataComponentTypes.DAMAGE);
            }
            if (!ItemStack.areItemsAndComponentsEqual(a, b)) return false;
        }
        return true;
    }
    private void rebuild(ItemStack[] actual, String reason) {
        event("Rebuild: " + reason); count("rebuilds");
        expected = actual;
        identityLayout = identities(actual);
        unique = types(identityLayout);
        lockSnapshot = locked(); componentSnapshot = components.get();
        List<Object> eligible = new ArrayList<>(identityLayout);
        for (int i=9;i<36;i++) if (dev.phonk.util.inventory.SlotClaims.claimedExcept(i, this)) eligible.set(i, null);
        cycle = new HotbarCycle(eligible, lockSnapshot);
        if (report != null) report.detail("Last inventory item types", Arrays.stream(actual)
            .map(s -> s.isEmpty() ? "empty" : Registries.ITEM.getId(s.getItem()).toString()).toList());
        status = "Page 1/" + cycle.size();
    }
    @Subscribe private void tick(TickEvent.Pre e) {
        tick++;
        try { update(); }
        catch (RuntimeException ex) {
            if (report != null) report.exception(tick, ex);
            warning("Smart Inv stopped after an inventory integration error: " + ex.getMessage());
            finish("Integration error"); if (isActive()) toggle();
        }
    }
    private void update() {
        if (mc.player == null || mc.world == null) return;
        if (player != mc.player || world != mc.world) {
            if (player != null) finish("Player/world changed");
            reset("Player/world changed"); player = mc.player; world = mc.world; startReport();
        }
        if (!mc.player.isAlive()) { finish("Player died"); reset("Player died"); return; }
        if (mc.currentScreen != null || mc.player.currentScreenHandler != mc.player.playerScreenHandler
            || !mc.player.currentScreenHandler.getCursorStack().isEmpty() || mc.player.isCreative() || mc.player.isSpectator()) {
            reset("Inventory screen or incompatible player state"); return;
        }
        if (cycle != null && (!Arrays.equals(lockSnapshot, locked()) || componentSnapshot != components.get())) reset("Settings changed");
        ItemStack[] actual = snapshot();
        if (cycle == null) { int wanted = request; rebuild(actual, "Initial inventory"); request = wanted; }
        else {
            List<Object> ids = identities(actual);
            if (!types(ids).equals(unique) || !ids.equals(identityLayout) || !sameStacks(actual)) {
                // A changed layout or server correction invalidates permutation history; never blindly retry.
                pending.clear(); request = 0; rebuild(actual, "Item set/layout changed or server correction");
            } else {
                // Refresh counts/durability without losing the cycle in item-type mode.
                expected = actual;
            }
        }
        if (!mc.isWindowFocused() || !mc.mouse.isCursorLocked() || UnfocusedInputGuard.blocked()) { request = 0; return; }
        if (request != 0 && pending.isEmpty()) {
            int direction = request; request = 0;
            pending.addAll(cycle.move(direction));
            event("Page=" + (cycle.page() + 1) + "/" + cycle.size() + "; planned swaps=" + pending.size()); count("page-requests");
        }
        if (pending.isEmpty()) { status = "Page " + (cycle.page() + 1) + "/" + cycle.size(); blockedTicks = 0; return; }
        if (mc.player.isSprinting() || mc.player.isSneaking() || mc.player.isUsingItem()
            || mc.options.attackKey.isPressed() || mc.options.useKey.isPressed()
            || mc.player.getVelocity().horizontalLengthSquared() > 0.0001) {
            status = "Waiting for idle";
            if (++blockedTicks > 200) { reset("Idle wait timed out; history cleared"); }
            return;
        }
        if (cooldown > 0) { cooldown--; return; }
        if (!dev.phonk.Phonk.packetBudget.allowAutomation(3, 0, 1, 0)) {
            status = "Waiting for packet budget"; count("budget-deferrals");
            if (++blockedTicks > 200) reset("Budget wait timed out");
            return;
        }
        HotbarCycle.Swap swap = pending.peekFirst();
        if (locks.get(swap.hotbar()).get()) { reset("Slot locked during swap"); return; }
        if (dev.phonk.util.inventory.SlotClaims.claimedExcept(swap.hotbar(), this) || dev.phonk.util.inventory.SlotClaims.claimedExcept(swap.inventory(), this)) {
            reset("Slot claimed by another inventory module"); return;
        }
        var lease = dev.phonk.Phonk.swapManager.acquireLease("FeralmodSmartInv", -50);
        if (lease == null) { status = "Waiting for inventory owner"; if (++blockedTicks > 200) reset("Inventory owner wait timed out"); return; }
        blockedTicks = 0;
        pending.removeFirst();
        // Main inventory indices 9..35 map directly to the player handler's slots.
        try { mc.interactionManager.clickSlot(mc.player.playerScreenHandler.syncId, swap.inventory(), swap.hotbar(), SlotActionType.SWAP, mc.player); }
        finally { dev.phonk.Phonk.swapManager.release(lease); }
        if (dev.phonk.Phonk.hotbarProtection != null) dev.phonk.Phonk.hotbarProtection.acceptCurrentSlot(swap.hotbar());
        ItemStack temp = expected[swap.inventory()]; expected[swap.inventory()] = expected[swap.hotbar()]; expected[swap.hotbar()] = temp;
        ItemStack[] predicted = snapshot();
        for (int i = 0; i < 36; i++) if (!ItemStack.areEqual(predicted[i], expected[i])) { reset("Unexpected local swap result"); return; }
        identityLayout = identities(expected);
        cooldown = delay.get() - 1;
        count("swaps"); event("SWAP inventory=" + swap.inventory() + " hotbar=" + (swap.hotbar() + 1));
    }
}
