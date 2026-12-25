package pl.pvphud.gui;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;
import pl.pvphud.ModConfig;
import pl.pvphud.hud.Fx;
import pl.pvphud.hud.SoundFx;
import pl.pvphud.hud.Themes;
import pl.pvphud.hud.Warnings;
import pl.pvphud.util.Gfx;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/**
 * Menu "VISUALS": niebieski tytuł, wyszukiwarka, przewijana lista kategorii, a po kliknięciu opcje kategorii.
 * Otwiera się animacją (wjazd z dołu + powiększanie), zamyka odwrotną. Otwiera się prawym Shiftem.
 */
public class ConfigScreen extends Screen {

    private static final int ROW_H = 22;
    private static final int CTRL_W = 132;
    private static final int CARD_H = 34;
    private static final int CARD_GAP = 5;

    private final Screen parent;
    private final List<Cat> cats = new ArrayList<>();
    private final List<Group> groups = new ArrayList<>();
    private int group = -1;                // -1 = ekran główny (Wygląd / Walka / Ekran), >=0 = lista kategorii grupy
    private int open = -1;                 // -1 = lista, >=0 = wnętrze kategorii (indeks w cats)
    private double scroll;
    private Row active;
    private TextFieldWidget search;
    private String query = "";
    private int px, py, pw, ph, cx, cy, cw, ch;

    private final long openStart = Util.getMeasuringTimeMs();
    private boolean closing, finished;
    private long closeStart;

    record Cat(String name, String desc, List<Row> rows, Runnable action) {}

    record Group(String name, String desc, List<Cat> cats) {}

    public ConfigScreen(Screen parent) {
        super(Text.literal("Visuals"));
        this.parent = parent;
        buildCats();
        buildGroups();
    }

    private void buildGroups() {
        group("Wygląd", "Profile, motywy, menu, celownik, itemy w rękach",
                "Profile", "Motywy", "Wygląd i animacje", "Celownik", "Itemy w rękach");
        group("Walka", "Trafienia, zabójstwa, kostki, hitboxy, ostrzeżenia",
                "HitColor", "Efekt panelu", "Efekt zabójstwa", "Kostki", "Hitboxy i marker", "Ostrzeżenia",
                "Combo i dystans", "Cooldowny");
        group("Ekran", "HUD, panel przeciwnika, koordynaty, keystrokes",
                "Edytor HUD", "Status HUD", "Panel przeciwnika", "Koordynaty", "Ping i CPS", "Keystrokes",
                "Licznik itemów");
    }

    private void group(String name, String desc, String... names) {
        List<Cat> list = new ArrayList<>();
        for (String n : names) {
            for (Cat cat : cats) if (cat.name().equals(n)) list.add(cat);
        }
        groups.add(new Group(name, desc, list));
    }

    /** Karty na aktualnej liście: 3 grupy na ekranie głównym albo kategorie wybranej grupy. */
    private List<Cat> cards() {
        if (group >= 0) return groups.get(group).cats();
        List<Cat> out = new ArrayList<>();
        for (Group g : groups) out.add(new Cat(g.name(), g.desc(), List.of(), null));
        return out;
    }

    private void back() {
        if (open >= 0) open = -1;
        else group = -1;
        scroll = 0;
        active = null;
    }

    @Override
    protected void init() {
        pw = Math.min(width - 16, 470);
        ph = Math.min(height - 16, 340);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        cx = px + 16;
        cy = py + 80;
        cw = pw - 32;
        ch = ph - 80 - 24;

        search = new TextFieldWidget(textRenderer, px + 30, py + 55, pw - 60, 12, Text.literal("Szukaj"));
        search.setDrawsBackground(false);
        search.setPlaceholder(Text.literal("Szukaj opcji…").formatted(Formatting.GRAY));
        search.setText(query);
        search.setChangedListener(s -> {
            query = s;
            scroll = 0;
        });
        addDrawableChild(search);
    }

    @Override
    public void renderBackground(DrawContext c, int mx, int my, float d) {
        // przezroczyste: widać grę pod spodem
    }

    // ------------------------------------------------------------ animacja

    private long animMs() {
        return ModConfig.I.animEnabled ? Math.max(1, ModConfig.I.animMs) : 1;
    }

    private boolean animating() {
        return closing || Util.getMeasuringTimeMs() - openStart < animMs();
    }

    /** 0 = schowane, 1 = pokazane. Po zakończeniu zamykania przełącza ekran. */
    private float progress() {
        long now = Util.getMeasuringTimeMs();
        if (closing) {
            float p = 1f - (now - closeStart) / (float) animMs();
            if (p <= 0f) {
                finished = true;
                client.setScreen(parent);
                return 0f;
            }
            return p;
        }
        return MathHelper.clamp((now - openStart) / (float) animMs(), 0f, 1f);
    }

    // --------------------------------------------------------------- render

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        if (finished) return;
        float p = progress();
        if (finished) return;

        ModConfig k = ModConfig.I;
        TextRenderer tr = textRenderer;

        c.getMatrices().pushMatrix();
        if (p < 1f) {
            float e = 1f - (float) Math.pow(1f - p, 3);        // ease-out
            float s = 0.55f + 0.45f * e;
            float ty = (1f - e) * ph * 0.75f;
            float bx = px + pw / 2f, by = py + ph;
            c.getMatrices().translate(0f, ty);
            c.getMatrices().translate(bx, by);
            c.getMatrices().scale(s, s);
            c.getMatrices().translate(-bx, -by);
        }

        int panel = (k.menuColor & 0xFFFFFF) | ((int) (MathHelper.clamp(k.menuOpacity, 0.1f, 1f) * 255) << 24);
        Gfx.rounded(c, px, py, pw, ph, k.menuRadius, panel);
        Gfx.ring(c, px, py, pw, ph, k.menuRadius, Gfx.withAlpha(k.accent, 0.8f));

