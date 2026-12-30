package pl.pvphud.gui;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import pl.pvphud.ModConfig;
import pl.pvphud.cosmetic.Catalog;
import pl.pvphud.cosmetic.Cosmetics;
import pl.pvphud.cosmetic.Outfits;
import pl.pvphud.gui.Rows.Row;
import pl.pvphud.util.Gfx;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/**
 * Edytor kosmetyków: po lewej lista elementów, na środku postać (przeciąganie obraca), po prawej ustawienia.
 * Liczony w tej samej siatce 960x540 co menu.
 */
public class CosmeticsScreen extends Screen {
    private static final int VW = 960, VH = 540;
    private static final int LX = 75, TOP = 70, LW = 170, H = 400;
    private static final int PX = 255, PW = 370;
    private static final int SX = 635, SW = 250;
    private static final int ROWS_X = SX + 14, ROWS_W = SW - 28, ROWS_Y = TOP + 44, ROWS_H = H - 52;

    private static final String[] POSES = {"Stanie", "Bieg", "Lot", "Kucanie"};
    private static final int SETS = Catalog.CATEGORIES.length;          // ostatnia kategoria: zestawy

    private static int category = 0;
    private static String selected = "angel";
    private static int setSel = 0;                                      // gotowe, potem własne

    private final Screen parent;
    private final Ui u = new Ui();
    private List<Row> rows = List.of();
    private Row active;
    private int activeY;
    private float scroll, listScroll;
    private static final int LIST_Y = TOP + 70, LIST_H = 296;
    private float rotation = 150f;          // start: widok z tyłu pod lekkim kątem
    private boolean rotating;
    private float scale = 1f, offX, offY;

    public CosmeticsScreen(Screen parent) {
        super(Text.literal("Kosmetyki"));
        this.parent = parent;
        Cosmetics.previewPose = 0;
    }

    @Override
    protected void init() {
        scale = Math.min(width / (float) VW, height / (float) VH);
        offX = (width / scale - VW) / 2f;
        offY = (height / scale - VH) / 2f;
        if (Cosmetics.previewPose < 0) Cosmetics.previewPose = 0;
        build();
    }

    // ---- lista po lewej ----

    private int listSize() {
        return category == SETS ? Outfits.PRESETS.length + Outfits.OWN : Catalog.category(category).size();
    }

    private String entryName(int i) {
        if (category != SETS) return Catalog.category(category).get(i).name();
        int n = Outfits.PRESETS.length;
        return i < n ? Outfits.PRESETS[i].name() : "Mój zestaw " + (i - n + 1);
    }

    private boolean entrySelected(int i) {
        return category == SETS ? setSel == i : Catalog.category(category).get(i).key().equals(selected);
    }

    private boolean entryWorn(int i) {
        return category != SETS && Catalog.worn(ModConfig.I, Catalog.category(category).get(i).key());
    }

    private String title() {
        return category == SETS ? entryName(setSel) : Catalog.get(selected).name();
    }

    private void switchCategory(int d) {
        category = Math.floorMod(category + d, SETS + 1);
        if (category != SETS) selected = Catalog.category(category).get(0).key();
        scroll = 0;
        listScroll = 0;
        build();
    }

    private void clickEntry(int i, int button) {
        if (category == SETS) {
            setSel = i;
        } else {
            String key = Catalog.category(category).get(i).key();
            boolean on = Catalog.worn(ModConfig.I, key);
            // pierwszy klik zakłada, drugi klik (albo prawy) zdejmuje
            if (button == 1 || selected.equals(key)) Catalog.wear(ModConfig.I, key, !on);
            else if (!on) Catalog.wear(ModConfig.I, key, true);
            selected = key;
            ModConfig.save();
        }
        scroll = 0;
        build();
    }

    private Row percent(String name, double min, double max, java.util.function.DoubleSupplier get,
                        java.util.function.DoubleConsumer set) {
        return new Rows.Slider(name, min, max, 1, "%.0f%%", () -> get.getAsDouble() * 100, v -> set.accept(v / 100));
    }

