package pl.pvphud.gui;

import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import pl.pvphud.ModConfig;
import pl.pvphud.hud.Hud;
import pl.pvphud.render.CubeStyles;
import pl.pvphud.util.Gfx;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/** Elementy panelu ustawień po prawej stronie menu. */
final class Rows {
    private Rows() {}

    interface Row {
        int h(Ui u, int w);

        void draw(Ui u, int x, int y, int w, int mx, int my);

        /** @return true, gdy kliknięcie trafiło w kontrolkę (wtedy dostaje też przeciąganie). */
        default boolean click(ConfigScreen s, int x, int y, int w, double mx, double my, int button) {
            return false;
        }

        default void drag(int x, int y, int w, double mx, double my) {
        }

        default String label() {
            return "";
        }
    }

    record Header(String text) implements Row {
        public int h(Ui u, int w) {
            return 20;
        }

        public void draw(Ui u, int x, int y, int w, int mx, int my) {
            u.text(Ui.Font.BOLD, text, x, y + 12, Ui.accent());
            u.fill(x + u.width(Ui.Font.BOLD, text) + 6, y + 12, x + w, y + 13, 0x1EFFFFFF);
        }
    }

    record Info(String text) implements Row {
        public int h(Ui u, int w) {
            return u.wrap(Ui.Font.SMALL, text, w).size() * 9 + 5;
        }

        public void draw(Ui u, int x, int y, int w, int mx, int my) {
            List<String> lines = u.wrap(Ui.Font.SMALL, text, w);
            for (int i = 0; i < lines.size(); i++) u.text(Ui.Font.SMALL, lines.get(i), x, y + 7 + i * 9, Ui.MUTED);
        }
    }

    record Toggle(String name, BooleanSupplier get, Consumer<Boolean> set) implements Row {
        public String label() {
            return name;
        }

        public int h(Ui u, int w) {
            return 20;
        }

        public void draw(Ui u, int x, int y, int w, int mx, int my) {
            u.text(Ui.Font.UI, u.trim(Ui.Font.UI, name, w - 30), x, y + 10, Ui.TEXT);
            u.toggle(name, x + w - 23, y + 4, get.getAsBoolean());
        }

        public boolean click(ConfigScreen s, int x, int y, int w, double mx, double my, int b) {
            set.accept(!get.getAsBoolean());
            return true;
        }
    }

    record Slider(String name, double min, double max, double step, String fmt, DoubleSupplier get,
                  DoubleConsumer set) implements Row {
        public String label() {
            return name;
        }

        public int h(Ui u, int w) {
            return 28;
        }

        public void draw(Ui u, int x, int y, int w, int mx, int my) {
            u.text(Ui.Font.UI, name, x, y + 8, Ui.TEXT);
            u.textRight(Ui.Font.BOLD, String.format(fmt, get.getAsDouble()), x + w, y + 8, Ui.TEXT);
            float t = u.anim("sl:" + name, (float) MathHelper.clamp((get.getAsDouble() - min) / (max - min), 0, 1));
            u.rect(x, y + 18, w, 3, 2, Ui.TRACK);
            int fw = Math.round(w * t);
            if (fw > 2) u.gradient(x, y + 18, fw, 3, 2);
            u.rect(x + Math.round((w - 8) * t), y + 15, 8, 8, 4, 0xFFFFFFFF);
        }

        public boolean click(ConfigScreen s, int x, int y, int w, double mx, double my, int b) {
            if (my < y + 11) return false;
            drag(x, y, w, mx, my);
            return true;
        }

        public void drag(int x, int y, int w, double mx, double my) {
            double t = MathHelper.clamp((mx - x - 4) / (w - 8), 0, 1);
            double v = min + Math.round(t * (max - min) / step) * step;
            set.accept(MathHelper.clamp(v, min, max));
        }
    }

    /** Kilka krótkich opcji obok siebie z przesuwającym się zaznaczeniem. */
    record Segmented(String name, String[] options, IntSupplier get, IntConsumer set) implements Row {
        public String label() {
            return name;
        }

        public int h(Ui u, int w) {
            return 37;
        }

        public void draw(Ui u, int x, int y, int w, int mx, int my) {
            u.text(Ui.Font.UI, name, x, y + 8, Ui.TEXT);
            u.rect(x, y + 15, w, 19, 7, Ui.FIELD);
            int cell = (w - 4) / options.length;
            int sel = Math.floorMod(get.getAsInt(), options.length);
            float pos = u.anim("sg:" + name, sel);
            u.c.getMatrices().pushMatrix();
            u.c.getMatrices().translate(pos * cell, 0f);
            u.gradient(x + 2, y + 17, cell, 15, 5);
            u.c.getMatrices().popMatrix();
            for (int i = 0; i < options.length; i++) {
                u.textCentered(Ui.Font.SMALL, options[i], x + 2 + i * cell + cell / 2, y + 24.5f,
                        i == sel ? 0xFFFFFFFF : Ui.MUTED);
            }
        }

