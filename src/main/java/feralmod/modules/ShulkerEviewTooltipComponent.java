package feralmod.modules;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.tooltip.TooltipComponent;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/** Bounded, paged enchantment panel rendered beside the host's existing preview. */
public final class ShulkerEviewTooltipComponent implements TooltipComponent, net.minecraft.item.tooltip.TooltipData {
    private static final int LINE = 10;
    private static final int GAP = 4;
    private final TooltipComponent preview;
    private final List<List<Row>> pages;
    private final int page;
    private final int width;
    private final int panelHeight;
    private final int previewHeight;
    private final IntConsumer drawn;

    public ShulkerEviewTooltipComponent(List<ShulkerEview.EnchantedItem> items, TooltipComponent preview,
                                      boolean showCounts, int requestedPage, IntConsumer drawn) {
        MinecraftClient mc = MinecraftClient.getInstance();
        TextRenderer font = mc.textRenderer;
        this.drawn = drawn;
        this.preview = preview;
        previewHeight = preview == null ? 0 : preview.getHeight(font) + GAP;
        width = Math.max(100, Math.min(300, mc.getWindow().getScaledWidth() - 24));
        int textWidth = Math.max(30, width - 32);
        List<Row> rows = new ArrayList<>();
        for (ShulkerEview.EnchantedItem item : items) {
            Text name = item.stack().getName().copy();
            if (showCounts) name = name.copy().append(" x" + item.count());
            boolean first = true;
            for (OrderedText line : font.wrapLines(name, textWidth)) {
                rows.add(new Row(line, first ? item.stack() : null, true));
                first = false;
            }
            for (ShulkerEview.EnchantmentLine enchantment : item.enchantments()) {
                for (OrderedText line : font.wrapLines(enchantment.text(), textWidth)) {
                    rows.add(new Row(line, null, false));
                }
            }
            rows.add(new Row(Text.empty().asOrderedText(), null, false));
        }
        // Leave room for the vanilla tooltip heading, summary and preview at common GUI scales.
        int available = Math.max(30, mc.getWindow().getScaledHeight() - previewHeight - 150);
        int rowsPerPage = Math.max(1, Math.min(24, (available - 34) / LINE));
        pages = new ArrayList<>();
        for (int i = 0; i < rows.size(); i += rowsPerPage) {
            pages.add(List.copyOf(rows.subList(i, Math.min(i + rowsPerPage, rows.size()))));
        }
        if (pages.isEmpty()) pages.add(List.of());
        page = Math.min(Math.max(0, requestedPage), pages.size() - 1);
        panelHeight = 34 + pages.get(page).size() * LINE;
    }

    public TooltipComponent getComponent() { return this; }

    @Override
    public int getHeight(TextRenderer font) { return previewHeight + panelHeight; }

    @Override
    public int getWidth(TextRenderer font) {
        return Math.max(width, preview == null ? 0 : preview.getWidth(font));
    }

    @Override
    public void drawItems(TextRenderer font, int x, int y, int width, int height, DrawContext context) {
        drawn.accept(pages.size());
        if (preview != null) preview.drawItems(font, x, y, width, previewHeight - GAP, context);
        int top = y + previewHeight;
        context.fill(x, top, x + this.width, top + panelHeight, 0xF0181220);
        context.fill(x, top, x + this.width, top + 1, 0xFF9977CC);
        context.drawTextWithShadow(font, "Shulker Eview", x + 5, top + 5, 0xFFDDCCFF);
        int rowY = top + 18;
        for (Row row : pages.get(page)) {
            if (row.icon != null) {
                context.drawItem(row.icon, x + 5, rowY);
            }
            context.drawTextWithShadow(font, row.text, x + 24, rowY, row.heading ? 0xFFFFFFFF : 0xFFBBBBBB);
            rowY += LINE;
        }
        String footer = pages.size() > 1 ? (page + 1) + "/" + pages.size() + " - Shift + scroll" : "Enchanted contents";
        context.drawTextWithShadow(font, footer, x + 5, top + panelHeight - 12, 0xFF9988AA);
    }

    private record Row(OrderedText text, net.minecraft.item.ItemStack icon, boolean heading) {}
}
