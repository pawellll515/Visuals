package pl.pvphud.render;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.util.math.Vec3d;
import pl.pvphud.ModConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Rejestr kill efektów. Żeby dodać nowy efekt, dopisz wpis w ALL: id, nazwa, funkcja startująca efekt w świecie
 * (pozycja stóp zabitego) oraz funkcja rysująca dekorację ikony w GUI (gracz jest rysowany przez GUI).
 */
public final class KillEffects {
    private KillEffects() {}

    public interface IconPainter {
        /** Rysuje dekorację efektu wokół modelu gracza w polu (x, y, w, h); time = sekundy do animacji. */
        void paint(DrawContext c, int x, int y, int w, int h, float time);
    }

    public record Effect(String id, String name, Consumer<Vec3d> start, IconPainter icon) {}

    public static final List<Effect> ALL = new ArrayList<>();

    static {
        ALL.add(new Effect("crystals", "Kryształy 3D", KillCrystals::start, KillEffects::paintCrystals));
    }

    public static Effect current() {
        String id = ModConfig.I.killFx;
        for (Effect e : ALL) if (e.id().equals(id)) return e;
        return ALL.get(0);
    }

    public static Effect byId(String id) {
        for (Effect e : ALL) if (e.id().equals(id)) return e;
        return null;
    }

    /** Odtwarza aktualnie wybrany efekt na pozycji stóp zabitego gracza. */
    public static void play(Vec3d feet) {
        current().start().accept(feet);
    }

    /** Ikona karty: model gracza (gra) + dekoracja efektu. */
    public static void drawIcon(DrawContext c, Effect e, int x, int y, int w, int h, int mx, int my, float time) {
        MinecraftClient mc = MinecraftClient.getInstance();
        e.icon().paint(c, x, y, w, h, time);
        if (mc.player != null) {
            InventoryScreen.drawEntity(c, x, y + h / 4, x + w, y + h, Math.max(10, h / 3), 0.0625f,
                    mx, my, mc.player);
        }
    }

    // ---------------- ikona: kryształy ----------------

    private static final int[] CRYSTAL_COLORS = {0xFF3D8BFF, 0xFF3DDC6B, 0xFFFFE23D, 0xFFFF9A2E, 0xFFFF3D3D, 0xFFA855FF};

    private static void paintCrystals(DrawContext c, int x, int y, int w, int h, float time) {
        int cx = x + w / 2;
        int baseY = y + h * 2 / 3;
        float rx = w * 0.40f, ry = h * 0.50f;
        int n = CRYSTAL_COLORS.length;
        for (int i = 0; i < n; i++) {
            double th = Math.toRadians(25 + 130.0 * i / (n - 1));
            int px = cx + (int) (Math.cos(th) * rx);
            int py = baseY - (int) (Math.sin(th) * ry) + (int) (Math.sin(time * 1.6f + i) * 1.5f);
            int col = CRYSTAL_COLORS[i];
            beam(c, px, py + 3, cx, y + h * 0.62f, (col & 0x00FFFFFF) | 0x66000000);
            diamond(c, px, py, 4, col);
        }
    }

    private static void beam(DrawContext c, int x0, int y0, float x1f, float y1f, int color) {
        int x1 = (int) x1f, y1 = (int) y1f;
        int steps = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
        for (int s = 0; s <= steps; s++) {
            float u = steps == 0 ? 0 : s / (float) steps;
            int px = x0 + (int) ((x1 - x0) * u), py = y0 + (int) ((y1 - y0) * u);
            c.fill(px, py, px + 1, py + 1, color);
        }
    }

    private static void diamond(DrawContext c, int cx, int cy, int r, int color) {
        int light = lighten(color);
        for (int dy = -r; dy <= r; dy++) {
            int half = r - Math.abs(dy);
            c.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, dy < 0 ? light : color);
        }
    }

    private static int lighten(int argb) {
        int a = argb & 0xFF000000;
        int r = Math.min(255, ((argb >> 16) & 0xFF) + 70);
        int g = Math.min(255, ((argb >> 8) & 0xFF) + 70);
        int b = Math.min(255, (argb & 0xFF) + 70);
        return a | (r << 16) | (g << 8) | b;
    }
}