        public boolean click(ConfigScreen s, int x, int y, int w, double mx, double my, int b) {
            if (my < y + 15) return false;
            int cell = (w - 4) / options.length;
            set.accept(MathHelper.clamp((int) ((mx - x - 2) / cell), 0, options.length - 1));
            return true;
        }
    }

    /** Wybór z dłuższej listy: strzałki w lewo / w prawo. */
    record Select(String name, String[] options, IntSupplier get, IntConsumer set) implements Row {
        public String label() {
            return name;
        }

        public int h(Ui u, int w) {
            return 37;
        }

        public void draw(Ui u, int x, int y, int w, int mx, int my) {
            u.text(Ui.Font.UI, name, x, y + 8, Ui.TEXT);
            u.rect(x, y + 15, w, 19, 7, Ui.FIELD);
            u.icon("left", x + 5, y + 19, 11, Ui.MUTED);
            u.icon("right", x + w - 16, y + 19, 11, Ui.MUTED);
            u.textCentered(Ui.Font.BOLD, options[Math.floorMod(get.getAsInt(), options.length)], x + w / 2, y + 24.5f, Ui.TEXT);
        }

        public boolean click(ConfigScreen s, int x, int y, int w, double mx, double my, int b) {
            if (my < y + 15) return false;
            int d = mx < x + w / 3.0 || b == 1 ? options.length - 1 : 1;
            set.accept(Math.floorMod(get.getAsInt() + d, options.length));
            return true;
        }
    }

    private static final int[] PRESETS = {0xFF3DA5FF, 0xFF9B7BFF, 0xFFFF5FA8, 0xFFFF5A4D, 0xFFFFB13D, 0xFF4BE08A, 0xFFFFFFFF};

    /** Gotowe kolory jako kółka + ostatnie kółko otwiera pełny wybór koloru. */
    record Swatches(String name, IntSupplier get, IntConsumer set) implements Row {
        public String label() {
            return name;
        }

        public int h(Ui u, int w) {
            return 37;
        }

        public void draw(Ui u, int x, int y, int w, int mx, int my) {
            u.text(Ui.Font.UI, name, x, y + 8, Ui.TEXT);
            int cur = get.getAsInt() & 0xFFFFFF;
            boolean preset = false;
            for (int i = 0; i <= PRESETS.length; i++) {
                int cx = x + i * 27 + 1, cy = y + 17;
                boolean custom = i == PRESETS.length;
                int col = custom ? 0xFF000000 | cur : PRESETS[i];
                boolean sel = custom ? !preset : (PRESETS[i] & 0xFFFFFF) == cur;
                preset |= sel && !custom;
                float t = u.anim("sw:" + name + i, sel ? 1f : 0f);
                if (t > 0.01f) u.ring(cx - 2, cy - 2, 19, 19, 10, Gfx.withAlpha(0xFFFFFFFF, t));
                u.rect(cx, cy, 15, 15, 8, col);
                if (custom) u.icon("palette", cx + 3, cy + 3, 9, luminance(col) > 150 ? 0xFF101218 : 0xFFFFFFFF);
            }
        }

        private static int luminance(int c) {
            return (((c >> 16) & 255) * 3 + ((c >> 8) & 255) * 6 + (c & 255)) / 10;
        }

        public boolean click(ConfigScreen s, int x, int y, int w, double mx, double my, int b) {
            if (my < y + 14) return false;
            int i = (int) ((mx - x) / 27);
            if (i >= 0 && i < PRESETS.length) set.accept(PRESETS[i]);
            else if (i == PRESETS.length) s.openChild(new ColorPickerScreen(s, name, get, set));
            else return false;
            return true;
        }
    }

    /** Kolor z przezroczystością: próbka otwierająca pełny wybór. */
    record ColorField(String name, IntSupplier get, IntConsumer set) implements Row {
        public String label() {
            return name;
        }

        public int h(Ui u, int w) {
            return 22;
        }

        public void draw(Ui u, int x, int y, int w, int mx, int my) {
            u.text(Ui.Font.UI, name, x, y + 11, Ui.TEXT);
            u.rect(x + w - 72, y + 3, 72, 16, 8, Ui.FIELD);
            u.rect(x + w - 68, y + 6, 10, 10, 5, 0xFF808080);
            u.rect(x + w - 68, y + 6, 10, 10, 5, get.getAsInt());
            u.text(Ui.Font.SMALL, String.format("#%06X", get.getAsInt() & 0xFFFFFF), x + w - 52, y + 11, Ui.TEXT);
        }

        public boolean click(ConfigScreen s, int x, int y, int w, double mx, double my, int b) {
            if (mx < x + w - 72) return false;
            s.openChild(new ColorPickerScreen(s, name, get, set));
            return true;
        }
    }

