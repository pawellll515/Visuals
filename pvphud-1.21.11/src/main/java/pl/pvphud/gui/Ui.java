package pl.pvphud.gui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Style;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import pl.pvphud.ModConfig;
import pl.pvphud.util.Gfx;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Rysowanie nowego menu: czcionka, ikony, przełączniki, przezroczystość całej warstwy i płynne wartości. */
final class Ui {
    static final int TEXT = 0xFFEEF0F7;
    static final int MUTED = 0xFF8B91A7;
    static final int FIELD = 0xFF1B1E2B;
    static final int TRACK = 0xFF2A2E40;

    /** Krój i rozmiar czcionki (assets/pvphud/font/*.json). size potrzebny do pionowego centrowania. */
    enum Font {
        SMALL("small", 6.5f), UI("ui", 7.5f), BOLD("bold", 7.5f), NAME("name", 9f), HEAD("head", 13f), TITLE("title", 27f);

        final Style style;
        final float size;
        final Map<String, Text> cache = new HashMap<>();

        Font(String id, float size) {
            this.style = Style.EMPTY.withFont(new StyleSpriteSource.Font(Identifier.of("pvphud", id)));
            this.size = size;
        }

        Text of(String s) {
            Text t = cache.get(s);
            if (t == null) {
                if (cache.size() > 512) cache.clear();
                t = Text.literal(s).setStyle(style);
                cache.put(s, t);
            }
            return t;
        }
    }

    DrawContext c;
    /** Mnożnik przezroczystości wszystkiego, co jest teraz rysowane (animacje pojawiania). */
    float alpha = 1f;

    private final Map<String, Float> values = new HashMap<>();
    private long last = Util.getMeasuringTimeMs();
    private float dt;

    void frame(DrawContext context) {
        c = context;
        long now = Util.getMeasuringTimeMs();
        dt = Math.min(0.1f, (now - last) / 1000f);
        last = now;
        alpha = 1f;
    }

    static boolean animations() {
        return ModConfig.I.animEnabled;
    }

    /** Wartość, która płynnie dąży do celu. Pierwsze użycie klucza zaczyna od razu od celu. */
    float anim(String key, float target) {
        Float v = values.get(key);
        if (v == null || !animations()) v = target;
        else {
            float speed = 3600f / Math.max(100, ModConfig.I.animMs);    // 250 ms -> ~14
            v += (target - v) * (1f - (float) Math.exp(-dt * speed));
            if (Math.abs(target - v) < 0.002f) v = target;
        }
        values.put(key, v);
        return v;
    }

    /** Ustawia wartość startową, żeby następne anim() ruszyło od niej. */
    void reset(String key, float value) {
        values.put(key, value);
    }

    static float easeOut(float t) {
        float u = 1f - Math.max(0f, Math.min(1f, t));
        return 1f - u * u * u;
    }

    int a(int color) {
        return alpha >= 1f ? color : Gfx.withAlpha(color, alpha);
    }

    static int accent() {
        return ModConfig.I.accent | 0xFF000000;
    }

    void rect(int x, int y, int w, int h, int r, int color) {
        Gfx.rounded(c, x, y, w, h, r, a(color));
    }

    void ring(int x, int y, int w, int h, int r, int color) {
        Gfx.ring(c, x, y, w, h, r, a(color));
    }

    void fill(int x0, int y0, int x1, int y1, int color) {
        int col = a(color);
        if ((col >>> 24) != 0) c.fill(x0, y0, x1, y1, col);
    }

    void gradient(int x, int y, int w, int h, int r) {
        int acc = accent();
        Gfx.gradient(c, x, y, w, h, r, a(Gfx.mix(acc, 0xFF4620E0, 0.35f)), a(Gfx.mix(acc, 0xFFFFFFFF, 0.14f)));
    }