    private void build() {
        List<Row> r = new ArrayList<>();
        if (category == SETS) buildSet(r);
        else buildItem(r);
        rows = r;
        active = null;
    }

    private void buildSet(List<Row> r) {
        int n = Outfits.PRESETS.length;
        if (setSel < n) {
            Outfits.Preset p = Outfits.PRESETS[setSel];
            StringBuilder list = new StringBuilder("W zestawie:");
            for (String key : p.keys()) list.append(' ').append(Catalog.get(key).name()).append(',');
            r.add(new Rows.Info(list.substring(0, list.length() - 1)));
            r.add(new Rows.Button("Załóż zestaw", () -> {
                Outfits.apply(p);
                ModConfig.save();
            }));
        } else {
            int slot = setSel - n;
            Outfits.Outfit o = Outfits.own(slot);
            StringBuilder list = new StringBuilder();
            if (o != null && o.worn != null) {
                for (String key : o.worn) list.append(list.length() == 0 ? "" : ", ").append(Catalog.get(key).name());
            }
            r.add(new Rows.Info(list.length() == 0 ? "Pusto. Załóż to, co chcesz, i zapisz tutaj." : "W zestawie: " + list));
            r.add(new Rows.Button("Załóż zestaw", () -> {
                Outfits.apply(Outfits.own(slot));
                ModConfig.save();
            }));
            r.add(new Rows.Button("Zapisz obecny wygląd", () -> {
                Outfits.save(slot);
                build();
            }));
        }
        r.add(new Rows.Button("Zdejmij wszystko", () -> {
            Outfits.unwearAll();
            ModConfig.save();
        }));
    }

    private void buildItem(List<Row> r) {
        String key = selected;
        Catalog.Item item = Catalog.get(key);
        ModConfig.Cosmetic c = ModConfig.I.item(key);
        r.add(new Rows.Toggle("Założone", () -> Catalog.worn(ModConfig.I, key), v -> Catalog.wear(ModConfig.I, key, v)));
        r.add(percent("Rozmiar", 25, 300, () -> c.size, v -> c.size = (float) v));
        boolean trail = key.equals("trail");
        if (!trail) {
            r.add(new Rows.Slider("Wysokość", -0.6, 0.6, 0.02, "%.2f", () -> c.offsetY, v -> c.offsetY = (float) v));
            r.add(new Rows.Slider("Przód / tył", -0.4, 0.4, 0.01, "%.2f", () -> c.offsetZ, v -> c.offsetZ = (float) v));
        }
        if (!trail && !key.equals("jetpack") && !key.equals("pet")) {
            r.add(new Rows.Slider(item.cat() == 0 ? "Kąt rozłożenia" : "Pochylenie", -30, 45, 1, "%.0f°",
                    () -> c.angle, v -> c.angle = (float) v));
        }
        r.add(new Palette(item.label1(), () -> c.color1, v -> c.color1 = v));
        r.add(new Palette(item.label2(), () -> c.color2, v -> c.color2 = v));
        r.add(percent("Krycie", 20, 100, () -> c.alpha, v -> c.alpha = (float) v));
        boolean animated = item.cat() == 0 || key.equals("halo") || key.equals("cape") || key.equals("tail")
                || key.equals("pet") || key.equals("jetpack");
        if (animated) r.add(percent("Szybkość animacji", 0, 300, () -> c.speed, v -> c.speed = (float) v));
        if (animated || trail) r.add(percent("Siła animacji", 0, 200, () -> c.strength, v -> c.strength = (float) v));
        if (item.cat() == 0 || item.cat() == 2) {
            r.add(new Rows.Toggle("Ukryj przy elytrze", () -> ModConfig.I.wingsHideElytra, v -> ModConfig.I.wingsHideElytra = v));
        }
        r.add(new Rows.Button("Przywróć domyślne", () -> {
            ModConfig.I.setItem(key, item.defaults());
            build();
        }));
    }

