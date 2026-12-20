package pl.pvphud.gui;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;
import pl.pvphud.ModConfig;
import pl.pvphud.render.KillEffects;
import pl.pvphud.util.Gfx;

/**
 * GUI "Kill efekty": przewijana siatka kart. Każda karta ma ikonę (model gracza z danym efektem) i dwa przyciski:
 * "Zobacz" (podgląd z wolną kamerą) oraz "Użyj" (ustawia efekt jako aktywny).
 */
public class KillEffectsScreen extends Screen {
    private static final int CARD_W = 112, CARD_H = 156, GAP = 10, ICON_H = 112, BTN_H = 16;

    private final Screen parent;
    private double scroll;
    private int px, py, pw, ph, gx, gy, gw, gh, cols;

    public KillEffectsScreen(Screen parent) {
        super(Text.literal("Kill efekty"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        pw = Math.min(width - 30, 460);
        ph = Math.min(height - 30, 310);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        gx = px + 12;
        gy = py + 32;
        gw = pw - 24;
        gh = ph - 32 - 28;
        cols = Math.max(1, (gw + GAP) / (CARD_W + GAP));
    }

    private int cardX(int i) {
        int rowW = cols * CARD_W + (cols - 1) * GAP;
        return gx + (gw - rowW) / 2 + (i % cols) * (CARD_W + GAP);
    }

    private int cardY(int i) {
        return gy + (i / cols) * (CARD_H + GAP) - (int) scroll;
    }

    private int maxScroll() {
        int rows = (KillEffects.ALL.size() + cols - 1) / cols;
        return Math.max(0, rows * (CARD_H + GAP) - GAP - gh);
    }

    @Override
    public void renderBackground(DrawContext c, int mx, int my, float d) {
        c.fill(0, 0, width, height, 0x88000000);
    }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        ModConfig k = ModConfig.I;
        TextRenderer tr = textRenderer;
        renderBackground(c, mx, my, delta);
        Gfx.rounded(c, px, py, pw, ph, k.menuRadius, Gfx.withAlpha(k.menuColor, Math.max(0.9f, k.menuOpacity)));
        Gfx.ring(c, px, py, pw, ph, k.menuRadius, Gfx.withAlpha(k.accent, 0.8f));
        c.drawTextWithShadow(tr, "Kill efekty", px + 14, py + 12, k.accent);

        float time = (Util.getMeasuringTimeMs() % 100000L) / 1000f;
        c.enableScissor(gx, gy, gx + gw, gy + gh);
        for (int i = 0; i < KillEffects.ALL.size(); i++) {
            int x = cardX(i), y = cardY(i);
            if (y + CARD_H < gy || y > gy + gh) continue;
            KillEffects.Effect e = KillEffects.ALL.get(i);
            boolean used = e.id().equals(k.killFx) && k.killFxEnabled;
            Gfx.rounded(c, x, y, CARD_W, CARD_H, 8, 0x33FFFFFF);
            Gfx.rounded(c, x + 1, y + 1, CARD_W - 2, CARD_H - 2, 8, 0xFF1B1D26);
            if (used) Gfx.ring(c, x, y, CARD_W, CARD_H, 8, k.accent);
            // ikona: model gracza z efektem (pole przycinane do karty)
            c.enableScissor(Math.max(x, gx), Math.max(y, gy), Math.min(x + CARD_W, gx + gw), Math.min(y + ICON_H, gy + gh));
            KillEffects.drawIcon(c, e, x + 4, y + 4, CARD_W - 8, ICON_H - 4, mx, my, time);
            c.disableScissor();
            c.enableScissor(gx, gy, gx + gw, gy + gh);
            c.drawCenteredTextWithShadow(tr, e.name(), x + CARD_W / 2, y + ICON_H + 2, 0xFFE6E8EE);
            int by = y + CARD_H - BTN_H - 6, bw = (CARD_W - 18) / 2;
            button(c, tr, x + 6, by, bw, "Zobacz", false, over(mx, my, x + 6, by, bw));
            button(c, tr, x + 12 + bw, by, bw, used ? "Używany" : "Użyj", used, over(mx, my, x + 12 + bw, by, bw));
        }
        c.disableScissor();

        int bx = px + pw - 84, by = py + ph - 24;
        boolean back = mx >= bx && mx < bx + 72 && my >= by && my < by + 16;
        Gfx.rounded(c, bx, by, 72, 16, 6, back ? k.accent : Gfx.withAlpha(k.accent, 0.7f));
        c.drawCenteredTextWithShadow(tr, "Wróć", bx + 36, by + 4, 0xFFFFFFFF);
        super.render(c, mx, my, delta);
    }

    private boolean over(int mx, int my, int x, int y, int w) {
        return mx >= x && mx < x + w && my >= y && my < y + BTN_H && my >= gy && my < gy + gh;
    }

    private void button(DrawContext c, TextRenderer tr, int x, int y, int w, String text, boolean active, boolean hover) {
        ModConfig k = ModConfig.I;
        int col = active ? 0xFF2E9E5B : (hover ? k.accent : Gfx.withAlpha(k.accent, 0.7f));
        Gfx.rounded(c, x, y, w, BTN_H, 6, col);
        c.drawCenteredTextWithShadow(tr, text, x + w / 2, y + 4, 0xFFFFFFFF);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (super.mouseClicked(click, doubled)) return true;
        double mx = click.x(), my = click.y();
        if (click.button() != 0) return false;
        int bx = px + pw - 84, by = py + ph - 24;
        if (mx >= bx && mx < bx + 72 && my >= by && my < by + 16) {
            close();
            return true;
        }
        if (mx < gx || mx >= gx + gw || my < gy || my >= gy + gh) return false;
        for (int i = 0; i < KillEffects.ALL.size(); i++) {
            int x = cardX(i), y = cardY(i);
            int bty = y + CARD_H - BTN_H - 6, bw = (CARD_W - 18) / 2;
            KillEffects.Effect e = KillEffects.ALL.get(i);
            if (over((int) mx, (int) my, x + 6, bty, bw)) {
                if (client.world != null && client.player != null) client.setScreen(new KillPreviewScreen(this, e));
                return true;
            }
            if (over((int) mx, (int) my, x + 12 + bw, bty, bw)) {
                ModConfig.I.killFx = e.id();
                ModConfig.I.killFxEnabled = true;
                ModConfig.save();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double h, double v) {
        scroll = MathHelper.clamp(scroll - v * 24, 0, maxScroll());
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
