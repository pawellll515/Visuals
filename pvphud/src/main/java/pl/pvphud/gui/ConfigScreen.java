package pl.pvphud.gui;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;
import pl.pvphud.ModConfig;
import pl.pvphud.gui.Modules.Module;
import pl.pvphud.gui.Rows.Row;
import pl.pvphud.hud.Themes;
import pl.pvphud.render.KillEffects;
import pl.pvphud.util.Gfx;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Menu "VISUALS": dok na dole (Wygląd / Walka / Ekran), po lewej kafelki modułów, po prawej ustawienia
 * wybranego, w rogu profil. Całość liczona w siatce 960x540 i skalowana do okna, więc wygląda tak samo
 * przy każdej skali GUI. Otwiera się prawym Shiftem.
 */
public class ConfigScreen extends Screen {

    private static final int VW = 960, VH = 540;
    private static final int GX = 75, GY = 125, GW = 545;              // panel z kafelkami
    private static final int SX = 635, SY = 70, SW = 250, SH = 390;    // panel ustawień
    private static final int TILE_H = 75, TILE_GAP = 8;
    private static final int KW = 570, KH = 420;                       // okno efektów zabójstwa

    private static int lastTab = 1;

    private final Screen parent;
    private final Ui u = new Ui();
    private final List<List<Module>> tabs = Modules.build();
    private final ProfilePopup profiles;

    private int tab = lastTab;
    private Module selected;
    private List<Row> rows = List.of();
    private float scroll, scrollShown;
    private Row active;
    private int activeY;

    private boolean searching;
    private String query = "";
    private boolean killWindow;

    // układ okna w bieżącej klatce
    private float scale = 1f, offX, offY;

    private final long openStart = Util.getMeasuringTimeMs();
    private long closeStart, tabStart = openStart, sideStart = openStart;
    private int tabDir = 1;
    private boolean closing, finished;

    public ConfigScreen(Screen parent) {
        super(Text.literal("Visuals"));
        this.parent = parent;
        this.profiles = new ProfilePopup(this::reload);
        select(tabs.get(tab).get(0));
    }

    private void select(Module m) {
        if (selected != m) {
            sideStart = Util.getMeasuringTimeMs();
            scroll = scrollShown = 0;
        }
        selected = m;
        rows = m.rows().build(this);
        active = null;
    }

    /** Po zmianie profilu: ustawienia mogły być inne, budujemy wiersze od nowa. */
    private void reload() {
        rows = selected.rows().build(this);
        active = null;
    }

    void openChild(Screen s) {
        ModConfig.save();
        client.setScreen(s);
    }

    @Override
    protected void init() {
        scale = Math.min(width / (float) VW, height / (float) VH);
        offX = (width / scale - VW) / 2f;
        offY = (height / scale - VH) / 2f;
        reload();
    }

    // ------------------------------------------------------------ animacje

    private long animMs() {
        return ModConfig.I.animEnabled ? Math.max(1, ModConfig.I.animMs) : 1;
    }

    /** 0..1: jak bardzo menu jest widoczne. */
    private float openProgress() {
        long now = Util.getMeasuringTimeMs();
        if (closing) return MathHelper.clamp(1f - (now - closeStart) / (float) animMs(), 0f, 1f);
        return MathHelper.clamp((now - openStart) / (animMs() * 1.4f), 0f, 1f);
    }

    private float since(long start, long delay, float len) {
        return ModConfig.I.animEnabled
                ? Ui.easeOut((Util.getMeasuringTimeMs() - start - delay) / (animMs() * len)) : 1f;
    }

    @Override
    public void renderBackground(DrawContext c, int mx, int my, float d) {
        float p = openProgress();
        if (p > 0.5f) {
            c.draw();      // HUD z bufora też ma zostać rozmyty
            applyBlur();
        }
        c.fill(0, 0, width, height, Gfx.withAlpha(0x66050710, p));
    }

    private void push(float dx, float dy, float alpha) {
        u.c.getMatrices().push();
        u.c.getMatrices().translate(dx, dy, 0f);
        u.alpha = alpha;
    }

    private void pop() {
        u.c.getMatrices().pop();
        u.alpha = 1f;
    }

    // ------------------------------------------------------------ render

