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
import pl.pvphud.util.Gfx;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Wybór itemów do licznika: wyszukiwarka i siatka, kliknięcie dodaje lub usuwa item. */
public class ItemPickerScreen extends Screen {
    private static final int CELL = 22;

    private final Screen parent;
    private TextFieldWidget search;
    private final List<Item> all = new ArrayList<>();
    private List<Item> shown = new ArrayList<>();
    private double scroll;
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
        shown = new ArrayList<>();
        for (Item i : all) {
            if (q.isEmpty() || Registries.ITEM.getId(i).getPath().contains(q.replace(' ', '_'))
                    || i.getName().getString().toLowerCase(Locale.ROOT).contains(q)) shown.add(i);
        }
        scroll = 0;
    }

    private int maxScroll() {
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
        c.drawTextWithShadow(tr, "Wybierz itemy do licznika", px + 14, py + 10, k.accent);
        String cnt = ModConfig.I.counterItems.size() + " wybranych";
        c.drawTextWithShadow(tr, cnt, px + pw - 14 - tr.getWidth(cnt), py + 10, 0xFF9AA0B5);

        c.enableScissor(gx, gy, gx + gw, gy + gh);
        Item hover = null;
        int off = (int) scroll;
        for (int i = 0; i < shown.size(); i++) {
            int x = gx + (i % cols) * CELL;
            int y = gy + (i / cols) * CELL - off;
            if (y + CELL < gy || y > gy + gh) continue;
            Item it = shown.get(i);
            boolean sel = ModConfig.I.counterItems.contains(Registries.ITEM.getId(it).toString());
            boolean over = mx >= x && mx < x + CELL && my >= y && my < y + CELL
                    && mx >= gx && mx < gx + gw && my >= gy && my < gy + gh;
            if (sel) Gfx.rounded(c, x + 1, y + 1, CELL - 2, CELL - 2, 4, Gfx.withAlpha(k.accent, 0.55f));
            else if (over) Gfx.rounded(c, x + 1, y + 1, CELL - 2, CELL - 2, 4, 0x33FFFFFF);
            c.drawItem(new ItemStack(it), x + 3, y + 3);
            if (over) hover = it;
        }
        c.disableScissor();

        if (hover != null) c.drawTooltip(tr, hover.getName(), mx, my);

        int bx = px + pw - 84, by = py + ph - 22;
        boolean over = mx >= bx && mx < bx + 72 && my >= by && my < by + 16;
        Gfx.rounded(c, bx, by, 72, 16, 6, over ? k.accent : Gfx.withAlpha(k.accent, 0.7f));
        c.drawCenteredTextWithShadow(tr, "Gotowe", bx + 36, by + 4, 0xFFFFFFFF);
        super.render(c, mx, my, delta);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        int bx = px + pw - 84, by = py + ph - 22;
        if (mx >= bx && mx < bx + 72 && my >= by && my < by + 16) {
            close();
            return true;
        }
        if (mx >= gx && mx < gx + gw && my >= gy && my < gy + gh) {
            int col = (int) ((mx - gx) / CELL);
            int row = (int) ((my - gy + scroll) / CELL);
            int idx = row * cols + col;
            if (col < cols && idx >= 0 && idx < shown.size()) {
                String id = Registries.ITEM.getId(shown.get(idx)).toString();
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
