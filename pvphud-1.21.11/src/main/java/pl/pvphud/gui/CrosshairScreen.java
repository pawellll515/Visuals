package pl.pvphud.gui;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import pl.pvphud.ModConfig;
import pl.pvphud.util.Gfx;

import java.util.ArrayList;
import java.util.List;

/** Edytor własnego celownika: siatka 15x15, lewy przycisk maluje, prawy gumkuje. */
public class CrosshairScreen extends Screen {
    private static final int CS = 14;   // rozmiar komórki edytora

    private record Btn(int x, int y, int w, int h, String label, Runnable run) {}

    private final Screen parent;
    private int px, py, pw, ph, gx, gy, bx;
    private int paintButton = -1;
    private final List<Btn> btns = new ArrayList<>();

    public CrosshairScreen(Screen parent) {
        super(Text.literal("Celownik"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int n = ModConfig.CROSS_N;
        pw = n * CS + 24 + 170 + 12;
        ph = n * CS + 24 + 26;
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        gx = px + 12;
        gy = py + 30;
        bx = gx + n * CS + 14;
    }

    @Override
    public void renderBackground(DrawContext c, int mx, int my, float d) {
        c.fill(0, 0, width, height, 0x77000000);
    }

    private void shape(int kind) {
        int n = ModConfig.CROSS_N, m = n / 2;
        int[] a = ModConfig.I.crossPixels;
        int col = ModConfig.I.crossBrush | 0xFF000000;
        java.util.Arrays.fill(a, 0);
        switch (kind) {
            case 1 -> System.arraycopy(ModConfig.defaultCross(), 0, a, 0, a.length);
            case 2 -> {
                for (int y = m - 1; y <= m + 1; y++) for (int x = m - 1; x <= m + 1; x++) a[y * n + x] = col;
            }
            case 3 -> {
                for (int y = 0; y < n; y++) {
                    for (int x = 0; x < n; x++) {
                        double d = Math.hypot(x - m, y - m);
                        if (d >= 4.5 && d <= 5.7) a[y * n + x] = col;
                    }
                }
            }
            case 4 -> {
                for (int i = m - 4; i <= m + 4; i++) {
                    a[(m - 4) * n + i] = col;
                    a[(m + 4) * n + i] = col;
                    a[i * n + m - 4] = col;
                    a[i * n + m + 4] = col;
                }
            }
            default -> {
            }
        }
    }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        ModConfig k = ModConfig.I;
        TextRenderer tr = textRenderer;
        renderBackground(c, mx, my, delta);
        Gfx.rounded(c, px, py, pw, ph, k.menuRadius, Gfx.withAlpha(k.menuColor, Math.max(0.88f, k.menuOpacity)));
        Gfx.ring(c, px, py, pw, ph, k.menuRadius, Gfx.withAlpha(k.accent, 0.8f));
        c.drawTextWithShadow(tr, "Własny celownik", px + 14, py + 10, k.accent);
        String hint = "Lewy przycisk: maluj · Prawy: gumka";
        c.drawTextWithShadow(tr, hint, px + pw - 14 - tr.getWidth(hint), py + 10, 0xFF9AA0B5);

        int n = ModConfig.CROSS_N;
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                int x0 = gx + x * CS, y0 = gy + y * CS;
                c.fill(x0, y0, x0 + CS, y0 + CS, ((x + y) & 1) == 0 ? 0xFF2A2D38 : 0xFF232631);
                int col = k.crossPixels[y * n + x];
                if ((col >>> 24) != 0) c.fill(x0, y0, x0 + CS, y0 + CS, col);
            }
        }
        int m = n / 2;
        c.fill(gx + m * CS, gy, gx + m * CS + 1, gy + n * CS, 0x30FFFFFF);
        c.fill(gx, gy + m * CS, gx + n * CS, gy + m * CS + 1, 0x30FFFFFF);