    record Button(String name, Runnable run) implements Row {
        public String label() {
            return name;
        }

        public int h(Ui u, int w) {
            return 26;
        }

        public void draw(Ui u, int x, int y, int w, int mx, int my) {
            u.button(name, x, y + 3, w, 20, name, Ui.in(mx, my, x, y + 3, w, 20), false);
        }

        public boolean click(ConfigScreen s, int x, int y, int w, double mx, double my, int b) {
            run.run();
            return true;
        }
    }

    /** Miniatury stylów aury (4 w rzędzie). */
    record AuraStyles() implements Row {
        public String label() {
            return "Styl";
        }

        public int h(Ui u, int w) {
            return 12 + ((CubeStyles.IDS.length + 3) / 4) * 43;
        }

        public void draw(Ui u, int x, int y, int w, int mx, int my) {
            u.text(Ui.Font.UI, "Styl — " + CubeStyles.NAMES[Math.floorMod(ModConfig.I.cubesStyle, CubeStyles.NAMES.length)],
                    x, y + 7, Ui.TEXT);
            int cell = (w - 12) / 4;
            for (int i = 0; i < CubeStyles.IDS.length; i++) {
                int cx = x + (i % 4) * (cell + 4), cy = y + 14 + (i / 4) * 43;
                float hv = u.anim("au:" + i, Ui.in(mx, my, cx, cy, cell, 39) ? 1f : 0f);
                float sel = u.anim("aus:" + i, ModConfig.I.cubesStyle == i ? 1f : 0f);
                u.rect(cx, cy, cell, 39, 6, Gfx.mix(Ui.FIELD, 0xFF2A2F44, hv));
                if (sel > 0.01f) u.ring(cx, cy, cell, 39, 6, Gfx.withAlpha(Ui.accent(), sel));
                u.image(Identifier.of("pvphud", "textures/gui/aura/" + CubeStyles.IDS[i] + ".png"),
                        cx + cell / 2 - 24, cy + 2, 48, 34, 96, 68);
            }
        }

        public boolean click(ConfigScreen s, int x, int y, int w, double mx, double my, int b) {
            int cell = (w - 12) / 4;
            for (int i = 0; i < CubeStyles.IDS.length; i++) {
                if (Ui.in(mx, my, x + (i % 4) * (cell + 4), y + 14 + (i / 4) * 43, cell, 39)) {
                    ModConfig.I.cubesStyle = i;
                    ModConfig.I.cubesEnabled = true;
                    return true;
                }
            }
            return false;
        }
    }

    /** Podgląd panelu przeciwnika na żywo (rysuje go ten sam kod co w grze). */
    record TargetPreview() implements Row {
        public int h(Ui u, int w) {
            return 78;
        }

        public void draw(Ui u, int x, int y, int w, int mx, int my) {
            u.rect(x, y, w, 72, 8, 0xFF090B12);
            if (u.alpha > 0.7f) Hud.drawTargetPreview(u.c, x + 4, y + 4, w - 8, 64);
        }
    }

    /** Siatka 15x15 własnego celownika: lewy przycisk maluje, prawy gumkuje. */
    static final class CrossGrid implements Row {
        private static final int CS = 9;
        private int button;

        public int h(Ui u, int w) {
            return ModConfig.CROSS_N * CS + 8;
        }

        public void draw(Ui u, int x, int y, int w, int mx, int my) {
            int n = ModConfig.CROSS_N, gx = x + (w - n * CS) / 2;
            int[] px = ModConfig.I.crossPixels;
            for (int j = 0; j < n; j++) {
                for (int i = 0; i < n; i++) {
                    int col = px[j * n + i];
                    u.fill(gx + i * CS, y + j * CS, gx + i * CS + CS - 1, y + j * CS + CS - 1,
                            (col >>> 24) != 0 ? col : (i == n / 2 || j == n / 2 ? 0xFF272B3C : Ui.FIELD));
                }
            }
        }

        private int gridX(int x, int w) {
            return x + (w - ModConfig.CROSS_N * CS) / 2;
        }

        public boolean click(ConfigScreen s, int x, int y, int w, double mx, double my, int b) {
            if (b > 1 || mx < gridX(x, w) || mx >= gridX(x, w) + ModConfig.CROSS_N * CS) return false;
            button = b;
            drag(x, y, w, mx, my);
            return true;
        }

        public void drag(int x, int y, int w, double mx, double my) {
            int n = ModConfig.CROSS_N;
            int i = (int) Math.floor((mx - gridX(x, w)) / CS), j = (int) Math.floor((my - y) / CS);
            if (i < 0 || j < 0 || i >= n || j >= n) return;
            ModConfig.I.crossPixels[j * n + i] = button == 1 ? 0 : ModConfig.I.crossBrush;
        }
    }
}