    @Override
    public void render(DrawContext c, int mx0, int my0, float delta) {
        if (finished) return;
        if (closing && openProgress() <= 0f) {
            finished = true;
            client.setScreen(parent);
            return;
        }
        u.frame(c);
        renderBackground(c, mx0, my0, delta);   // w 1.21.4 tło rysuje sam ekran
        float e = Ui.easeOut(openProgress());
        int mx = (int) (mx0 / scale - offX), my = (int) (my0 / scale - offY);
        // pod oknem modalnym i rozwiniętym profilem reszta nie reaguje na najechanie
        int bmx = killWindow || profiles.open ? -10000 : mx, bmy = bmx == -10000 ? -10000 : my;

        c.getMatrices().push();
        c.getMatrices().scale(scale, scale, 1f);
        c.getMatrices().translate(offX, offY, 0f);

        push(-40f * (1f - e), 0f, e);
        drawTitle();
        pop();

        push(0f, 30f * (1f - e), e);
        drawGrid(bmx, bmy, e);
        pop();

        float side = since(sideStart, 0, 1f);
        push(40f * (1f - e) + 16f * (1f - side), 0f, e);
        drawSide(bmx, bmy, e * (0.25f + 0.75f * side));
        pop();

        push(0f, 60f * (1f - e), e);
        drawDock(bmx, bmy);
        pop();

        push(-40f * (1f - e), 0f, e);
        c.getMatrices().translate(0f, 0f, 400f);
        profiles.drawChip(u, chipX(), chipY(), mx, my);
        profiles.draw(u, chipX(), chipY() - 6, mx, my);
        pop();

        c.getMatrices().push();
        c.getMatrices().translate(0f, 0f, 500f);
        drawKillWindow(mx, my, e);
        c.getMatrices().pop();
        c.getMatrices().pop();
    }

    private int chipX() {
        return (int) (20 - offX);
    }

    private int chipY() {
        return (int) (VH + offY) - ProfilePopup.CHIP_H - 20;
    }

    private void drawTitle() {
        int x = GX;
        String title = "VISUALS";
        for (int i = 0; i < title.length(); i++) {
            String ch = title.substring(i, i + 1);
            u.text(Ui.Font.TITLE, ch, x, 66, Gfx.mix(0xFFFFFFFF, Gfx.mix(Ui.accent(), 0xFFFFFFFF, 0.3f), i / 6f));
            x += u.width(Ui.Font.TITLE, ch) + 4;
        }
        u.text(Ui.Font.BOLD, "P V P   H U D", GX + 1, 92, 0xFFC5C9DA);
    }

    // ---- kafelki

    private int cols() {
        return !searching && tab == 2 ? 3 : 4;
    }

    private List<Module> shown() {
        if (!searching) return tabs.get(tab);
        List<Module> out = new ArrayList<>();
        String q = query.trim().toLowerCase(Locale.ROOT);
        for (List<Module> list : tabs) {
            for (Module m : list) {
                if (out.size() >= 12) break;
                boolean hit = q.isEmpty() || (m.name() + " " + m.sub().get()).toLowerCase(Locale.ROOT).contains(q);
                if (!hit) {
                    for (Row r : m.rows().build(this)) {
                        if (r.label().toLowerCase(Locale.ROOT).contains(q)) {
                            hit = true;
                            break;
                        }
                    }
                }
                if (hit) out.add(m);
            }
        }
        return out;
    }

    private int[] tileRect(int i) {
        int cols = cols();
        int tw = (GW - 28 - (cols - 1) * TILE_GAP) / cols;
        return new int[]{GX + 14 + (i % cols) * (tw + TILE_GAP), GY + 44 + (i / cols) * (TILE_H + TILE_GAP), tw, TILE_H};
    }

    private boolean themeStrip() {
        return !searching && tab == 0;
    }

    private int gridHeight(int count) {
        int r = Math.max(1, (count + cols() - 1) / cols());
        return 44 + r * TILE_H + (r - 1) * TILE_GAP + 14 + (themeStrip() ? 66 : 0);
    }

    /** Dół ostatniego rzędu kafelków (pasek motywów jest pod nim). */
    private int themeY() {
        int r = Math.max(1, (shown().size() + cols() - 1) / cols());
        return GY + 44 + r * TILE_H + (r - 1) * TILE_GAP;
    }