    /** Gotowe kolory w dwóch rzędach, ostatnie kółko otwiera pełny wybór. */
    private final class Palette implements Row {
        private final int[] presets = {0xFFFFFFFF, 0xFFCFE6FF, 0xFFFFD84A, 0xFFFF8A2A, 0xFFE0303F, 0xFF8E1420,
                0xFFFF5FA8, 0xFF9B7BFF, 0xFF3DA5FF, 0xFF38E0D0, 0xFF4BE08A, 0xFF1C1014};
        private final String name;
        private final IntSupplier get;
        private final IntConsumer set;

        Palette(String name, IntSupplier get, IntConsumer set) {
            this.name = name;
            this.get = get;
            this.set = set;
        }

        public int h(Ui ui, int w) {
            return 52;
        }

        public void draw(Ui ui, int x, int y, int w, int mx, int my) {
            ui.text(Ui.Font.UI, name, x, y + 8, Ui.TEXT);
            for (int i = 0; i <= presets.length; i++) {
                int cx = x + (i % 7) * 30 + 2, cy = y + 16 + (i / 7) * 18;
                boolean custom = i == presets.length;
                int col = custom ? 0xFF000000 | get.getAsInt() : presets[i];
                if (!custom && (presets[i] & 0xFFFFFF) == (get.getAsInt() & 0xFFFFFF)) ui.ring(cx - 2, cy - 2, 18, 18, 9, 0xFFFFFFFF);
                ui.rect(cx, cy, 14, 14, 7, col);
                if (custom) ui.icon("palette", cx + 3, cy + 3, 8, 0xFF808080);
            }
        }

        @Override
        public boolean click(ConfigScreen s, int x, int y, int w, double mx, double my, int button) {
            for (int i = 0; i <= presets.length; i++) {
                int cx = x + (i % 7) * 30 + 2, cy = y + 16 + (i / 7) * 18;
                if (!Ui.in(mx, my, cx - 2, cy - 2, 18, 18)) continue;
                if (i < presets.length) set.accept(presets[i]);
                else {
                    ModConfig.save();
                    client.setScreen(new ColorPickerScreen(CosmeticsScreen.this, name, get, v -> set.accept(v | 0xFF000000)));
                }
                return true;
            }
            return false;
        }
    }

    // ------------------------------------------------------------ rysowanie

    @Override
    public void renderBackground(DrawContext c, int mx, int my, float d) {
        c.draw();
        applyBlur();
        c.fill(0, 0, width, height, 0x66050710);
    }

    private int[] itemRect(int i) {
        return new int[]{LX + 10, LIST_Y + 2 + i * 28 - Math.round(listScroll), LW - 20, 25};
    }

    private int[] poseRect(int i) {
        int w = (PW - 20 - 12) / 4;
        return new int[]{PX + 10 + i * (w + 4), TOP + H - 30, w, 20};
    }

