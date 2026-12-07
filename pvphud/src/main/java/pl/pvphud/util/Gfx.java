package pl.pvphud.util;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/**
 * Zaokrąglone prostokąty rysowane w rozdzielczości FIZYCZNYCH pikseli (nie pikseli GUI),
 * z wygładzaniem krawędzi (antyaliasing), więc rogi nie mają widocznych "schodków".
 */
public final class Gfx {
    private Gfx() {}

    /** Ile fizycznych pikseli przypada na jednostkę GUI w bieżącej macierzy. */
    private static float scale(DrawContext c) {
        float gs = (float) MinecraftClient.getInstance().getWindow().getScaleFactor();
        float m = c.getMatrices().peek().getPositionMatrix().m00();
        return Math.max(1f, gs * m);
    }

    /** Poziomy pasek o ułamkowych końcach [x0, x1) w wierszu y, z półprzezroczystymi pikselami na brzegach. */
    private static void hspan(DrawContext c, float x0, float x1, int y, int color) {
        if (x1 <= x0) return;
        int ia = (int) Math.floor(x0);
        int ib = (int) Math.floor(x1);
        if (ia == ib) {
            c.fill(ia, y, ia + 1, y + 1, withAlpha(color, x1 - x0));
            return;
        }
        c.fill(ia, y, ia + 1, y + 1, withAlpha(color, ia + 1 - x0));
        if (ib > ia + 1) c.fill(ia + 1, y, ib, y + 1, color);
        float fb = x1 - ib;
        if (fb > 0.01f) c.fill(ib, y, ib + 1, y + 1, withAlpha(color, fb));
    }

    public static void rounded(DrawContext c, int x, int y, int w, int h, int r, int color) {
        if (w <= 0 || h <= 0) return;
        if (r <= 0) {
            c.fill(x, y, x + w, y + h, color);
            return;
        }
        float s = scale(c);
        c.getMatrices().push();
        c.getMatrices().scale(1f / s, 1f / s, 1f);
        int X = Math.round(x * s), Y = Math.round(y * s), W = Math.round(w * s), H = Math.round(h * s);
        int R = Math.max(1, Math.min(Math.round(r * s), Math.min(W, H) / 2));
        for (int j = 0; j < R; j++) {
            float dy = R - j - 0.5f;
            float xe = R - (float) Math.sqrt(Math.max(0.0, (double) R * R - (double) dy * dy));
            hspan(c, X + xe, X + W - xe, Y + j, color);
            hspan(c, X + xe, X + W - xe, Y + H - 1 - j, color);
        }
        c.fill(X, Y + R, X + W, Y + H - R, color);
        c.getMatrices().pop();
    }

    /** Cienka zaokrąglona ramka. */
    public static void ring(DrawContext c, int x, int y, int w, int h, int r, int color) {
        if (w <= 0 || h <= 0) return;
        if (r <= 0) {
            c.fill(x, y, x + w, y + 1, color);
            c.fill(x, y + h - 1, x + w, y + h, color);
            c.fill(x, y + 1, x + 1, y + h - 1, color);
            c.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
            return;
        }
        float s = scale(c);
        c.getMatrices().push();
        c.getMatrices().scale(1f / s, 1f / s, 1f);
        int X = Math.round(x * s), Y = Math.round(y * s), W = Math.round(w * s), H = Math.round(h * s);
        int R = Math.max(1, Math.min(Math.round(r * s), Math.min(W, H) / 2));
        int T = Math.max(1, Math.round(s * 0.6f));
        float Ri = Math.max(0, R - T);
        for (int j = 0; j < R; j++) {
            float dy = R - j - 0.5f;
            float xo = R - (float) Math.sqrt(Math.max(0.0, (double) R * R - (double) dy * dy));
            if (j < T) {
                hspan(c, X + xo, X + W - xo, Y + j, color);
                hspan(c, X + xo, X + W - xo, Y + H - 1 - j, color);
                continue;
            }
            float xi = dy < Ri ? R - (float) Math.sqrt(Math.max(0.0, (double) Ri * Ri - (double) dy * dy)) : R;
            if (xi < xo) xi = xo;
            hspan(c, X + xo, X + xi, Y + j, color);
            hspan(c, X + W - xi, X + W - xo, Y + j, color);
            hspan(c, X + xo, X + xi, Y + H - 1 - j, color);
            hspan(c, X + W - xi, X + W - xo, Y + H - 1 - j, color);
        }
        c.fill(X, Y + R, X + T, Y + H - R, color);
        c.fill(X + W - T, Y + R, X + W, Y + H - R, color);
        c.getMatrices().pop();
    }

    public static int withAlpha(int argb, float mul) {
        int a = (int) (((argb >>> 24) & 0xFF) * Math.max(0f, Math.min(1f, mul)));
        return (a << 24) | (argb & 0xFFFFFF);
    }
}