    private int[] themeRect(int i) {
        int n = Themes.ALL.length;
        int w = (GW - 28 - (n - 1) * 5) / n;
        return new int[]{GX + 14 + i * (w + 5), themeY() + 26, w, 40};
    }

    private void drawGrid(int mx, int my, float e) {
        List<Module> list = shown();
        int radius = ModConfig.I.menuRadius;
        float h = u.anim("gridH", gridHeight(list.size()));
        u.glass(GX, GY, GW, Math.round(h), radius);

        if (searching) {
            u.icon("search", GX + 14, GY + 16, 13, Ui.MUTED);
            String cursor = System.currentTimeMillis() / 500 % 2 == 0 ? "|" : "";
            u.text(Ui.Font.HEAD, query + cursor, GX + 33, GY + 23, Ui.TEXT);
            u.textRight(Ui.Font.SMALL, "Pisz, czego szukasz  ·  Esc: zamknij", GX + GW - 14, GY + 23, Ui.MUTED);
            if (list.isEmpty()) u.text(Ui.Font.UI, "Brak wyników", GX + 14, GY + 60, Ui.MUTED);
        } else {
            float t = since(tabStart, 0, 1f);
            u.c.getMatrices().push();
            u.c.getMatrices().translate(14f * tabDir * (1f - t), 0f, 0f);
            u.alpha = e * t;
            u.text(Ui.Font.HEAD, Modules.TABS[tab], GX + 14, GY + 23, Ui.TEXT);
            u.c.getMatrices().pop();
            u.alpha = e;
            u.textRight(Ui.Font.SMALL, "Lewy klik: włącz / wyłącz  ·  Prawy klik: ustawienia", GX + GW - 14, GY + 23, Ui.MUTED);
        }

        for (int i = 0; i < list.size(); i++) drawTile(list.get(i), tileRect(i), i, mx, my, e);

        if (themeStrip()) {
            float t = since(tabStart, 100, 1f);
            u.alpha = e * t;
            u.text(Ui.Font.UI, "Szybki wybór motywu", GX + 14, themeY() + 17, Ui.TEXT);
            for (int i = 0; i < Themes.ALL.length; i++) {
                Themes.Theme th = Themes.ALL[i];
                int[] r = themeRect(i);
                float hv = u.anim("th:" + i, Ui.in(mx, my, r[0], r[1], r[2], r[3]) ? 1f : 0f);
                boolean on = (ModConfig.I.accent & 0xFFFFFF) == (th.accent() & 0xFFFFFF)
                        && ModConfig.I.targetBg == th.bg();
                u.rect(r[0], r[1], r[2], r[3], 7, Gfx.mix(Ui.FIELD, 0xFF2A2F44, hv));
                if (on) u.ring(r[0], r[1], r[2], r[3], 7, th.accent());
                u.rect(r[0] + 7, r[1] + 6, 15, 15, 8, th.accent());
                u.rect(r[0] + 25, r[1] + 6, 15, 15, 8, th.menu() | 0xFF000000);
                u.ring(r[0] + 25, r[1] + 6, 15, 15, 8, 0x40FFFFFF);
                u.text(Ui.Font.SMALL, u.trim(Ui.Font.SMALL, th.name().replace(" (niebieski)", ""), r[2] - 10),
                        r[0] + 7, r[1] + 31, Ui.TEXT);
            }
        }
        u.alpha = 1f;
    }