    /** Ciemna "szklana" płyta. */
    void glass(int x, int y, int w, int h, int r) {
        ModConfig k = ModConfig.I;
        float op = Math.max(0.55f, Math.min(1f, k.menuOpacity));
        rect(x, y, w, h, r, Gfx.withAlpha(k.menuColor | 0xFF000000, op));
        ring(x, y, w, h, r, 0x18FFFFFF);
    }

    int width(Font f, String s) {
        return MinecraftClient.getInstance().textRenderer.getWidth(f.of(s));
    }

    String trim(Font f, String s, int max) {
        if (width(f, s) <= max) return s;
        while (!s.isEmpty() && width(f, s + "…") > max) s = s.substring(0, s.length() - 1);
        return s + "…";
    }

    /** Tekst wyśrodkowany w pionie na linii cy. */
    void text(Font f, String s, int x, float cy, int color) {
        int col = a(color);
        if ((col >>> 24) < 8 || s.isEmpty()) return;
        TextRenderer tr = MinecraftClient.getInstance().textRenderer;
        c.getMatrices().pushMatrix();
        // linia bazowa leży 7 jednostek pod y, wysokość wielkich liter to ok. 0,7 rozmiaru
        c.getMatrices().translate(x, cy + f.size * 0.35f - 7f);
        c.drawText(tr, f.of(s), 0, 0, col, false);
        c.getMatrices().popMatrix();
    }

    void textCentered(Font f, String s, int cx, float cy, int color) {
        text(f, s, cx - width(f, s) / 2, cy, color);
    }

    void textRight(Font f, String s, int right, float cy, int color) {
        text(f, s, right - width(f, s), cy, color);
    }

    List<String> wrap(Font f, String s, int max) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : s.split(" ")) {
            String next = line.length() == 0 ? word : line + " " + word;
            if (line.length() > 0 && width(f, next) > max) {
                out.add(line.toString());
                line = new StringBuilder(word);
            } else {
                line = new StringBuilder(next);
            }
        }
        if (line.length() > 0) out.add(line.toString());
        return out;
    }

    void icon(String name, int x, int y, int size, int color) {
        int col = a(color);
        if ((col >>> 24) < 8) return;
        c.drawTexture(RenderPipelines.GUI_TEXTURED, Identifier.of("pvphud", "textures/gui/icon/" + name + ".png"),
                x, y, 0f, 0f, size, size, 48, 48, 48, 48, col);
    }

    void image(Identifier id, int x, int y, int w, int h, int texW, int texH) {
        int col = a(0xFFFFFFFF);
        if ((col >>> 24) < 8) return;
        c.drawTexture(RenderPipelines.GUI_TEXTURED, id, x, y, 0f, 0f, w, h, texW, texH, texW, texH, col);
    }

    /** Przełącznik 23x13 z przesuwającą się gałką. */
    void toggle(String key, int x, int y, boolean on) {
        float t = anim("tg:" + key, on ? 1f : 0f);
        rect(x, y, 23, 13, 7, Gfx.mix(0xFF353A4A, accent(), t));
        c.getMatrices().pushMatrix();
        c.getMatrices().translate(t * 10f, 0f);
        rect(x + 2, y + 2, 9, 9, 5, Gfx.mix(0xFF9AA1B5, 0xFFFFFFFF, t));
        c.getMatrices().popMatrix();
    }

    void button(String key, int x, int y, int w, int h, String label, boolean over, boolean primary) {
        float hv = anim("bt:" + key, over ? 1f : 0f);
        if (primary) {
            gradient(x, y, w, h, h / 2);
            if (hv > 0) rect(x, y, w, h, h / 2, Gfx.withAlpha(0x30FFFFFF, hv));
        } else {
            rect(x, y, w, h, h / 2, Gfx.mix(0xFF1D202E, 0xFF2E3247, hv));
        }
        textCentered(Font.BOLD, label, x + w / 2, y + h / 2f, TEXT);
    }

    static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
}