    @Override
    public void render(DrawContext c, int mx0, int my0, float delta) {
        u.frame(c);
        renderBackground(c, mx0, my0, delta);   // w 1.21.4 tło rysuje sam ekran
        int mx = (int) (mx0 / scale - offX), my = (int) (my0 / scale - offY);
        int radius = ModConfig.I.menuRadius;

        c.getMatrices().push();
        c.getMatrices().scale(scale, scale, 1f);
        c.getMatrices().translate(offX, offY, 0f);

        u.glass(LX, TOP, LW, H, radius);
        u.text(Ui.Font.HEAD, "Kosmetyki", LX + 14, TOP + 22, Ui.TEXT);
        String cat = category == SETS ? "Zestawy" : Catalog.CATEGORIES[category];
        u.rect(LX + 10, TOP + 40, LW - 20, 24, 8, Ui.FIELD);
        u.icon("left", LX + 18, TOP + 47, 11, Ui.TEXT);
        u.icon("right", LX + LW - 29, TOP + 47, 11, Ui.TEXT);
        u.textCentered(Ui.Font.BOLD, cat, LX + LW / 2, TOP + 52, Ui.accent());
        listScroll = MathHelper.clamp(listScroll, 0, Math.max(0, listSize() * 28 - LIST_H));
        c.enableScissor(LX + 4, LIST_Y, LX + LW - 4, LIST_Y + LIST_H);
        boolean overList = Ui.in(mx, my, LX, LIST_Y, LW, LIST_H);
        for (int i = 0; i < listSize(); i++) {
            int[] r = itemRect(i);
            float hv = u.anim("it:" + category + ":" + i, overList && Ui.in(mx, my, r[0], r[1], r[2], r[3]) ? 1f : 0f);
            u.rect(r[0], r[1], r[2], r[3], 8, Gfx.mix(0x0CFFFFFF, 0x18FFFFFF, hv));
            if (entrySelected(i)) {
                u.rect(r[0], r[1], r[2], r[3], 8, Gfx.withAlpha(Ui.accent(), 0.25f));
                u.ring(r[0], r[1], r[2], r[3], 8, Ui.accent());
            }
            u.text(Ui.Font.NAME, entryName(i), r[0] + 10, r[1] + 12.5f, Ui.TEXT);
            if (entryWorn(i)) u.icon("check", r[0] + r[2] - 18, r[1] + 7, 10, Ui.accent());
        }
        c.disableScissor();
        if (listSize() * 28 > LIST_H) {
            int bh = LIST_H * LIST_H / (listSize() * 28);
            int by = LIST_Y + Math.round((LIST_H - bh) * (listScroll / (listSize() * 28 - LIST_H)));
            u.rect(LX + LW - 6, by, 2, bh, 1, 0x60FFFFFF);
        }
        u.button("cosback", LX + 10, TOP + H - 28, LW - 20, 20, "Gotowe",
                Ui.in(mx, my, LX + 10, TOP + H - 28, LW - 20, 20), true);

        u.glass(PX, TOP, PW, H, radius);
        u.textCentered(Ui.Font.SMALL, "Przeciągnij, aby obrócić postać", PX + PW / 2, TOP + 16, Ui.MUTED);
        for (int i = 0; i < POSES.length; i++) {
            int[] r = poseRect(i);
            u.button("pose" + i, r[0], r[1], r[2], r[3], POSES[i], Ui.in(mx, my, r[0], r[1], r[2], r[3]),
                    Cosmetics.previewPose == i);
        }

        u.glass(SX, TOP, SW, H, radius);
        u.text(Ui.Font.HEAD, title(), SX + 14, TOP + 22, Ui.TEXT);
        int total = 0;
        for (Row r : rows) total += r.h(u, ROWS_W);
        scroll = MathHelper.clamp(scroll, 0, Math.max(0, total - ROWS_H));
        c.enableScissor(SX + 4, ROWS_Y, SX + SW - 4, ROWS_Y + ROWS_H);
        int y = ROWS_Y - Math.round(scroll);
        boolean inside = Ui.in(mx, my, SX, ROWS_Y, SW, ROWS_H);
        for (Row r : rows) {
            int h = r.h(u, ROWS_W);
            if (y + h > ROWS_Y && y < ROWS_Y + ROWS_H) r.draw(u, ROWS_X, y, ROWS_W, inside ? mx : -10000, inside ? my : -10000);
            y += h;
        }
        c.disableScissor();
        if (total > ROWS_H) {
            int bh = Math.max(20, ROWS_H * ROWS_H / total);
            int by = ROWS_Y + Math.round((ROWS_H - bh) * (scroll / (total - ROWS_H)));
            u.rect(SX + SW - 7, by, 2, bh, 1, 0x60FFFFFF);
        }
        c.getMatrices().pop();

        drawPlayer(c);
    }