    private void drawTile(Module m, int[] r, int i, int mx, int my, float e) {
        float t = since(tabStart, i * 28L, 1.1f);
        int x = r[0], y = r[1], w = r[2], h = r[3];
        boolean on = m.on() == null || m.on().getAsBoolean();
        float hv = u.anim("tile:" + m.id(), Ui.in(mx, my, x, y, w, h) ? 1f : 0f);
        float sel = u.anim("sel:" + m.id(), m == selected ? 1f : 0f);
        float lit = u.anim("lit:" + m.id(), on ? 1f : 0f);

        u.c.getMatrices().push();
        u.c.getMatrices().translate(14f * tabDir * (1f - t), 10f * (1f - t) - 2f * hv, 0f);
        u.alpha = e * t;
        u.rect(x, y, w, h, 9, Gfx.mix(0x0CFFFFFF, 0x18FFFFFF, hv));
        if (sel > 0.01f) u.rect(x, y, w, h, 9, Gfx.withAlpha(Ui.accent(), 0.27f * sel));
        u.ring(x, y, w, h, 9, Gfx.mix(0x12FFFFFF, Ui.accent(), sel));
        u.rect(x + 9, y + 9, 23, 23, 7, Gfx.mix(0xFF232635, Gfx.mix(0xFF232635, Ui.accent(), 0.35f), lit));
        u.icon(m.icon(), x + 14, y + 14, 13, Gfx.mix(0xFF7D8298, 0xFFE2DAFF, lit));
        if (m.on() != null) u.toggle("m:" + m.id(), x + w - 31, y + 14, on);
        else u.icon("right", x + w - 21, y + 15, 11, Ui.MUTED);
        u.text(Ui.Font.NAME, u.trim(Ui.Font.NAME, m.name(), w - 18), x + 9, y + 48, Ui.TEXT);
        u.text(Ui.Font.SMALL, u.trim(Ui.Font.SMALL, m.sub().get(), w - 18), x + 9, y + 62, Ui.MUTED);
        u.c.getMatrices().pop();
        u.alpha = 1f;
    }

    // ---- panel ustawień

    private static final int ROWS_Y = SY + 54, ROWS_H = SH - 62, ROWS_X = SX + 14, ROWS_W = SW - 28;

    private int contentHeight() {
        int total = 0;
        for (Row r : rows) total += r.h(u, ROWS_W);
        return total;
    }

    private void drawSide(int mx, int my, float contentAlpha) {
        float e = u.alpha;
        u.glass(SX, SY, SW, SH, ModConfig.I.menuRadius);
        u.alpha = contentAlpha;
        u.text(Ui.Font.HEAD, u.trim(Ui.Font.HEAD, selected.name(), SW - 60), ROWS_X, SY + 22, Ui.TEXT);
        u.text(Ui.Font.SMALL, selected.sub().get(), ROWS_X, SY + 38, Ui.MUTED);
        if (selected.on() != null) u.toggle("side:" + selected.id(), SX + SW - 37, SY + 16, selected.on().getAsBoolean());

        if (selected.id().equals("kill")) {
            u.button("killopen", ROWS_X, ROWS_Y + 4, ROWS_W, 22, "Wybierz efekt",
                    Ui.in(mx, my, ROWS_X, ROWS_Y + 4, ROWS_W, 22), true);
            List<String> info = u.wrap(Ui.Font.SMALL,
                    "Zabójstwo jest wykrywane po śmierci, zniknięciu celu albo komunikacie serwera.", ROWS_W);
            for (int i = 0; i < info.size(); i++) u.text(Ui.Font.SMALL, info.get(i), ROWS_X, ROWS_Y + 38 + i * 9, Ui.MUTED);
            u.alpha = e;
            return;
        }

        int total = contentHeight();
        scroll = MathHelper.clamp(scroll, 0, Math.max(0, total - ROWS_H));
        scrollShown = u.anim("scroll:" + selected.id(), scroll);
        u.c.enableScissor(SX + 4, ROWS_Y, SX + SW - 4, ROWS_Y + ROWS_H);
        int y = ROWS_Y - Math.round(scrollShown);
        boolean inside = Ui.in(mx, my, SX, ROWS_Y, SW, ROWS_H);
        for (Row r : rows) {
            int h = r.h(u, ROWS_W);
            if (y + h > ROWS_Y && y < ROWS_Y + ROWS_H) r.draw(u, ROWS_X, y, ROWS_W, inside ? mx : -10000, inside ? my : -10000);
            y += h;
        }
        u.c.disableScissor();
        if (total > ROWS_H) {
            int bh = Math.max(20, ROWS_H * ROWS_H / total);
            int by = ROWS_Y + Math.round((ROWS_H - bh) * (scrollShown / (total - ROWS_H)));
            u.rect(SX + SW - 7, by, 2, bh, 1, 0x60FFFFFF);
        }
        u.alpha = e;
    }

    // ---- dok