        drawTitle(c);
        c.drawCenteredTextWithShadow(tr, "PVP HUD · 1.21.11 · FABRIC", px + pw / 2, py + 36, 0xFF8E9AB8);

        boolean list = open < 0;
        boolean root = list && group < 0;
        boolean results = root && !query.trim().isEmpty();
        search.visible = root;
        if (root) {
            Gfx.rounded(c, px + 16, py + 50, pw - 32, 20, 7, 0x24FFFFFF);
            Gfx.ring(c, px + 16, py + 50, pw - 32, 20, 7, 0x22FFFFFF);
            c.drawTextWithShadow(tr, "?", px + 22, py + 56, 0xFF8E9AB8);
        } else {
            boolean hb = in(mx, my, cx, py + 50, 22, 20);
            Gfx.rounded(c, cx, py + 50, 22, 20, 7, hb ? Gfx.withAlpha(k.accent, 0.5f) : 0x24FFFFFF);
            c.drawCenteredTextWithShadow(tr, "<", cx + 11, py + 56, 0xFFFFFFFF);
            String title = open >= 0 ? groups.get(group).name() + " / " + cats.get(open).name() : groups.get(group).name();
            c.drawTextWithShadow(tr, title, cx + 32, py + 56, 0xFFFFFFFF);
        }

        boolean inList = in(mx, my, cx, cy, cw, ch);
        int total;
        c.enableScissor(cx, cy, cx + cw, cy + ch);
        if (list && !results) {
            List<Cat> cards = cards();
            total = cards.size() * (CARD_H + CARD_GAP);
            scroll = MathHelper.clamp(scroll, 0, Math.max(0, total - ch));
            int y = cy - (int) scroll;
            for (Cat cat : cards) {
                boolean hov = inList && !animating() && my >= y && my < y + CARD_H;
                if (y + CARD_H > cy && y < cy + ch) drawCard(c, tr, cat, cx, y, cw - 8, hov);
                y += CARD_H + CARD_GAP;
            }
        } else {
            List<Row> rows = currentRows();
            total = 0;
            for (Row r : rows) total += r.h();
            scroll = MathHelper.clamp(scroll, 0, Math.max(0, total - ch));
            int y = cy - (int) scroll;
            for (Row r : rows) {
                int rh = r.h();
                // wiersze poza widocznym obszarem (i tak ucięte przez scissor) pomijamy zamiast je rysować
                if (y + rh > cy && y < cy + ch) r.draw(c, tr, cx, y, cw - 8, mx, my);
                y += rh;
            }
            if (results && rows.isEmpty()) c.drawTextWithShadow(tr, "Brak wyników", cx + 2, cy + 8, 0xFF8E9AB8);
        }
        c.disableScissor();

        if (total > ch) {
            int bh = Math.max(16, ch * ch / total);
            int by = cy + (int) ((ch - bh) * (scroll / (total - ch)));
            Gfx.rounded(c, cx + cw - 3, by, 2, bh, 1, 0x80FFFFFF);
        }

        c.drawTextWithShadow(tr, "Kółko myszy: przewijanie", px + 16, py + ph - 15, 0xFF8E9AB8);
        String r = "Prawy Shift: zamknij";
        c.drawTextWithShadow(tr, r, px + pw - 16 - tr.getWidth(r), py + ph - 15, 0xFF8E9AB8);

