package pl.pvphud.gui;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import pl.pvphud.ModConfig;
import pl.pvphud.hud.HandPose;
import pl.pvphud.util.Gfx;

import java.util.ArrayList;
import java.util.Locale;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Edytor ułożenia itemów w ręce. Lewa kolumna: kategoria (miecze, siekiery...). Prawa: tryb (Ułożenie / Uderzenie)
 * i zakładki Przesuwanie / Rozmiar / Rotacja. Wartości wpisujesz dokładnie (do 0.001).
 * Okno jest po lewej, żeby item w ręce (po prawej) było widać na żywo.
 */
public class ItemPoseScreen extends Screen {

    private record Hit(int x, int y, int w, int h, Runnable run) {}

    private record F(String label, Supplier<Float> get, Consumer<Float> set, float min, float max) {}

    private static int sel = -1;
    private static boolean swingMode;
    private static int tab;

    private final Screen parent;
    private final List<Hit> hits = new ArrayList<>();
    private final List<F> fields = new ArrayList<>();
    private double scroll;
    private int px, py, pw, ph, lx, ly, lw, lh, rx;

    public ItemPoseScreen(Screen parent) {
        super(Text.literal("Ułożenie itemów"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        pw = Math.min(width - 20, 470);
        ph = Math.min(height - 20, 300);
        px = 10;
        py = (height - ph) / 2;
        lx = px + 10;
        ly = py + 34;
        lw = 118;
        lh = ph - 34 - 12;
        rx = px + lw + 28;
        if (sel < 0) sel = client.player == null ? 0 : HandPose.indexOf(HandPose.category(client.player.getMainHandStack()));
        buildFields();
    }

    private ModConfig.HandCfg cfg() {
        return ModConfig.I.pose(HandPose.CATS[sel]);
    }

    private void buildFields() {
        fields.clear();
        ModConfig.HandCfg h = cfg();
        if (!swingMode) {
            switch (tab) {
                case 0 -> {
                    fields.add(new F("Przesunięcie X (lewo / prawo)", () -> h.x, v -> h.x = v, -2, 2));
                    fields.add(new F("Przesunięcie Y (dół / góra)", () -> h.y, v -> h.y = v, -2, 2));
                    fields.add(new F("Przesunięcie Z (dalej / bliżej)", () -> h.z, v -> h.z = v, -2, 2));
                }
                case 1 -> fields.add(new F("Rozmiar (1 = normalnie)", () -> h.scale, v -> h.scale = v, 0.05f, 5));
                default -> {
                    fields.add(new F("Obrót X (przód / tył)", () -> h.rx, v -> h.rx = v, -360, 360));
                    fields.add(new F("Obrót Y (skręt)", () -> h.ry, v -> h.ry = v, -360, 360));
                    fields.add(new F("Obrót Z (na boki)", () -> h.rz, v -> h.rz = v, -360, 360));
                }
            }
        } else {
            switch (tab) {
                case 0 -> {
                    fields.add(new F("Tempo zamachu w dół (1 = normalnie)", () -> h.speedDown, v -> h.speedDown = v, 0.1f, 10));
                    fields.add(new F("Tempo powrotu w górę (1 = normalnie)", () -> h.speedUp, v -> h.speedUp = v, 0.1f, 10));
                    fields.add(new F("Ruch w górę (+) / w dół (-)", () -> h.swingY, v -> h.swingY = v, -2, 2));
                    fields.add(new F("Ruch w boki", () -> h.swingX, v -> h.swingX = v, -2, 2));
                    fields.add(new F("Ruch do przodu (-) / do tyłu (+)", () -> h.swingZ, v -> h.swingZ = v, -2, 2));
                }
                case 1 -> fields.add(new F("Rozmiar w szczycie uderzenia (1 = bez zmian)", () -> h.swingScale, v -> h.swingScale = v, 0.05f, 5));
                default -> {
                    fields.add(new F("Przechył X (przód / tył)", () -> h.swingRx, v -> h.swingRx = v, -360, 360));
                    fields.add(new F("Przechył Y (skręt)", () -> h.swingRy, v -> h.swingRy = v, -360, 360));
                    fields.add(new F("Przechył Z (na boki)", () -> h.swingRz, v -> h.swingRz = v, -360, 360));
                }
            }
        }
        for (int i = 0; i < fields.size(); i++) {
            F f = fields.get(i);
            TextFieldWidget w = new TextFieldWidget(textRenderer, rx + 205, py + 78 + i * 24, 86, 16, Text.literal(f.label()));
            w.setMaxLength(12);
            w.setText(fmt(f.get().get()));
            w.setChangedListener(str -> {
                try {
                    float v = Float.parseFloat(str.replace(',', '.').trim());
                    f.set().accept(MathHelper.clamp(v, f.min(), f.max()));
                } catch (NumberFormatException ignored) {
                }
            });
            addDrawableChild(w);
        }
    }

    private static String fmt(float v) {
        return String.format(Locale.ROOT, "%.3f", v);
    }

    private void rebuild() {
        clearAndInit();
    }

    @Override
    public void renderBackground(DrawContext c, int mx, int my, float d) {
        // przezroczyste tło: item w ręce widać na żywo
    }

    private void button(DrawContext c, TextRenderer tr, int x, int y, int w, int h, String label, boolean on, int mx, int my, Runnable run) {
        ModConfig k = ModConfig.I;
        boolean over = mx >= x && mx < x + w && my >= y && my < y + h;
        int col = on ? k.accent : over ? Gfx.withAlpha(k.accent, 0.55f) : 0xFF2B2E38;
        Gfx.rounded(c, x, y, w, h, 5, col);
        c.drawCenteredTextWithShadow(tr, label, x + w / 2, y + (h - 8) / 2 + 1, 0xFFFFFFFF);
        hits.add(new Hit(x, y, w, h, run));
    }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        ModConfig k = ModConfig.I;
        TextRenderer tr = textRenderer;
        hits.clear();
        Gfx.rounded(c, px, py, pw, ph, k.menuRadius, Gfx.withAlpha(k.menuColor, Math.max(0.8f, k.menuOpacity)));
        Gfx.ring(c, px, py, pw, ph, k.menuRadius, Gfx.withAlpha(k.accent, 0.8f));
        c.drawTextWithShadow(tr, "Ułożenie itemów", px + 14, py + 12, k.accent);

        // kategorie
        c.enableScissor(lx, ly, lx + lw, ly + lh);
        int off = (int) scroll;
        for (int i = 0; i < HandPose.CATS.length; i++) {
            int y = ly + i * 17 - off;
            if (y + 17 < ly || y > ly + lh) continue;
            boolean on = i == sel;
            boolean over = mx >= lx && mx < lx + lw && my >= y && my < y + 16 && my >= ly && my < ly + lh;
            if (on) Gfx.rounded(c, lx, y, lw, 16, 5, Gfx.withAlpha(k.accent, 0.7f));
            else if (over) Gfx.rounded(c, lx, y, lw, 16, 5, 0x33FFFFFF);
            ModConfig.HandCfg hc = k.poses.get(HandPose.CATS[i]);
            boolean used = hc != null && (hc.enabled || hc.swingEnabled);
            c.drawTextWithShadow(tr, HandPose.NAMES[i], lx + 6, y + 4, 0xFFFFFFFF);
            if (used) c.fill(lx + lw - 9, y + 6, lx + lw - 5, y + 10, 0xFF6BE675);
            final int idx = i;
            if (y >= ly - 2 && y + 16 <= ly + lh + 2) hits.add(new Hit(lx, y, lw, 16, () -> {
                sel = idx;
                rebuild();
            }));
        }
        c.disableScissor();

        // tryb i zakładki
        button(c, tr, rx, py + 10, 100, 16, "Ułożenie", !swingMode, mx, my, () -> {
            swingMode = false;
            rebuild();
        });
        button(c, tr, rx + 104, py + 10, 100, 16, "Uderzenie", swingMode, mx, my, () -> {
            swingMode = true;
            rebuild();
        });
        String[] tabs = {"Przesuwanie", "Rozmiar", "Rotacja"};
        for (int i = 0; i < 3; i++) {
            final int t = i;
            button(c, tr, rx + i * 80, py + 32, 76, 16, tabs[i], tab == i, mx, my, () -> {
                tab = t;
                rebuild();
            });
        }
        c.drawTextWithShadow(tr, HandPose.NAMES[sel] + (swingMode ? " - animacja uderzenia" : " - ułożenie w ręce"), rx, py + 56, 0xFFB8BDD0);

        for (int i = 0; i < fields.size(); i++) {
            c.drawTextWithShadow(tr, tr.trimToWidth(fields.get(i).label(), 200), rx, py + 82 + i * 24, 0xFFE6E8EE);
        }

        // przełącznik, reset, podgląd
        ModConfig.HandCfg h = cfg();
        int by = py + ph - 62;
        boolean on = swingMode ? h.swingEnabled : h.enabled;
        button(c, tr, rx, by, 150, 16, (swingMode ? "Własne uderzenie: " : "Własne ułożenie: ") + (on ? "TAK" : "NIE"), on, mx, my, () -> {
            if (swingMode) h.swingEnabled = !h.swingEnabled;
            else h.enabled = !h.enabled;
        });
        if (swingMode) button(c, tr, rx + 156, by, 130, 16, "Podgląd uderzenia", false, mx, my, HandPose::startPreview);
        button(c, tr, rx, by + 22, 150, 16, "Reset tej kategorii", false, mx, my, () -> {
            ModConfig.I.poses.put(HandPose.CATS[sel], new ModConfig.HandCfg());
            rebuild();
        });
        button(c, tr, px + pw - 86, by + 22, 72, 16, "Gotowe", false, mx, my, this::close);
        String held = client.player == null ? "" : HandPose.NAMES[HandPose.indexOf(HandPose.category(client.player.getMainHandStack()))];
        if (!held.isEmpty()) {
            button(c, tr, rx + 156, by + 22, 130, 16, "Wybierz trzymany: " + held, false, mx, my, () -> {
                sel = HandPose.indexOf(HandPose.category(client.player.getMainHandStack()));
                rebuild();
            });
        }
        c.drawTextWithShadow(tr, "Zmiany widać na żywo na itemie z tej kategorii (po prawej).", rx, py + ph - 14, 0xFF8E9AB8);
        super.render(c, mx, my, delta);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        if (button != 0) return false;
        for (Hit h : new ArrayList<>(hits)) {
            if (mx >= h.x && mx < h.x + h.w && my >= h.y && my < h.y + h.h) {
                h.run.run();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double h, double v) {
        if (mx < lx + lw + 4) {
            int max = Math.max(0, HandPose.CATS.length * 17 - lh);
            scroll = MathHelper.clamp(scroll - v * 17, 0, max);
        }
        return true;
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
