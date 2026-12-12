package pl.pvphud.gui;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import pl.pvphud.ModConfig;
import pl.pvphud.hud.Potions;
import pl.pvphud.util.Gfx;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Wybór itemów do licznika: wyszukiwarka i siatka, kliknięcie dodaje lub usuwa item. */
public class ItemPickerScreen extends Screen {
    private static final int CELL = 22;

    private final Screen parent;
    private TextFieldWidget search;
    private final List<Item> all = new ArrayList<>();
    private List<Item> shown = new ArrayList<>();
    private double scroll;
    private Item sub;                       // wybrana mikstura: pokazujemy jej kategorie
    private final List<Map.Entry<String, String>> cats = new ArrayList<>();
    private int px, py, pw, ph, gx, gy, gw, gh, cols;

    public ItemPickerScreen(Screen parent) {
        super(Text.literal("Wybierz itemy"));
        this.parent = parent;
        for (Item i : Registries.ITEM) {
            if (i != Items.AIR) all.add(i);
        }
    }

    @Override
    protected void init() {
        pw = Math.min(width - 40, 380);
        ph = Math.min(height - 40, 260);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        search = new TextFieldWidget(textRenderer, px + 12, py + 28, pw - 24, 16, Text.literal("Szukaj"));
        search.setPlaceholder(Text.literal("Szukaj itemu..."));
        search.setChangedListener(s -> refilter());
        addDrawableChild(search);
        setInitialFocus(search);
        gx = px + 12;
        gy = py + 52;
        gw = pw - 24;
        gh = ph - 52 - 22;
        cols = Math.max(1, gw / CELL);
        refilter();
    }

    private void refilter() {
        String q = search == null ? "" : search.getText().toLowerCase(Locale.ROOT).trim();
        if (sub != null) {
            cats.clear();
            for (Map.Entry<String, String> e : Potions.categories().entrySet()) {
                if (q.isEmpty() || e.getValue().toLowerCase(Locale.ROOT).contains(q) || e.getKey().contains(q.replace(' ', '_')))
                    cats.add(e);
            }
            scroll = 0;
            return;
        }
        shown = new ArrayList<>();
        for (Item i : all) {
            if (q.isEmpty() || Registries.ITEM.getId(i).getPath().contains(q.replace(' ', '_'))
                    || i.getName().getString().toLowerCase(Locale.ROOT).contains(q)) shown.add(i);
        }
        scroll = 0;
    }

    private int maxScroll() {
        if (sub != null) return Math.max(0, cats.size() * 18 - gh);
        int rows = (shown.size() + cols - 1) / cols;
        return Math.max(0, rows * CELL - gh);
    }

    @Override
    public void renderBackground(DrawContext c, int mx, int my, float d) {
        c.fill(0, 0, width, height, 0x66000000);
    }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        ModConfig k = ModConfig.I;
        TextRenderer tr = textRenderer;
        renderBackground(c, mx, my, delta);
        Gfx.rounded(c, px, py, pw, ph, k.menuRadius, Gfx.withAlpha(k.menuColor, Math.max(0.85f, k.menuOpacity)));
        Gfx.ring(c, px, py, pw, ph, k.menuRadius, Gfx.withAlpha(k.accent, 0.8f));
        if (sub == null) c.drawTextWithShadow(tr, "Wybierz itemy do licznika", px + 14, py + 10, k.accent);
        String cnt = ModConfig.I.counterItems.size() + " wybranych";
        c.drawTextWithShadow(tr, cnt, px + pw - 14 - tr.getWidth(cnt), py + 10, 0xFF9AA0B5);

        if (sub != null) {
            renderCats(c, tr, mx, my);
            super.render(c, mx, my, delta);
            return;
        }
        c.enableScissor(gx, gy, gx + gw, gy + gh);
        Item hover = null;
        int off = (int) scroll;
        for (int i = 0; i < shown.size(); i++) {
            int x = gx + (i % cols) * CELL;
            int y = gy + (i / cols) * CELL - off;
            if (y + CELL < gy || y > gy + gh) continue;
            Item it = shown.get(i);
            String iid = Registries.ITEM.getId(it).toString();
            boolean sel = Potions.isPotionItem(it) ? !Potions.entriesFor(ModConfig.I.counterItems, iid).isEmpty()
                    : ModConfig.I.counterItems.contains(iid);
            boolean over = mx >= x && mx < x + CELL && my >= y && my < y + CELL
                    && mx >= gx && mx < gx + gw && my >= gy && my < gy + gh;
            if (sel) Gfx.rounded(c, x + 1, y + 1, CELL - 2, CELL - 2, 4, Gfx.withAlpha(k.accent, 0.55f));
            else if (over) Gfx.rounded(c, x + 1, y + 1, CELL - 2, CELL - 2, 4, 0x33FFFFFF);
            c.drawItem(new ItemStack(it), x + 3, y + 3);
            if (over) hover = it;
        }
        c.disableScissor();
        drawDone(c, tr, mx, my);
        if (hover != null) c.drawTooltip(tr, hover.getName(), mx, my);

