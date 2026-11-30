package feralmod.modules;

import feralmod.Feralmod;
import feralmod.EnchantmentSignature;
import net.minecraft.registry.Registries;
import java.util.Map;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import feralmod.compat.settings.BoolSetting;
import feralmod.compat.settings.Setting;
import feralmod.compat.Module;
import dev.phonk.event.system.Subscribe;
import feralmod.compat.EventPriority;
import net.minecraft.client.gui.tooltip.TooltipComponent;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.tooltip.TooltipData;

import java.util.ArrayList;
import java.util.List;

public class ShulkerEview extends Module {
    private final Setting<Boolean> includeBooks = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("include-enchanted-books").description("Include stored enchantments on books.").defaultValue(true).build());
    private final Setting<Boolean> showCounts = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("show-item-counts").description("Show item quantities next to item names.").defaultValue(true).build());
    private final ItemStack[] contents = new ItemStack[27];
    private final Object2IntMap<RegistryEntry<Enchantment>> enchantments = new Object2IntOpenHashMap<>();
    private ItemStack lastStack = ItemStack.EMPTY;
    private int page;
    private int pageCount;
    private long lastDraw;

    public ShulkerEview() {
        super(Feralmod.CATEGORY, "shulker-eview", "Shows grouped enchantment information for items in shulker boxes.");
    }


    /** Also used by the ItemStack return hook, regardless of the inventory screen. */
    public TooltipData decorate(ItemStack hovered, TooltipData existing) {
        if (existing instanceof ShulkerEviewTooltipComponent) return existing;
        if (mc.world == null || mc.player == null || hovered == null || !isShulker(hovered)) return existing;
        if (!ItemStack.areEqual(lastStack, hovered)) {
            page = 0;
            pageCount = 0;
            lastDraw = 0;
            lastStack = hovered.copy();
        }

        java.util.Arrays.fill(contents, ItemStack.EMPTY);
        var container = hovered.get(DataComponentTypes.CONTAINER);
        if (container != null) { var list = container.stream().toList(); for (int i=0;i<Math.min(27,list.size());i++) contents[i]=list.get(i); }
        List<EnchantedItem> items = new ArrayList<>();
        Map<String, EnchantedItem> groups = new java.util.TreeMap<>();

        for (ItemStack stack : contents) {
            if (stack == null || stack.isEmpty()) continue;
            if (!includeBooks.get() && stack.isOf(Items.ENCHANTED_BOOK)) continue;

            enchantments.clear();
            var applied = stack.get(DataComponentTypes.ENCHANTMENTS);
            var stored = stack.get(DataComponentTypes.STORED_ENCHANTMENTS);
            if (applied != null) applied.getEnchantmentEntries().forEach(e -> enchantments.put(e.getKey(), e.getIntValue()));
            if (stored != null) stored.getEnchantmentEntries().forEach(e -> enchantments.put(e.getKey(), e.getIntValue()));
            if (enchantments.isEmpty()) continue;

            List<EnchantmentLine> lines = new ArrayList<>();
            for (Object2IntMap.Entry<RegistryEntry<Enchantment>> entry : enchantments.object2IntEntrySet()) {
                lines.add(new EnchantmentLine(Enchantment.getName(entry.getKey(), entry.getIntValue())));
            }
            lines.sort(java.util.Comparator.comparing(line -> line.text().getString()));

            String key = new EnchantmentSignature(Registries.ITEM.getId(stack.getItem()).toString(),
                componentEntries(stack, DataComponentTypes.ENCHANTMENTS),
                componentEntries(stack, DataComponentTypes.STORED_ENCHANTMENTS)).sortKey();
            EnchantedItem old = groups.get(key);
            ItemStack icon = stack.getItem().getDefaultStack();
            groups.put(key, new EnchantedItem(icon, List.copyOf(lines), stack.getCount() + (old == null ? 0 : old.count())));
        }
        items.addAll(groups.values());

        if (!items.isEmpty()) {
            TooltipComponent preview = null;
            return new ShulkerEviewTooltipComponent(items, preview, showCounts.get(), page, this::onDraw);
        }
        pageCount = 0;
        lastDraw = 0;
        return existing;
    }

    private static Map<String, Integer> componentEntries(ItemStack stack, net.minecraft.component.ComponentType<net.minecraft.component.type.ItemEnchantmentsComponent> type) {
        var component = stack.get(type);
        if (component == null) return Map.of();
        Map<String, Integer> result = new java.util.TreeMap<>();
        component.getEnchantmentEntries().forEach(e -> result.put(e.getKey().getKey().orElseThrow().getValue().toString(), e.getIntValue()));
        return result;
    }

    @Subscribe
    private void onTick(dev.phonk.event.impl.entity.player.TickEvent.Post event) {
        if (mc.currentScreen == null || System.nanoTime() - lastDraw > 500_000_000L) {
            pageCount = 0;
            page = 0;
            lastStack = ItemStack.EMPTY;
        }
    }

    private void onDraw(int pages) {
        pageCount = pages;
        page = Math.min(page, pages - 1);
        lastDraw = System.nanoTime();
    }

    public boolean scroll(double amount) {
        if (mc.currentScreen == null || pageCount < 2 || System.nanoTime() - lastDraw > 150_000_000L) return false;
        if (!InputUtil.isKeyPressed(mc.getWindow(), GLFW.GLFW_KEY_LEFT_SHIFT)
            && !InputUtil.isKeyPressed(mc.getWindow(), GLFW.GLFW_KEY_RIGHT_SHIFT)) return false;
        if (amount == 0) return false;
        page = Math.floorMod(page + (amount < 0 ? 1 : -1), pageCount);
        return true;
    }

    @Override
    public void onDeactivate() {
        lastStack = ItemStack.EMPTY;
        page = 0;
        pageCount = 0;
        lastDraw = 0;
    }

    private boolean isShulker(ItemStack stack) {
        return stack.getItem() == Items.SHULKER_BOX
            || stack.getItem() == Items.WHITE_SHULKER_BOX
            || stack.getItem() == Items.ORANGE_SHULKER_BOX
            || stack.getItem() == Items.MAGENTA_SHULKER_BOX
            || stack.getItem() == Items.LIGHT_BLUE_SHULKER_BOX
            || stack.getItem() == Items.YELLOW_SHULKER_BOX
            || stack.getItem() == Items.LIME_SHULKER_BOX
            || stack.getItem() == Items.PINK_SHULKER_BOX
            || stack.getItem() == Items.GRAY_SHULKER_BOX
            || stack.getItem() == Items.LIGHT_GRAY_SHULKER_BOX
            || stack.getItem() == Items.CYAN_SHULKER_BOX
            || stack.getItem() == Items.PURPLE_SHULKER_BOX
            || stack.getItem() == Items.BLUE_SHULKER_BOX
            || stack.getItem() == Items.BROWN_SHULKER_BOX
            || stack.getItem() == Items.GREEN_SHULKER_BOX
            || stack.getItem() == Items.RED_SHULKER_BOX
            || stack.getItem() == Items.BLACK_SHULKER_BOX;
    }

    public record EnchantedItem(ItemStack stack, List<EnchantmentLine> enchantments, int count) {}
    public record EnchantmentLine(Text text) {}
}