        super.render(c, mx, my, delta);   // pole wyszukiwania (w tej samej transformacji co reszta)
        c.getMatrices().popMatrix();
    }

    // Tytuł rysowany jest w każdej klatce, więc obiekty tekstu, szerokości i kolory liczymy tylko raz.
    private static final String TITLE = "VISUALS";
    private static final int[][] TITLE_RING = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}, {-1, -1}, {1, 1}, {-1, 1}, {1, -1}};
    private Text[] titleChars;
    private int[] titleWidths;
    private int[] titleColors;
    private int titleTotal;

    private void initTitle() {
        int len = TITLE.length();
        titleChars = new Text[len];
        titleWidths = new int[len];
        titleColors = new int[len];
        int total = 0;
        for (int i = 0; i < len; i++) {
            titleChars[i] = Text.literal(String.valueOf(TITLE.charAt(i))).formatted(Formatting.BOLD);
            titleWidths[i] = textRenderer.getWidth(titleChars[i]);
            total += titleWidths[i] + (i < len - 1 ? 3 : 0);
            float f = len == 1 ? 0f : i / (float) (len - 1);
            titleColors[i] = lerp(0xFFA9CEFF, 0xFF3D78F2, f);
        }
        titleTotal = total;
    }

    private void drawTitle(DrawContext c) {
        if (titleChars == null) initTitle();
        float sc = 2.6f;
        int spacing = 3;
        float x0 = px + pw / 2f - titleTotal * sc / 2f;
        float y0 = py + 11;
        int off = 0;
        int accent = ModConfig.I.accent & 0xFFFFFF;
        int glow2 = (0x1C << 24) | accent, glow1 = (0x40 << 24) | accent;
        for (int i = 0; i < titleChars.length; i++) {
            Text ch = titleChars[i];
            c.getMatrices().pushMatrix();
            c.getMatrices().translate(x0 + off * sc, y0);
            c.getMatrices().scale(sc, sc);
            for (int[] o : TITLE_RING) c.drawText(textRenderer, ch, o[0] * 2, o[1] * 2, glow2, false);
            for (int[] o : TITLE_RING) c.drawText(textRenderer, ch, o[0], o[1], glow1, false);
            c.drawText(textRenderer, ch, 0, 0, titleColors[i], false);
            c.getMatrices().popMatrix();
            off += titleWidths[i] + spacing;
        }
    }

    private static int lerp(int a, int b, float t) {
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    private void drawCard(DrawContext c, TextRenderer tr, Cat cat, int x, int y, int w, boolean hov) {
        int acc = ModConfig.I.accent;
        Gfx.rounded(c, x, y, w, CARD_H, 9, hov ? Gfx.withAlpha(acc, 0.35f) : 0x18FFFFFF);
        if (hov) Gfx.ring(c, x, y, w, CARD_H, 9, Gfx.withAlpha(acc, 0.7f));
        Gfx.rounded(c, x + 6, y + 5, 24, 24, 7, Gfx.withAlpha(acc, 0.30f));
        c.drawCenteredTextWithShadow(tr, cat.name().substring(0, 1), x + 18, y + 13, 0xFFCFE0FF);
        c.drawTextWithShadow(tr, cat.name(), x + 38, y + 7, 0xFFFFFFFF);
        c.drawTextWithShadow(tr, cat.desc(), x + 38, y + 19, 0xFF8E9AB8);
        c.drawTextWithShadow(tr, ">", x + w - 14, y + 13, 0xFF8E9AB8);
    }

    private List<Row> currentRows() {
        if (open >= 0) return cats.get(open).rows();
        List<Row> out = new ArrayList<>();
        String q = query.trim().toLowerCase(Locale.ROOT);
        for (Cat cat : cats) {
            for (Row r : cat.rows()) {
                String l = r.label();
                if (!l.isEmpty() && l.toLowerCase(Locale.ROOT).contains(q)) out.add(r);
            }
        }
        return out;
    }

    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    // ----------------------------------------------------------------- input

    @Override
    public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubled) {
        double mx = click.x(), my = click.y();
        int button = click.button();
        if (animating()) return true;
        if (open < 0 && group < 0 && in(mx, my, px + 16, py + 50, pw - 32, 20)) {
            return super.mouseClicked(click, doubled);
        }
        search.setFocused(false);

        if ((open >= 0 || group >= 0) && in(mx, my, cx, py + 50, cw, 20)) {
            if (in(mx, my, cx, py + 50, 22, 20) || in(mx, my, cx + 32, py + 50, 160, 20)) {
                back();
                return true;
            }
        }

        if (in(mx, my, cx, cy, cw, ch)) {
            boolean results = open < 0 && group < 0 && !query.trim().isEmpty();
            if (open < 0 && !results) {
                int y = cy - (int) scroll;
                List<Cat> cards = cards();
                for (int i = 0; i < cards.size(); i++) {
                    if (my >= y && my < y + CARD_H) {
                        Cat cat = cards.get(i);
                        if (group < 0) {
                            group = i;
                            scroll = 0;
                        } else if (cat.action() != null) {
                            cat.action().run();
                        } else {
                            open = cats.indexOf(cat);
                            scroll = 0;
                        }
                        return true;
                    }
                    y += CARD_H + CARD_GAP;
                }
            } else {
                int y = cy - (int) scroll;
                for (Row r : currentRows()) {
                    if (my >= y && my < y + r.h()) {
                        if (r.click(this, cx, y, cw - 8, mx, my, button)) {
                            active = r;
                            return true;
                        }
                        return true;
                    }
                    y += r.h();
                }
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseDragged(net.minecraft.client.gui.Click click, double dx, double dy) {
        double mx = click.x(), my = click.y();
        int button = click.button();
        if (active != null) {
            active.drag(cx, cw - 8, mx);
            return true;
        }
        return super.mouseDragged(click, dx, dy);
    }

    @Override
    public boolean mouseReleased(net.minecraft.client.gui.Click click) {
        double mx = click.x(), my = click.y();
        int button = click.button();
        active = null;
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double h, double v) {
        scroll -= v * 24;
        return true;
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyInput input) {
        int keyCode = input.key(), scanCode = input.scancode(), modifiers = input.modifiers();
        if (keyCode == 344 /* prawy Shift */ && !(search != null && search.isFocused())) {
            close();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public void close() {
        if (closing) return;
        ModConfig.save();
        if (!ModConfig.I.animEnabled) {
            finished = true;
            client.setScreen(parent);
            return;
        }
        closing = true;
        closeStart = Util.getMeasuringTimeMs();
    }

    // ------------------------------------------------------------------ rows

    interface Row {
        default int h() {
            return ROW_H;
        }

        default String label() {
            return "";
        }

        void draw(DrawContext c, TextRenderer tr, int x, int y, int w, int mx, int my);

        default boolean click(ConfigScreen s, int x, int y, int w, double mx, double my, int button) {
            return false;
        }

        default void drag(int x, int w, double mx) {
        }
    }

    private static void drawLabel(DrawContext c, TextRenderer tr, String t, int x, int y) {
        c.drawTextWithShadow(tr, t, x + 2, y + 7, 0xFFE6E8EE);
    }

    private static boolean onCtrl(double mx, int x, int w) {
        return mx >= x + w - CTRL_W;
    }

    private record Header(String text) implements Row {
        public int h() {
            return 22;
        }

        public void draw(DrawContext c, TextRenderer tr, int x, int y, int w, int mx, int my) {
            c.drawTextWithShadow(tr, text.toUpperCase(Locale.ROOT), x + 2, y + 10, ModConfig.I.accent);
            c.fill(x + 2, y + 20, x + w, y + 21, 0x33FFFFFF);
        }
    }

    private record Info(String text) implements Row {
        public void draw(DrawContext c, TextRenderer tr, int x, int y, int w, int mx, int my) {
            c.drawTextWithShadow(tr, text, x + 2, y + 7, 0xFF8E9AB8);
        }
    }

    private record Action(String name, String btn, Runnable run) implements Row {
        public String label() {
            return name;
        }

        public void draw(DrawContext c, TextRenderer tr, int x, int y, int w, int mx, int my) {
            drawLabel(c, tr, name, x, y);
            int sx = x + w - CTRL_W;
            Gfx.rounded(c, sx, y + 3, CTRL_W, 16, 6, Gfx.withAlpha(ModConfig.I.accent, 0.8f));
            c.drawCenteredTextWithShadow(tr, btn, sx + CTRL_W / 2, y + 7, 0xFFFFFFFF);
        }

        public boolean click(ConfigScreen s, int x, int y, int w, double mx, double my, int b) {
            if (!onCtrl(mx, x, w)) return false;
            run.run();
            return false;
        }
    }

    private record Toggle(String name, BooleanSupplier get, Consumer<Boolean> set) implements Row {
        public String label() {
            return name;
        }

        public void draw(DrawContext c, TextRenderer tr, int x, int y, int w, int mx, int my) {
            drawLabel(c, tr, name, x, y);
            boolean on = get.getAsBoolean();
            int bx = x + w - 30, by = y + 5;
            Gfx.rounded(c, bx, by, 28, 12, 6, on ? ModConfig.I.accent : 0xFF3A3D48);
            int kx = on ? bx + 16 : bx + 2;
            Gfx.rounded(c, kx, by + 2, 10, 8, 4, 0xFFFFFFFF);
        }

        public boolean click(ConfigScreen s, int x, int y, int w, double mx, double my, int b) {
            set.accept(!get.getAsBoolean());
            return false;
        }
    }

    private record Slider(String name, double min, double max, double step, DoubleSupplier get, DoubleConsumer set,
                          String fmt) implements Row {
        public String label() {
            return name;
        }

        public void draw(DrawContext c, TextRenderer tr, int x, int y, int w, int mx, int my) {
            drawLabel(c, tr, name, x, y);
            int sx = x + w - CTRL_W, sw = CTRL_W;
            Gfx.rounded(c, sx, y + 4, sw, 14, 6, 0xFF2B2E38);
            double t = (get.getAsDouble() - min) / (max - min);
            int fw = (int) (sw * MathHelper.clamp(t, 0, 1));
            if (fw > 1) Gfx.rounded(c, sx, y + 4, Math.max(fw, 8), 14, 6, ModConfig.I.accent);
            String v = String.format(fmt, get.getAsDouble());
            c.drawCenteredTextWithShadow(tr, v, sx + sw / 2, y + 8, 0xFFFFFFFF);
        }

        public boolean click(ConfigScreen s, int x, int y, int w, double mx, double my, int b) {
            if (!onCtrl(mx, x, w)) return false;
            drag(x, w, mx);
            return true;
        }

        public void drag(int x, int w, double mx) {
            double t = MathHelper.clamp((mx - (x + w - CTRL_W)) / CTRL_W, 0, 1);
            double v = min + t * (max - min);
            v = Math.round(v / step) * step;
            set.accept(MathHelper.clamp(v, min, max));
        }
    }

    private record Cycle(String name, String[] options, IntSupplier get, IntConsumer set) implements Row {
        public String label() {
            return name;
        }

        public void draw(DrawContext c, TextRenderer tr, int x, int y, int w, int mx, int my) {
            drawLabel(c, tr, name, x, y);
            int sx = x + w - CTRL_W;
            Gfx.rounded(c, sx, y + 3, CTRL_W, 16, 6, 0xFF2B2E38);
            Gfx.ring(c, sx, y + 3, CTRL_W, 16, 6, 0x44FFFFFF);
            c.drawCenteredTextWithShadow(tr, options[get.getAsInt() % options.length], sx + CTRL_W / 2, y + 7, 0xFFFFFFFF);
        }

        public boolean click(ConfigScreen s, int x, int y, int w, double mx, double my, int b) {
            if (!onCtrl(mx, x, w)) return false;
            int d = b == 1 ? options.length - 1 : 1;
            set.accept((get.getAsInt() + d) % options.length);
            return false;
        }
    }

    private record ColorRow(String name, IntSupplier get, IntConsumer set) implements Row {
        public String label() {
            return name;
        }

        public void draw(DrawContext c, TextRenderer tr, int x, int y, int w, int mx, int my) {
            drawLabel(c, tr, name, x, y);
            int sx = x + w - CTRL_W;
            Gfx.rounded(c, sx, y + 3, CTRL_W, 16, 6, 0xFF2B2E38);
            c.fill(sx + 5, y + 6, sx + 29, y + 16, 0xFF555555);
            c.fill(sx + 5, y + 6, sx + 29, y + 16, get.getAsInt());
            c.drawTextWithShadow(tr, String.format("#%06X", get.getAsInt() & 0xFFFFFF), sx + 36, y + 7, 0xFFFFFFFF);
        }

        public boolean click(ConfigScreen s, int x, int y, int w, double mx, double my, int b) {
            if (!onCtrl(mx, x, w)) return false;
            s.client.setScreen(new ColorPickerScreen(s, name, get, set));
            return false;
        }
    }

    // ------------------------------------------------------------ definicje

    private static Row toggle(String n, BooleanSupplier g, Consumer<Boolean> s) {
        return new Toggle(n, g, s);
    }

    private static Row slider(String n, double min, double max, double step, String fmt, DoubleSupplier g, DoubleConsumer s) {
        return new Slider(n, min, max, step, g, s, fmt);
    }

    private static Row color(String n, IntSupplier g, IntConsumer s) {
        return new ColorRow(n, g, s);
    }

    private void elemRows(List<Row> r, String title, ModConfig.Elem e, boolean hasMax, boolean hasVertical) {
        r.add(new Header(title));
        r.add(toggle("Włączone", () -> e.enabled, v -> e.enabled = v));
        if (hasVertical) r.add(toggle("Układ pionowy", () -> e.vertical, v -> e.vertical = v));
        r.add(toggle("Tło i ramka", () -> e.bg, v -> e.bg = v));
        r.add(slider("Pozycja X", 0, 1, 0.005, "%.3f", () -> e.x, v -> e.x = (float) v));
        r.add(slider("Pozycja Y", 0, 1, 0.005, "%.3f", () -> e.y, v -> e.y = (float) v));
        r.add(slider("Skala", 0.5, 3, 0.05, "%.2fx", () -> e.scale, v -> e.scale = (float) v));
        if (hasMax) r.add(slider("Maks. efektów", 1, 16, 1, "%.0f", () -> e.max, v -> e.max = (int) v));
    }

    private void buildCats() {
        final String[] bar3 = {"Pasek (vanilla)", "Liczba", "Pasek + liczba"};
        final String[] hp3 = {"Pasek", "Liczba", "Pasek + liczba"};
        final String[] mode3 = {"Tylko uderzenie", "Tylko patrzenie", "Uderzenie lub patrzenie"};

        // Edytor HUD (przycisk-kategoria, bez własnych opcji)
        cats.add(new Cat("Edytor HUD", "Przeciągaj elementy po ekranie, kółko = skala", List.of(),
                () -> client.setScreen(new HudEditorScreen(this))));

        // Panel przeciwnika
        List<Row> t = new ArrayList<>();
        t.add(new Header("Panel celu"));
        t.add(toggle("Włączony", () -> ModConfig.I.targetEnabled, v -> ModConfig.I.targetEnabled = v));
        t.add(new Cycle("Kiedy pokazać", mode3, () -> ModConfig.I.targetMode, v -> ModConfig.I.targetMode = v));
        t.add(slider("Czas pokazania", 1, 15, 0.5, "%.1f s", () -> ModConfig.I.targetTime, v -> ModConfig.I.targetTime = (float) v));
        t.add(toggle("Układ pionowy", () -> ModConfig.I.targetVertical, v -> ModConfig.I.targetVertical = v));
        t.add(slider("Pozycja X", 0, 1, 0.005, "%.3f", () -> ModConfig.I.targetX, v -> ModConfig.I.targetX = (float) v));
        t.add(slider("Pozycja Y", 0, 1, 0.005, "%.3f", () -> ModConfig.I.targetY, v -> ModConfig.I.targetY = (float) v));
        t.add(slider("Skala", 0.5, 3, 0.05, "%.2fx", () -> ModConfig.I.targetScale, v -> ModConfig.I.targetScale = (float) v));
        t.add(new Header("Zawartość"));
        t.add(toggle("Zdrowie", () -> ModConfig.I.targetShowHealth, v -> ModConfig.I.targetShowHealth = v));
        t.add(new Cycle("Styl zdrowia", hp3, () -> ModConfig.I.targetHealthStyle, v -> ModConfig.I.targetHealthStyle = v));
        t.add(toggle("Serca zamiast HP", () -> ModConfig.I.targetHearts, v -> ModConfig.I.targetHearts = v));
        t.add(toggle("Ikony serc (zdrowie i absorpcja)", () -> ModConfig.I.targetHealthIcons, v -> ModConfig.I.targetHealthIcons = v));
        t.add(toggle("Itemy w rękach", () -> ModConfig.I.targetShowHands, v -> ModConfig.I.targetShowHands = v));
        t.add(toggle("Zbroja", () -> ModConfig.I.targetShowArmor, v -> ModConfig.I.targetShowArmor = v));
        t.add(new Header("Wygląd"));
        t.add(color("Tło", () -> ModConfig.I.targetBg, v -> ModConfig.I.targetBg = v));
        t.add(color("Ramka", () -> ModConfig.I.targetBorder, v -> ModConfig.I.targetBorder = v));
        t.add(color("Tekst", () -> ModConfig.I.targetText, v -> ModConfig.I.targetText = v));
        t.add(slider("Zaokrąglenie", 0, 12, 1, "%.0f px", () -> ModConfig.I.targetRadius, v -> ModConfig.I.targetRadius = (int) v));
        cats.add(new Cat("Panel przeciwnika", "Serca, itemy, zbroja, wygląd panelu", t, null));

        // Status HUD
        List<Row> s = new ArrayList<>();
        s.add(new Header("Ogólne"));
        s.add(toggle("Cały HUD moda", () -> ModConfig.I.hudEnabled, v -> ModConfig.I.hudEnabled = v));
        s.add(toggle("Ukryj vanilla efekty", () -> ModConfig.I.hideVanillaEffects, v -> ModConfig.I.hideVanillaEffects = v));
        s.add(new Cycle("Wytrzymałość", bar3, () -> ModConfig.I.statusDurStyle, v -> ModConfig.I.statusDurStyle = v));
        s.add(toggle("Liczba itemów zamiast dura", () -> ModConfig.I.itemCountInsteadOfDura, v -> ModConfig.I.itemCountInsteadOfDura = v));
        s.add(new Info("np. totem: pokaże, ile totemów masz w ekwipunku"));
        elemRows(s, "Effect status (twoje efekty)", ModConfig.I.effectsHud, true, true);
        elemRows(s, "Armor status (twoja zbroja)", ModConfig.I.armorHud, false, true);
        elemRows(s, "Item status (ręka / offhand)", ModConfig.I.itemHud, false, true);
        cats.add(new Cat("Status HUD", "Efekty, zbroja i itemy w rękach", s, null));

        // Koordynaty i kompas
        List<Row> co = new ArrayList<>();
        elemRows(co, "Koordynaty i kierunek (kwadrat)", ModConfig.I.coordsHud, false, false);
        co.add(new Header("Opcje"));
        co.add(toggle("Kierunki 8-stronne (NE, SW...)", () -> ModConfig.I.compass8, v -> ModConfig.I.compass8 = v));
        co.add(toggle("Pokaż drugi wymiar (Overworld/Nether)", () -> ModConfig.I.coordsShowOther, v -> ModConfig.I.coordsShowOther = v));
        cats.add(new Cat("Koordynaty", "Pozycja i kierunek w jednym kwadracie", co, null));

        // Ping i CPS
        List<Row> pi = new ArrayList<>();
        elemRows(pi, "Ping i CPS", ModConfig.I.pingHud, false, false);
        pi.add(new Header("Opcje"));
        pi.add(toggle("Pokaż ping", () -> ModConfig.I.pingShow, v -> ModConfig.I.pingShow = v));
        pi.add(toggle("Pokaż CPS", () -> ModConfig.I.cpsShow, v -> ModConfig.I.cpsShow = v));
        pi.add(toggle("CPS prawego przycisku", () -> ModConfig.I.cpsRight, v -> ModConfig.I.cpsRight = v));
        cats.add(new Cat("Ping i CPS", "Małe okno z pingiem i klikaniem", pi, null));

        // Keystrokes
        List<Row> ke = new ArrayList<>();
        elemRows(ke, "Keystrokes", ModConfig.I.keysHud, false, false);
        ke.add(new Header("Opcje"));
        ke.add(toggle("Przyciski myszy (LMB/RMB + CPS)", () -> ModConfig.I.keysShowMouse, v -> ModConfig.I.keysShowMouse = v));
        ke.add(toggle("Spacja", () -> ModConfig.I.keysShowSpace, v -> ModConfig.I.keysShowSpace = v));
        cats.add(new Cat("Keystrokes", "WASD, myszka i spacja", ke, null));

        // Cooldowny
        List<Row> cd = new ArrayList<>();
        elemRows(cd, "Cooldowny itemów", ModConfig.I.cooldownHud, false, true);
        cd.add(new Header("Opcje"));
        cd.add(slider("Maks. cooldownów naraz", 1, 8, 1, "%.0f", () -> ModConfig.I.cooldownMax, v -> ModConfig.I.cooldownMax = (int) v));
        cd.add(toggle("Pokaż custom model data", () -> ModConfig.I.cooldownCmd, v -> ModConfig.I.cooldownCmd = v));
        cd.add(new Info("Czas z dokładnością do 0.1 s; przy nowym cooldownie chwilę się szacuje."));
        cats.add(new Cat("Cooldowny", "Nazwa, ikona, model data i sekundy", cd, null));

        // Combo i dystans
        List<Row> cb = new ArrayList<>();
        elemRows(cb, "Combo i dystans", ModConfig.I.comboHud, false, false);
        cb.add(new Header("Opcje"));
        cb.add(toggle("Dystans ostatniego uderzenia", () -> ModConfig.I.comboShowDist, v -> ModConfig.I.comboShowDist = v));
        cb.add(toggle("Combo counter", () -> ModConfig.I.comboShowCombo, v -> ModConfig.I.comboShowCombo = v));
        cb.add(slider("Reset combo po", 0.5, 6, 0.5, "%.1f s", () -> ModConfig.I.comboTimeout, v -> ModConfig.I.comboTimeout = (float) v));
        cb.add(slider("Czas pokazania dystansu", 1, 15, 0.5, "%.1f s", () -> ModConfig.I.distShowTime, v -> ModConfig.I.distShowTime = (float) v));
        cats.add(new Cat("Combo i dystans", "Combo oraz odległość trafienia", cb, null));

        // Licznik itemów
        List<Row> ct = new ArrayList<>();
        elemRows(ct, "Licznik itemów", ModConfig.I.counterHud, false, true);
        ct.add(new Header("Wybrane itemy"));
        ct.add(new Action("Wybierz itemy", "Otwórz listę", () -> client.setScreen(new ItemPickerScreen(this))));
        ct.add(new Info("Liczy itemy w ekwipunku i offhandzie."));
        cats.add(new Cat("Licznik itemów", "Ile masz wybranych itemów", ct, null));

        // Ostrzeżenia
        List<Row> w = new ArrayList<>();
        w.add(new Header("Niskie HP"));
        w.add(toggle("Czerwone brzegi ekranu", () -> ModConfig.I.lowHpEnabled, v -> ModConfig.I.lowHpEnabled = v));
        w.add(slider("Pokaż poniżej (serca)", 1, 10, 0.5, "%.1f", () -> ModConfig.I.lowHpHearts, v -> ModConfig.I.lowHpHearts = (float) v));
        w.add(color("Kolor", () -> ModConfig.I.lowHpColor, v -> ModConfig.I.lowHpColor = v | 0xFF000000));
        w.add(slider("Przezroczystość", 0.1, 1, 0.05, "%.2f", () -> ModConfig.I.lowHpOpacity, v -> ModConfig.I.lowHpOpacity = (float) v));
        w.add(slider("Szerokość brzegów", 0.05, 0.35, 0.01, "%.2f", () -> ModConfig.I.lowHpSize, v -> ModConfig.I.lowHpSize = (float) v));
        w.add(toggle("Pulsowanie", () -> ModConfig.I.lowHpPulse, v -> ModConfig.I.lowHpPulse = v));
        w.add(new Action("Podgląd (2,5 s)", "Pokaż", () -> Warnings.previewUntil = System.currentTimeMillis() + 2500));
        w.add(new Header("Zbroja"));
        w.add(toggle("Czerwony wykrzyknik na zbroi", () -> ModConfig.I.armorWarnEnabled, v -> ModConfig.I.armorWarnEnabled = v));
        w.add(slider("Ostrzegaj poniżej", 1, 50, 1, "%.0f %%", () -> ModConfig.I.armorWarnPercent, v -> ModConfig.I.armorWarnPercent = (float) v));
        w.add(toggle("Dźwięk ostrzeżenia", () -> ModConfig.I.armorWarnSound, v -> ModConfig.I.armorWarnSound = v));
        w.add(slider("Głośność dźwięku", 0.05, 1, 0.05, "%.2f", () -> ModConfig.I.armorWarnVolume, v -> ModConfig.I.armorWarnVolume = (float) v));
        w.add(new Action("Test dźwięku", "Odtwórz", () -> SoundFx.play(ModConfig.I.armorWarnVolume)));
        w.add(new Info("Dźwięk gra tylko, gdy zbroja SPADNIE poniżej progu."));
        cats.add(new Cat("Ostrzeżenia", "Niskie HP i zniszczona zbroja", w, null));

        // HitColor
        List<Row> hc = new ArrayList<>();
        hc.add(new Header("Kolor trafienia"));
        hc.add(toggle("Własny kolor podświetlenia", () -> ModConfig.I.hitColorEnabled, v -> ModConfig.I.hitColorEnabled = v));
        hc.add(color("Kolor", () -> ModConfig.I.hitColor, v -> ModConfig.I.hitColor = v | 0xFF000000));
        hc.add(slider("Przezroczystość", 0.1, 1, 0.05, "%.2f", () -> ModConfig.I.hitOpacity, v -> ModConfig.I.hitOpacity = (float) v));
        hc.add(toggle("Podświetlaj zbroję", () -> ModConfig.I.hitColorArmorEnabled, v -> ModConfig.I.hitColorArmorEnabled = v));
        hc.add(new Info("Części zbroi i przedmioty w rękach można włączać niezależnie."));
        cats.add(new Cat("HitColor", "Kolor podświetlenia trafionych", hc, null));

        // Efekt panelu
        List<Row> fx = new ArrayList<>();
        fx.add(new Header("Efekt ataku (panel przeciwnika)"));
        fx.add(new Cycle("Rodzaj efektu", new String[]{"Gwiazdki", "Iskry", "Konfetti", "Fale", "Błysk panelu", "Mieszany"},
                () -> ModConfig.I.attackFxStyle, v -> ModConfig.I.attackFxStyle = v));
        fx.add(toggle("Efekt włączony", () -> ModConfig.I.attackFxEnabled, v -> ModConfig.I.attackFxEnabled = v));
        fx.add(slider("Ilość cząsteczek", 1, 30, 1, "%.0f", () -> ModConfig.I.attackFxCount, v -> ModConfig.I.attackFxCount = (int) v));
        fx.add(toggle("Różne kolory", () -> ModConfig.I.attackFxRainbow, v -> ModConfig.I.attackFxRainbow = v));
        fx.add(color("Kolor (gdy jeden)", () -> ModConfig.I.attackFxColor, v -> ModConfig.I.attackFxColor = v | 0xFF000000));
        fx.add(new Action("Test", "Pokaż", Fx::testAttack));
        cats.add(new Cat("Efekt panelu", "Cząsteczki na panelu przeciwnika po trafieniu", fx, null));

        // Efekt zabójstwa
        List<Row> kf = new ArrayList<>();
        kf.add(new Header("Efekt zabójstwa"));
        kf.add(toggle("Efekt po zabiciu gracza", () -> ModConfig.I.killFxEnabled, v -> ModConfig.I.killFxEnabled = v));
        kf.add(new Action("Kill efekty", "Otwórz GUI", () -> client.setScreen(new KillEffectsScreen(this))));
        kf.add(new Info("Wykrywa zabójstwo po śmierci, zniknięciu celu lub komunikacie serwera."));
        cats.add(new Cat("Efekt zabójstwa", "Animacja po zabiciu gracza", kf, null));

        // Celownik
        List<Row> cr = new ArrayList<>();
        cr.add(new Header("Własny celownik"));
        cr.add(toggle("Własny celownik włączony", () -> ModConfig.I.crossEnabled, v -> ModConfig.I.crossEnabled = v));
        cr.add(toggle("Ukryj celownik vanilla", () -> ModConfig.I.crossHideVanilla, v -> ModConfig.I.crossHideVanilla = v));
        cr.add(slider("Rozmiar", 0.5, 5, 0.25, "%.2fx", () -> ModConfig.I.crossScale, v -> ModConfig.I.crossScale = (float) v));
        cr.add(slider("Przezroczystość", 0.1, 1, 0.05, "%.2f", () -> ModConfig.I.crossOpacity, v -> ModConfig.I.crossOpacity = (float) v));
        cr.add(new Action("Rysuj celownik", "Otwórz edytor", () -> client.setScreen(new CrosshairScreen(this))));
        cr.add(new Info("Siatka 15x15: lewy przycisk maluje, prawy gumkuje."));
        cats.add(new Cat("Celownik", "Narysuj własny celownik pikselami", cr, null));

        // Itemy w rękach (1. osoba)
        List<Row> hd = new ArrayList<>();
        hd.add(new Header("Ułożenie i uderzenie itemów"));
        hd.add(new Action("Edytor ułożenia", "Otwórz edytor", () -> client.setScreen(new ItemPoseScreen(this))));
        hd.add(new Info("Ustawienia dotyczą KATEGORII (np. wszystkie miecze), a nie ręki."));
        hd.add(new Info("Zmienia się tylko item. Pusta ręka zostaje bez zmian."));
        hd.add(new Info("W edytorze: ułożenie + tempo i przechył uderzenia, wartości co do 0.001."));
        cats.add(new Cat("Itemy w rękach", "Ułożenie kategorii itemów i animacja uderzenia", hd, null));

        // Motywy
        List<Row> th = new ArrayList<>();
        th.add(new Header("Motywy kolorystyczne"));
        for (Themes.Theme theme : Themes.ALL) th.add(new Action(theme.name(), "Zastosuj", () -> Themes.apply(theme)));
        th.add(new Info("Motyw zmienia kolory i zaokrąglenia menu i paneli."));
        cats.add(new Cat("Motywy", "Gotowe zestawy kolorów", th, null));

        // Profile (przycisk-kategoria)
        cats.add(new Cat("Profile", "Zapisuj, kopiuj i wczytuj całe ustawienia", List.of(),
                () -> client.setScreen(new ProfileScreen(this))));

        // Hitboxy i marker
        List<Row> h = new ArrayList<>();
        h.add(new Header("Hitboxy graczy"));
        h.add(toggle("Hitboxy włączone", () -> ModConfig.I.hitboxEnabled, v -> ModConfig.I.hitboxEnabled = v));
        h.add(color("Kolor hitboxu", () -> ModConfig.I.hitboxColor, v -> ModConfig.I.hitboxColor = v));
        h.add(slider("Grubość hitboxu", 0.5, 10, 0.5, "%.1f", () -> ModConfig.I.hitboxThickness, v -> ModConfig.I.hitboxThickness = (float) v));
        h.add(slider("Zasięg hitboxów", 8, 128, 4, "%.0f m", () -> ModConfig.I.hitboxRange, v -> ModConfig.I.hitboxRange = (float) v));
        h.add(toggle("Inny kolor, gdy patrzę", () -> ModConfig.I.hitboxLookEnabled, v -> ModConfig.I.hitboxLookEnabled = v));
        h.add(color("Kolor hitboxu (patrzę)", () -> ModConfig.I.hitboxLookColor, v -> ModConfig.I.hitboxLookColor = v));
        h.add(new Info("Hitboxy nie są widoczne przez ściany."));
        h.add(new Header("Marker na celu"));
        h.add(toggle("Marker włączony", () -> ModConfig.I.markerEnabled, v -> ModConfig.I.markerEnabled = v));
        h.add(color("Kolor markera", () -> ModConfig.I.markerColor, v -> ModConfig.I.markerColor = v));
        h.add(slider("Rozmiar markera", 2, 30, 1, "%.0f", () -> ModConfig.I.markerSize, v -> ModConfig.I.markerSize = (float) v));
        h.add(slider("Prędkość obrotu", 0.1, 5, 0.1, "%.1fx", () -> ModConfig.I.markerSpeed, v -> ModConfig.I.markerSpeed = (float) v));
        h.add(new Cycle("Styl markera", new String[]{"Pełny (z wypełnieniem)", "Kontur (bez wypełnienia)", "Same rogi"},
                () -> ModConfig.I.markerStyle, v -> ModConfig.I.markerStyle = v));
        h.add(slider("Długość rogów", 0.05, 0.5, 0.01, "%.2f", () -> ModConfig.I.markerCornerLen, v -> ModConfig.I.markerCornerLen = (float) v));
        h.add(toggle("Rogi rozłączone (nie stykają się)", () -> ModConfig.I.markerCornersSeparate, v -> ModConfig.I.markerCornersSeparate = v));
        h.add(slider("Grubość linii", 0.05, 0.5, 0.01, "%.2f", () -> ModConfig.I.markerThickness, v -> ModConfig.I.markerThickness = (float) v));
        h.add(new Info("Długość rogów działa przy stylu \"Same rogi\"."));
        cats.add(new Cat("Hitboxy i marker", "Kolor, grubość, obracający się kwadrat", h, null));

        // Kostki ze szlakiem
        List<Row> cubeRows = new ArrayList<>();
        cubeRows.add(new Header("Kostki wokół celu"));
        cubeRows.add(toggle("Kostki włączone", () -> ModConfig.I.cubesEnabled, v -> ModConfig.I.cubesEnabled = v));
        cubeRows.add(new Action("Style kostek", "Otwórz GUI", () -> client.setScreen(new CubeStylesScreen(this))));
        cubeRows.add(color("Kolor kostek", () -> ModConfig.I.cubesColor, v -> ModConfig.I.cubesColor = v));
        cubeRows.add(slider("Liczba kostek", 1, 3, 1, "%.0f", () -> ModConfig.I.cubesCount, v -> ModConfig.I.cubesCount = (int) v));
        cubeRows.add(new Cycle("Tryb ruchu (tylko meteoryt)", new String[]{"Orbita", "Losowe latanie"},
                () -> ModConfig.I.cubesMode, v -> ModConfig.I.cubesMode = v));
        cubeRows.add(slider("Rozmiar kostek", 2, 10, 0.5, "%.1f", () -> ModConfig.I.cubesSize, v -> ModConfig.I.cubesSize = (float) v));
        cubeRows.add(slider("Prędkość", 0.2, 4, 0.1, "%.1fx", () -> ModConfig.I.cubesSpeed, v -> ModConfig.I.cubesSpeed = (float) v));
        cubeRows.add(slider("Długość szlaku", 0.1, 1, 0.05, "%.2f s", () -> ModConfig.I.cubesTrail, v -> ModConfig.I.cubesTrail = (float) v));
        cubeRows.add(toggle("Meteoryt 3D (wyłącz = płaski, lżejszy)", () -> ModConfig.I.cubes3D, v -> ModConfig.I.cubes3D = v));
        cubeRows.add(toggle("Iskry i poświata", () -> ModConfig.I.cubesSparks, v -> ModConfig.I.cubesSparks = v));
        cubeRows.add(new Info("Kostki są widoczne tylko, gdy patrzysz na gracza, którego możesz uderzyć."));
        cats.add(new Cat("Kostki", "Kostki ze szlakiem wokół celu", cubeRows, null));

        // Wygląd i animacje
        List<Row> a = new ArrayList<>();
        a.add(new Header("Wygląd menu"));
        a.add(color("Kolor akcentu", () -> ModConfig.I.accent, v -> ModConfig.I.accent = v | 0xFF000000));
        a.add(color("Kolor panelu", () -> ModConfig.I.menuColor, v -> ModConfig.I.menuColor = v | 0xFF000000));
        a.add(slider("Przezroczystość menu", 0.1, 1, 0.01, "%.2f", () -> ModConfig.I.menuOpacity, v -> ModConfig.I.menuOpacity = (float) v));
        a.add(slider("Zaokrąglenie menu", 0, 16, 1, "%.0f px", () -> ModConfig.I.menuRadius, v -> ModConfig.I.menuRadius = (int) v));
        a.add(new Header("Animacje"));
        a.add(toggle("Animacja otwierania menu", () -> ModConfig.I.animEnabled, v -> ModConfig.I.animEnabled = v));
        a.add(slider("Czas animacji", 100, 600, 10, "%.0f ms", () -> ModConfig.I.animMs, v -> ModConfig.I.animMs = (int) v));
        cats.add(new Cat("Wygląd i animacje", "Kolory, zaokrąglenia, szybkość animacji", a, null));
    }
}