    /** Nasza postać z obrotem. Współrzędne ekranu (bez macierzy menu). */
    private void drawPlayer(DrawContext c) {
        ClientPlayerEntity p = client.player;
        if (p == null) return;
        int x1 = Math.round((PX + 6 + offX) * scale), x2 = Math.round((PX + PW - 6 + offX) * scale);
        int y1 = Math.round((TOP + 28 + offY) * scale), y2 = Math.round((TOP + H - 38 + offY) * scale);

        // gra rysuje postać z jej aktualnymi kątami: ustawiamy je na chwilę i zaraz przywracamy
        float body = p.bodyYaw, prevBody = p.prevBodyYaw, head = p.headYaw, prevHead = p.prevHeadYaw;
        float pitch = p.getPitch(), prevPitch = p.prevPitch;
        p.bodyYaw = p.prevBodyYaw = p.headYaw = p.prevHeadYaw = 180f + rotation;
        p.setPitch(0f);
        p.prevPitch = 0f;
        float size = (y2 - y1) * 0.30f;
        c.enableScissor(x1, y1, x2, y2);
        InventoryScreen.drawEntity(c, (x1 + x2) / 2f, (y1 + y2) / 2f, size, new Vector3f(0f, p.getHeight() / 2f + 0.08f, 0f),
                new Quaternionf().rotateZ((float) Math.PI), null, p);
        c.disableScissor();
        p.bodyYaw = body;
        p.prevBodyYaw = prevBody;
        p.headYaw = head;
        p.prevHeadYaw = prevHead;
        p.setPitch(pitch);
        p.prevPitch = prevPitch;
    }

    // ------------------------------------------------------------ wejście

    @Override
    public boolean mouseClicked(double rawX, double rawY, int button) {
        double mx = rawX / scale - offX, my = rawY / scale - offY;
        if (Ui.in(mx, my, LX + 10, TOP + 40, LW - 20, 24)) {
            switchCategory(mx < LX + LW / 3.0 || button == 1 ? -1 : 1);
            return true;
        }
        for (int i = 0; i < listSize(); i++) {
            int[] r = itemRect(i);
            if (Ui.in(mx, my, LX, LIST_Y, LW, LIST_H) && Ui.in(mx, my, r[0], r[1], r[2], r[3])) {
                clickEntry(i, button);
                return true;
            }
        }
        if (Ui.in(mx, my, LX + 10, TOP + H - 28, LW - 20, 20)) {
            close();
            return true;
        }
        for (int i = 0; i < POSES.length; i++) {
            int[] r = poseRect(i);
            if (Ui.in(mx, my, r[0], r[1], r[2], r[3])) {
                Cosmetics.previewPose = i;
                return true;
            }
        }
        if (Ui.in(mx, my, PX, TOP, PW, H)) {
            rotating = true;
            return true;
        }
        if (Ui.in(mx, my, SX, ROWS_Y, SW, ROWS_H)) {
            int y = ROWS_Y - Math.round(scroll);
            for (Row r : rows) {
                int h = r.h(u, ROWS_W);
                if (my >= y && my < y + h) {
                    if (mx >= ROWS_X && mx < ROWS_X + ROWS_W && r.click(null, ROWS_X, y, ROWS_W, mx, my, button)) {
                        active = r;
                        activeY = y;
                    }
                    break;
                }
                y += h;
            }
        }
        return true;
    }

    @Override
    public boolean mouseDragged(double rawX, double rawY, int button, double dx, double dy) {
        if (rotating) rotation = (rotation + (float) (dx / scale) * 0.9f) % 360f;
        else if (active != null) active.drag(ROWS_X, activeY, ROWS_W, rawX / scale - offX, rawY / scale - offY);
        return true;
    }

    @Override
    public boolean mouseReleased(double rawX, double rawY, int button) {
        rotating = false;
        if (active != null) {
            active = null;
            ModConfig.save();
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double h, double v) {
        if (mx / scale - offX < LX + LW) listScroll -= (float) v * 28;
        else scroll -= (float) v * 28;
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key == 256) {
            close();
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public void removed() {
        Cosmetics.previewPose = -1;
        ModConfig.save();
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }
}