        // podgląd w skali gry
        int prevW = 150, prevH = 96;
        Gfx.rounded(c, bx, gy, prevW, prevH, 6, 0xFF3C5A3C);
        float sc = k.crossScale;
        int ox = Math.round(bx + prevW / 2f - n / 2f * sc);
        int oy = Math.round(gy + prevH / 2f - n / 2f * sc);
        c.getMatrices().pushMatrix();
        c.getMatrices().translate(ox, oy);
        c.getMatrices().scale(sc, sc);
        for (int i = 0; i < n * n; i++) {
            int col = k.crossPixels[i];
            if ((col >>> 24) == 0) continue;
            c.fill(i % n, i / n, i % n + 1, i / n + 1, Gfx.withAlpha(col, k.crossOpacity));
        }
        c.getMatrices().popMatrix();
        c.drawTextWithShadow(tr, "Podgląd", bx + 4, gy + 4, 0xFFFFFFFF);

        // przyciski
        btns.clear();
        int by = gy + prevH + 8, bw = 74, bh = 16;
        add(bx, by, bw, bh, "Kolor pędzla", () -> client.setScreen(
                new ColorPickerScreen(this, "Kolor pędzla", () -> ModConfig.I.crossBrush, v -> ModConfig.I.crossBrush = v)));
        add(bx + bw + 2, by, bw, bh, k.crossEnabled ? "Włączony: TAK" : "Włączony: NIE", () -> ModConfig.I.crossEnabled = !ModConfig.I.crossEnabled);
        by += bh + 4;
        add(bx, by, bw, bh, "Wyczyść", () -> shape(0));
        add(bx + bw + 2, by, bw, bh, "Krzyż", () -> shape(1));
        by += bh + 4;
        add(bx, by, bw, bh, "Kropka", () -> shape(2));
        add(bx + bw + 2, by, bw, bh, "Okrąg", () -> shape(3));
        by += bh + 4;
        add(bx, by, bw, bh, "Kwadrat", () -> shape(4));
        add(bx + bw + 2, by, bw, bh, "Gotowe", this::close);
        for (Btn b : btns) {
            boolean over = mx >= b.x && mx < b.x + b.w && my >= b.y && my < b.y + b.h;
            Gfx.rounded(c, b.x, b.y, b.w, b.h, 6, over ? k.accent : Gfx.withAlpha(k.accent, 0.6f));
            c.drawCenteredTextWithShadow(tr, b.label, b.x + b.w / 2, b.y + 4, 0xFFFFFFFF);
        }
        // próbka koloru pędzla
        int sy = by + bh + 8;
        Gfx.rounded(c, bx, sy, 20, 14, 4, 0xFF555555);
        Gfx.rounded(c, bx, sy, 20, 14, 4, k.crossBrush);
        c.drawTextWithShadow(tr, String.format("#%06X", k.crossBrush & 0xFFFFFF), bx + 26, sy + 3, 0xFFFFFFFF);
        super.render(c, mx, my, delta);
    }

    private void add(int x, int y, int w, int h, String label, Runnable run) {
        btns.add(new Btn(x, y, w, h, label, run));
    }

    private void paint(double mx, double my) {
        int n = ModConfig.CROSS_N;
        int x = (int) Math.floor((mx - gx) / CS), y = (int) Math.floor((my - gy) / CS);
        if (x < 0 || y < 0 || x >= n || y >= n) return;
        ModConfig.I.crossPixels[y * n + x] = paintButton == 1 ? 0 : ModConfig.I.crossBrush;
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubled) {
        double mx = click.x(), my = click.y();
        int button = click.button();
        for (Btn b : btns) {
            if (button == 0 && mx >= b.x && mx < b.x + b.w && my >= b.y && my < b.y + b.h) {
                b.run.run();
                return true;
            }
        }
        if (button <= 1) {
            paintButton = button;
            paint(mx, my);
            return true;
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseDragged(net.minecraft.client.gui.Click click, double dx, double dy) {
        double mx = click.x(), my = click.y();
        int button = click.button();
        if (paintButton >= 0) {
            paint(mx, my);
            return true;
        }
        return super.mouseDragged(click, dx, dy);
    }

    @Override
    public boolean mouseReleased(net.minecraft.client.gui.Click click) {
        double mx = click.x(), my = click.y();
        int button = click.button();
        paintButton = -1;
        return super.mouseReleased(click);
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