    /** x i szerokość: trzy zakładki, przycisk szukania, edytor HUD; [0] = całość. */
    private int[][] dockLayout() {
        int[][] out = new int[6][2];
        int total = 5;
        for (int i = 0; i < 3; i++) {
            out[i + 1][1] = u.width(Ui.Font.NAME, Modules.TABS[i]) + 42;
            total += out[i + 1][1] + 4;
        }
        out[4][1] = 26;
        out[5][1] = u.width(Ui.Font.BOLD, "Edytor HUD") + 37;
        total += 9 + out[4][1] + 4 + out[5][1] + 5;
        out[0][0] = (VW - total) / 2;
        out[0][1] = total;
        int x = out[0][0] + 5;
        for (int i = 1; i <= 3; i++) {
            out[i][0] = x;
            x += out[i][1] + 4;
        }
        out[4][0] = x + 9;
        out[5][0] = out[4][0] + out[4][1] + 4;
        return out;
    }

    private int dockY() {
        return Math.min((int) (VH + offY) - 56, VH - 56);
    }

    private void drawDock(int mx, int my) {
        int[][] d = dockLayout();
        int y = dockY();
        u.glass(d[0][0], y, d[0][1], 36, 18);
        float px = u.anim("pillX", d[tab + 1][0]);
        float pw = u.anim("pillW", d[tab + 1][1]);
        u.c.getMatrices().push();
        u.c.getMatrices().translate(px - Math.round(px), 0f, 0f);
        u.gradient(Math.round(px), y + 5, Math.round(pw), 26, 13);
        u.c.getMatrices().pop();
        for (int i = 0; i < 3; i++) {
            int x = d[i + 1][0];
            float hv = u.anim("dock:" + i, i == tab || Ui.in(mx, my, x, y + 5, d[i + 1][1], 26) ? 1f : 0f);
            int col = Gfx.mix(0xFFAAB0C4, 0xFFFFFFFF, hv);
            u.icon(Modules.TAB_ICONS[i], x + 13, y + 13, 11, col);
            u.text(Ui.Font.NAME, Modules.TABS[i], x + 29, y + 18, col);
        }
        u.fill(d[4][0] - 7, y + 10, d[4][0] - 6, y + 26, 0xFF333849);
        float sh = u.anim("dock:s", searching || Ui.in(mx, my, d[4][0], y + 5, 26, 26) ? 1f : 0f);
        u.rect(d[4][0], y + 5, 26, 26, 13, Gfx.mix(0xFF1D202E, Gfx.mix(0xFF1D202E, Ui.accent(), 0.55f), sh));
        u.icon("search", d[4][0] + 7, y + 12, 12, 0xFFE0E3EF);
        float hh = u.anim("dock:h", Ui.in(mx, my, d[5][0], y + 5, d[5][1], 26) ? 1f : 0f);
        u.rect(d[5][0], y + 5, d[5][1], 26, 13, Gfx.mix(0xFF1D202E, 0xFF2E3247, hh));
        u.icon("layout", d[5][0] + 10, y + 13, 11, 0xFFE0E3EF);
        u.text(Ui.Font.BOLD, "Edytor HUD", d[5][0] + 26, y + 18, 0xFFE0E3EF);
    }

    // ---- okno efektów zabójstwa

    private int[] killCard(int i) {
        int x = (VW - KW) / 2 + 18, y = (VH - KH) / 2 + 52;
        return new int[]{x + (i % 4) * 135, y + (i / 4) * 119, 129, 113};
    }

