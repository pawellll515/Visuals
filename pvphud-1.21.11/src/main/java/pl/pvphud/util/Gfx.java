package pl.pvphud.util;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.util.HashMap;

/**
 * Zaokrąglone prostokąty rysowane w rozdzielczości FIZYCZNYCH pikseli (nie pikseli GUI),
 * z wygładzaniem krawędzi (antyaliasing), więc rogi nie mają widocznych "schodków".
 */
public final class Gfx {
    private Gfx() {}

    /** Ile fizycznych pikseli przypada na jednostkę GUI w bieżącej macierzy. */
    private static float scale(DrawContext c) {
        float gs = (float) MinecraftClient.getInstance().getWindow().getScaleFactor();
        float m = c.getMatrices().m00;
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
        c.getMatrices().pushMatrix();
        c.getMatrices().scale(1f / s, 1f / s);
        int X = Math.round(x * s), Y = Math.round(y * s), W = Math.round(w * s), H = Math.round(h * s);
        int R = Math.max(1, Math.min(Math.round(r * s), Math.min(W, H) / 2));
        corners(c, X, Y, W, H, R, 0, color, color);
        fill(c, X + R, Y, X + W - R, Y + R, color);
        fill(c, X, Y + R, X + W, Y + H - R, color);
        fill(c, X + R, Y + H - R, X + W - R, Y + H, color);
        c.getMatrices().popMatrix();
    }

    /**
     * Cztery rogi to wycinki jednej małej tekstury (białe koło albo pierścień o promieniu R), barwionej kolorem.
     * Dzięki temu cały kształt to kilka elementów do narysowania, a nie setki jednopikselowych prostokątów
     * (przy otwartym menu były ich tysiące na klatkę i FPS spadał do kilku).
     */
    private static void corners(DrawContext c, int X, int Y, int W, int H, int R, int T, int left, int right) {
        Identifier id = corner(R, T);
        int d = 2 * R;
        c.drawTexture(RenderPipelines.GUI_TEXTURED, id, X, Y, 0f, 0f, R, R, R, R, d, d, left);
        c.drawTexture(RenderPipelines.GUI_TEXTURED, id, X + W - R, Y, R, 0f, R, R, R, R, d, d, right);
        c.drawTexture(RenderPipelines.GUI_TEXTURED, id, X, Y + H - R, 0f, R, R, R, R, R, d, d, left);
        c.drawTexture(RenderPipelines.GUI_TEXTURED, id, X + W - R, Y + H - R, R, R, R, R, R, R, d, d, right);
    }

    private static final HashMap<Long, Identifier> CORNERS = new HashMap<>();

    /** Tekstura koła (T = 0) albo pierścienia o grubości T, tworzona raz dla danego rozmiaru. */
    private static Identifier corner(int R, int T) {
        long key = ((long) R << 16) | T;
        Identifier id = CORNERS.get(key);
        if (id != null) return id;
        ShapeCache.Shape sh = T == 0 ? ShapeCache.rounded(2 * R, 2 * R, R) : ShapeCache.ring(2 * R, 2 * R, R, T);
        NativeImage img = new NativeImage(2 * R, 2 * R, true);
        for (int i = 0; i < sh.n; i++) {
            int argb = (Math.round(sh.a[i] * 255f) << 24) | 0xFFFFFF;
            for (int y = sh.y0[i]; y < sh.y1[i]; y++) {
                for (int x = sh.x0[i]; x < sh.x1[i]; x++) img.setColorArgb(x, y, argb);
            }
        }
        String name = "corner_" + R + "_" + T;
        id = Identifier.of("pvphud", "shape/" + name);
        MinecraftClient.getInstance().getTextureManager().registerTexture(id, new NativeImageBackedTexture(() -> name, img));
        CORNERS.put(key, id);
        return id;
    }

    private static void fill(DrawContext c, int x0, int y0, int x1, int y1, int color) {
        if (x1 > x0 && y1 > y0) c.fill(x0, y0, x1, y1, color);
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
        c.getMatrices().pushMatrix();
        c.getMatrices().scale(1f / s, 1f / s);
        int X = Math.round(x * s), Y = Math.round(y * s), W = Math.round(w * s), H = Math.round(h * s);
        int R = Math.max(1, Math.min(Math.round(r * s), Math.min(W, H) / 2));
        int T = Math.max(1, Math.round(s * 0.6f));
        T = Math.min(T, R);
        corners(c, X, Y, W, H, R, T, color, color);
        fill(c, X + R, Y, X + W - R, Y + T, color);
        fill(c, X + R, Y + H - T, X + W - R, Y + H, color);
        fill(c, X, Y + R, X + T, Y + H - R, color);
        fill(c, X + W - T, Y + R, X + W, Y + H - R, color);
        c.getMatrices().popMatrix();
    }

    /** Zaokrąglony prostokąt z poziomym przejściem kolorów (od lewej do prawej). */
    public static void gradient(DrawContext c, int x, int y, int w, int h, int r, int left, int right) {
        if (w <= 0 || h <= 0) return;
        float s = scale(c);
        c.getMatrices().pushMatrix();
        c.getMatrices().scale(1f / s, 1f / s);
        int X = Math.round(x * s), Y = Math.round(y * s), W = Math.round(w * s), H = Math.round(h * s);
        int R = Math.max(1, Math.min(Math.round(r * s), Math.min(W, H) / 2));
        float edge = R / 2f / W;
        corners(c, X, Y, W, H, R, 0, mix(left, right, edge), mix(left, right, 1f - edge));
        fill(c, X, Y + R, X + R, Y + H - R, mix(left, right, edge));
        fill(c, X + W - R, Y + R, X + W, Y + H - R, mix(left, right, 1f - edge));
        int inner = W - 2 * R;
        int parts = Math.min(12, Math.max(1, inner / 4));
        for (int i = 0; i < parts; i++) {
            int a = R + inner * i / parts, b = R + inner * (i + 1) / parts;
            fill(c, X + a, Y, X + b, Y + H, mix(left, right, (a + b) / 2f / W));
        }
        c.getMatrices().popMatrix();
    }

    public static int mix(int a, int b, float t) {
        int out = 0;
        for (int sh = 0; sh < 32; sh += 8) {
            int va = (a >>> sh) & 0xFF, vb = (b >>> sh) & 0xFF;
            out |= (Math.round(va + (vb - va) * t) & 0xFF) << sh;
        }
        return out;
    }

    public static int withAlpha(int argb, float mul) {
        int a = (int) (((argb >>> 24) & 0xFF) * Math.max(0f, Math.min(1f, mul)));
        return (a << 24) | (argb & 0xFFFFFF);
    }
}
