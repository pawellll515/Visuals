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

    public static void rounded(DrawContext c, int x, int y, int w, int h, int r, int color) {
        if (w <= 0 || h <= 0) return;
        if ((color >>> 24) == 0) return;
        if (r <= 0) {
            c.fill(x, y, x + w, y + h, color);
            return;
        }
        float s = scale(c);
        c.getMatrices().push();
        c.getMatrices().scale(1f / s, 1f / s, 1f);
        int X = Math.round(x * s), Y = Math.round(y * s), W = Math.round(w * s), H = Math.round(h * s);
        int R = Math.max(1, Math.min(Math.round(r * s), Math.min(W, H) / 2));
        replay(c, ShapeCache.rounded(W, H, R), X, Y, color);
        c.getMatrices().pop();
    }

    /** Odtwarza zapamiętaną geometrię kształtu: bez liczenia pierwiastków i bez alokacji w każdej klatce. */
    private static void replay(DrawContext c, ShapeCache.Shape sh, int X, int Y, int color) {
        for (int i = 0; i < sh.n; i++) {
            float al = sh.a[i];
            c.fill(X + sh.x0[i], Y + sh.y0[i], X + sh.x1[i], Y + sh.y1[i], al >= 1f ? color : withAlpha(color, al));
        }
    }

    /** Cienka zaokrąglona ramka. */
    public static void ring(DrawContext c, int x, int y, int w, int h, int r, int color) {
        if (w <= 0 || h <= 0) return;
        if ((color >>> 24) == 0) return;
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
        replay(c, ShapeCache.ring(W, H, R, T), X, Y, color);
        c.getMatrices().pop();
    }

    public static int withAlpha(int argb, float mul) {
        int a = (int) (((argb >>> 24) & 0xFF) * Math.max(0f, Math.min(1f, mul)));
        return (a << 24) | (argb & 0xFFFFFF);
    }
}