    private void drawKillWindow(int mx, int my, float e) {
        float t = u.anim("killwin", killWindow ? 1f : 0f);
        if (t < 0.02f) return;
        u.alpha = t * e;
        u.fill((int) -offX - 1, (int) -offY - 1, (int) (VW + offX) + 2, (int) (VH + offY) + 2, 0x99050710);
        float s = 0.9f + 0.1f * Ui.easeOut(t);
        u.c.getMatrices().push();
        u.c.getMatrices().translate(VW / 2f, VH / 2f, 0f);
        u.c.getMatrices().scale(s, s, 1f);
        u.c.getMatrices().translate(-VW / 2f, -VH / 2f, 0f);
        int x = (VW - KW) / 2, y = (VH - KH) / 2;
        u.glass(x, y, KW, KH, ModConfig.I.menuRadius);
        u.button("killback", x + 14, y + 14, 24, 24, "", Ui.in(mx, my, x + 14, y + 14, 24, 24), false);
        u.icon("left", x + 20, y + 20, 12, Ui.TEXT);
        u.text(Ui.Font.HEAD, "Efekt zabójstwa", x + 48, y + 26, Ui.TEXT);
        u.textRight(Ui.Font.UI, "Włączony", x + KW - 46, y + 26, Ui.MUTED);
        u.toggle("killwin", x + KW - 39, y + 20, ModConfig.I.killFxEnabled);

        for (int i = 0; i < KillEffects.ALL.size() && i < 12; i++) {
            KillEffects.Effect ef = KillEffects.ALL.get(i);
            int[] r = killCard(i);
            boolean sel = ef.id().equals(ModConfig.I.killFx);
            float hv = u.anim("kc:" + i, Ui.in(mx, my, r[0], r[1], r[2], r[3]) ? 1f : 0f);
            float st = u.anim("kcs:" + i, sel ? 1f : 0f);
            u.c.getMatrices().push();
            u.c.getMatrices().translate(0f, -2f * hv, 0f);
            u.rect(r[0], r[1], r[2], r[3], 9, Gfx.mix(Ui.FIELD, 0xFF2A2F44, hv));
            if (st > 0.01f) {
                u.rect(r[0], r[1], r[2], r[3], 9, Gfx.withAlpha(Ui.accent(), 0.22f * st));
                u.ring(r[0], r[1], r[2], r[3], 9, Gfx.withAlpha(Ui.accent(), st));
            }
            int iw = 121, ih = Math.round(iw * (float) ef.iconH() / ef.iconW());
            u.image(ef.icon(), r[0] + 4, r[1] + 8 + Math.max(0, (76 - ih) / 2), iw, ih, ef.iconW(), ef.iconH());
            u.textCentered(Ui.Font.BOLD, u.trim(Ui.Font.BOLD, ef.name(), r[2] - 8), r[0] + r[2] / 2, r[1] + 98, Ui.TEXT);
            if (st > 0.5f) {
                u.rect(r[0] + r[2] - 21, r[1] + 6, 15, 15, 8, Ui.accent());
                u.icon("check", r[0] + r[2] - 18, r[1] + 9, 9, 0xFFFFFFFF);
            }
            u.c.getMatrices().pop();
        }
        u.c.getMatrices().pop();
        u.alpha = 1f;
    }

    // ------------------------------------------------------------ wejście

    private void switchTab(int t) {
        searching = false;
        if (t == tab) return;
        tabDir = t > tab ? 1 : -1;
        tab = lastTab = t;
        tabStart = Util.getMeasuringTimeMs();
        select(tabs.get(t).get(0));
    }

    private void toggleSearch() {
        searching = !searching;
        query = "";
        tabStart = Util.getMeasuringTimeMs();
    }

    private void flip(Module m) {
        m.setOn().accept(!m.on().getAsBoolean());
        ModConfig.save();
    }

