package pl.pvphud.gui;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import pl.pvphud.ModConfig;
import pl.pvphud.render.CubeStyles;
import pl.pvphud.util.Gfx;

/** GUI "Style kostek": przewijana siatka kart z ikoną stylu i przyciskiem "Użyj". */
public class CubeStylesScreen extends Screen {
    private static final int CARD_W = 184, CARD_H = 156, GAP = 10, ICON_H = 118, BTN_H = 16;
    private static final int ICON_W_PX = 548, ICON_H_PX = 328;

    private final Screen parent;
    private double scroll;
    private int px, py, pw, ph, gx, gy, gw, gh, cols;

    public CubeStylesScreen(Screen parent) {
        super(Text.literal("Style kostek"));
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
        scroll = MathHelper.clamp(scroll, 0, maxScroll());
    }

    private int cardX(int i) {
        int rowW = cols * CARD_W + (cols - 1) * GAP;
        return gx + (gw - rowW) / 2 + (i % cols) * (CARD_W + GAP);
    }

    private int cardY(int i) {
        return gy + (i / cols) * (CARD_H + GAP) - (int) scroll;
    }

    private int maxScroll() {
        int rows = (CubeStyles.IDS.length + cols - 1) / cols;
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
        c.drawTextWithShadow(tr, "Style kostek", px + 14, py + 12, k.accent);

        c.enableScissor(gx, gy, gx + gw, gy + gh);
        for (int i = 0; i < CubeStyles.IDS.length; i++) {
            int x = cardX(i), y = cardY(i);
            if (y + CARD_H < gy || y > gy + gh) continue;
            boolean used = k.cubesStyle == i && k.cubesEnabled;
            Gfx.rounded(c, x, y, CARD_W, CARD_H, 8, 0x33FFFFFF);
            Gfx.rounded(c, x + 1, y + 1, CARD_W - 2, CARD_H - 2, 8, 0xFF1B1D26);
            if (used) Gfx.ring(c, x, y, CARD_W, CARD_H, 8, k.accent);
            int iw = CARD_W - 8, ih = Math.round(iw * (float) ICON_H_PX / ICON_W_PX);
            c.drawTexture(RenderPipelines.GUI_TEXTURED, Identifier.of("pvphud", "textures/gui/cube/" + CubeStyles.IDS[i] + ".png"),
                    x + 4, y + 4 + Math.max(0, (ICON_H - 8 - ih) / 2), 0f, 0f, iw, ih, ICON_W_PX, ICON_H_PX, ICON_W_PX, ICON_H_PX);
            c.drawCenteredTextWithShadow(tr, CubeStyles.NAMES[i], x + CARD_W / 2, y + ICON_H + 2, 0xFFE6E8EE);
            int by = y + CARD_H - BTN_H - 6, bw = CARD_W - 12;
            int col = used ? 0xFF2E9E5B : (over(mx, my, x + 6, by, bw) ? k.accent : Gfx.withAlpha(k.accent, 0.7f));
            Gfx.rounded(c, x + 6, by, bw, BTN_H, 6, col);
            c.drawCenteredTextWithShadow(tr, used ? "Używany" : "Użyj", x + 6 + bw / 2, by + 4, 0xFFFFFFFF);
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
        for (int i = 0; i < CubeStyles.IDS.length; i++) {
            if (over((int) mx, (int) my, cardX(i) + 6, cardY(i) + CARD_H - BTN_H - 6, CARD_W - 12)) {
                ModConfig.I.cubesStyle = i;
                ModConfig.I.cubesEnabled = true;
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