        super.render(c, mx, my, delta);
    }

    private void drawDone(DrawContext c, TextRenderer tr, int mx, int my) {
        ModConfig k = ModConfig.I;
        int bx = px + pw - 84, by = py + ph - 22;
        boolean over = mx >= bx && mx < bx + 72 && my >= by && my < by + 16;
        Gfx.rounded(c, bx, by, 72, 16, 6, over ? k.accent : Gfx.withAlpha(k.accent, 0.7f));
        c.drawCenteredTextWithShadow(tr, sub != null ? "Wróć" : "Gotowe", bx + 36, by + 4, 0xFFFFFFFF);
    }

    /** Lista kategorii mikstur (bez poziomów i czasów). */
    private void renderCats(DrawContext c, TextRenderer tr, int mx, int my) {
        ModConfig k = ModConfig.I;
        String itemId = Registries.ITEM.getId(sub).toString();
        c.drawTextWithShadow(tr, sub.getName().getString() + " - wybierz rodzaje", px + 14, py + 10, k.accent);
        c.enableScissor(gx, gy, gx + gw, gy + gh);
        int off = (int) scroll;
        for (int i = 0; i < cats.size(); i++) {
            int y = gy + i * 18 - off;
            if (y + 18 < gy || y > gy + gh) continue;
            Map.Entry<String, String> e = cats.get(i);
            boolean sel = ModConfig.I.counterItems.contains(itemId + "|" + e.getKey());
            boolean over = mx >= gx && mx < gx + gw && my >= y && my < y + 18 && my >= gy && my < gy + gh;
            if (sel) Gfx.rounded(c, gx, y + 1, gw, 16, 5, Gfx.withAlpha(k.accent, 0.55f));
            else if (over) Gfx.rounded(c, gx, y + 1, gw, 16, 5, 0x33FFFFFF);
            c.drawItem(Potions.stackFor(sub, e.getKey()), gx + 2, y);
            c.drawTextWithShadow(tr, e.getValue(), gx + 24, y + 5, 0xFFFFFFFF);
            if (sel) c.drawTextWithShadow(tr, "OK", gx + gw - 18, y + 5, 0xFFFFFFFF);
        }
        c.disableScissor();
        drawDone(c, tr, mx, my);
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubled) {
        double mx = click.x(), my = click.y();
        int button = click.button();
        if (super.mouseClicked(click, doubled)) return true;
        int bx = px + pw - 84, by = py + ph - 22;
        if (mx >= bx && mx < bx + 72 && my >= by && my < by + 16) {
            if (sub != null) {
                sub = null;
                refilter();
            } else close();
            return true;
        }
        if (sub != null) {
            if (mx >= gx && mx < gx + gw && my >= gy && my < gy + gh) {
                int idx = (int) ((my - gy + scroll) / 18);
                if (idx >= 0 && idx < cats.size()) {
                    String entry = Registries.ITEM.getId(sub) + "|" + cats.get(idx).getKey();
                    if (!ModConfig.I.counterItems.remove(entry)) ModConfig.I.counterItems.add(entry);
                    ModConfig.save();
                }
                return true;
            }
            return false;
        }
        if (mx >= gx && mx < gx + gw && my >= gy && my < gy + gh) {
            int col = (int) ((mx - gx) / CELL);
            int row = (int) ((my - gy + scroll) / CELL);
            int idx = row * cols + col;
            if (col < cols && idx >= 0 && idx < shown.size()) {
                Item clicked = shown.get(idx);
                if (Potions.isPotionItem(clicked)) {
                    sub = clicked;
                    search.setText("");
                    refilter();
                    return true;
                }
                String id = Registries.ITEM.getId(clicked).toString();
                if (!ModConfig.I.counterItems.remove(id)) ModConfig.I.counterItems.add(id);
                ModConfig.save();
            }
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double h, double v) {
        scroll = MathHelper.clamp(scroll - v * CELL * 2, 0, maxScroll());
        return true;
    }

    @Override
    public void removed() {
        ModConfig.save();
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }
}