    @Override
    public boolean mouseClicked(double rawX, double rawY, int button) {
        if (closing) return true;
        double mx = rawX / scale - offX, my = rawY / scale - offY;

        if (killWindow) {
            clickKill(mx, my);
            return true;
        }
        if (profiles.open) {
            if (profiles.click(chipX(), chipY() - 6, mx, my)) return true;
            profiles.close();
            return true;
        }
        if (Ui.in(mx, my, chipX(), chipY(), ProfilePopup.CHIP_W, ProfilePopup.CHIP_H)) {
            profiles.toggle();
            return true;
        }

        int[][] d = dockLayout();
        int dy = dockY();
        if (Ui.in(mx, my, d[0][0], dy, d[0][1], 36)) {
            for (int i = 0; i < 3; i++) {
                if (Ui.in(mx, my, d[i + 1][0], dy + 5, d[i + 1][1], 26)) switchTab(i);
            }
            if (Ui.in(mx, my, d[4][0], dy + 5, 26, 26)) toggleSearch();
            if (Ui.in(mx, my, d[5][0], dy + 5, d[5][1], 26)) openChild(new HudEditorScreen(this));
            return true;
        }

        List<Module> list = shown();
        for (int i = 0; i < list.size(); i++) {
            int[] r = tileRect(i);
            if (!Ui.in(mx, my, r[0], r[1] - 2, r[2], r[3] + 2)) continue;
            Module m = list.get(i);
            if (button == 0 && m.on() != null) {
                flip(m);
                if (m == selected) reload();
            } else {
                select(m);
                if (m.id().equals("kill")) killWindow = true;
            }
            return true;
        }
        if (themeStrip()) {
            for (int i = 0; i < Themes.ALL.length; i++) {
                int[] r = themeRect(i);
                if (Ui.in(mx, my, r[0], r[1], r[2], r[3])) {
                    Themes.apply(Themes.ALL[i]);
                    return true;
                }
            }
        }

        if (selected.on() != null && Ui.in(mx, my, SX + SW - 40, SY + 12, 29, 21)) {
            flip(selected);
            return true;
        }
        if (selected.id().equals("kill")) {
            if (Ui.in(mx, my, ROWS_X, ROWS_Y + 4, ROWS_W, 22)) killWindow = true;
            return true;
        }
        if (Ui.in(mx, my, SX, ROWS_Y, SW, ROWS_H)) {
            int y = ROWS_Y - Math.round(scrollShown);
            for (Row r : rows) {
                int h = r.h(u, ROWS_W);
                if (my >= y && my < y + h) {
                    if (mx >= ROWS_X && mx < ROWS_X + ROWS_W && r.click(this, ROWS_X, y, ROWS_W, mx, my, button)) {
                        active = r;
                        activeY = y;
                    }
                    return true;
                }
                y += h;
            }
        }
        return true;
    }

    private void clickKill(double mx, double my) {
        int x = (VW - KW) / 2, y = (VH - KH) / 2;
        if (!Ui.in(mx, my, x, y, KW, KH) || Ui.in(mx, my, x + 14, y + 14, 24, 24)) {
            killWindow = false;
            return;
        }
        if (Ui.in(mx, my, x + KW - 42, y + 16, 30, 21)) {
            ModConfig.I.killFxEnabled = !ModConfig.I.killFxEnabled;
            ModConfig.save();
            return;
        }
        for (int i = 0; i < KillEffects.ALL.size() && i < 12; i++) {
            int[] r = killCard(i);
            if (Ui.in(mx, my, r[0], r[1], r[2], r[3])) {
                ModConfig.I.killFx = KillEffects.ALL.get(i).id();
                ModConfig.I.killFxEnabled = true;
                ModConfig.save();
                return;
            }
        }
    }

    @Override
    public boolean mouseDragged(double rawX, double rawY, int button, double dx, double dy) {
        if (active != null) {
            active.drag(ROWS_X, activeY, ROWS_W, rawX / scale - offX, rawY / scale - offY);
            return true;
        }
        return super.mouseDragged(rawX, rawY, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double rawX, double rawY, int button) {
        if (active != null) {
            active = null;
            ModConfig.save();     // zapis po puszczeniu przycisku: od razu trafia też do profilu
        }
        return super.mouseReleased(rawX, rawY, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double h, double v) {
        if (profiles.open) profiles.scroll(v);
        else if (!killWindow) scroll -= (float) v * 28;
        return true;
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        if (profiles.typing()) {
            profiles.type(String.valueOf(chr));
            return true;
        }
        if (searching && !profiles.open && !killWindow) {
            if (query.length() < 24) query += chr;
            return true;
        }
        return super.charTyped(chr, modifiers);
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (profiles.typing()) {
            if (key == 256) profiles.cancel();
            else if (key == 259) profiles.backspace();
            else if (key == 257 || key == 335) profiles.submit();
            return true;
        }
        if (key == 256) {   // Esc: najpierw zamyka to, co jest na wierzchu
            if (killWindow) killWindow = false;
            else if (profiles.open) profiles.close();
            else if (searching) toggleSearch();
            else close();
            return true;
        }
        if (searching) {
            if (key == 259 && !query.isEmpty()) query = query.substring(0, query.length() - 1);
            return true;
        }
        if (key == 344 /* prawy Shift */) {
            close();
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public void close() {
        if (closing) return;
        ModConfig.save();
        profiles.close();
        killWindow = false;
        if (!ModConfig.I.animEnabled) {
            finished = true;
            client.setScreen(parent);
            return;
        }
        closing = true;
        closeStart = Util.getMeasuringTimeMs();
    }
}
