package pl.pvphud.gui;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import pl.pvphud.ModConfig;
import pl.pvphud.ServerProfiles;
import pl.pvphud.util.Gfx;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Stream;

/**
 * Profile: zapisujesz CAŁE ustawienia moda (HUD, efekty, celownik, ręce, kolory) pod nazwą, wczytujesz,
 * kopiujesz (duplikat) albo wysyłasz do schowka i importujesz od kogoś innego.
 */
public class ProfileScreen extends Screen {

    private record Hit(int x, int y, int w, int h, Runnable run) {}

    private final Screen parent;
    private TextFieldWidget name;
    private final List<String> profiles = new ArrayList<>();
    private final List<Hit> hits = new ArrayList<>();
    private double scroll;
    private String status = "";
    private int px, py, pw, ph, lx, ly, lw, lh;

    public ProfileScreen(Screen parent) {
        super(Text.literal("Profile"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        pw = Math.min(width - 30, 420);
        ph = Math.min(height - 30, 290);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        name = new TextFieldWidget(textRenderer, px + 12, py + 28, pw - 24, 16, Text.literal("Nazwa"));
        name.setPlaceholder(Text.literal("Nazwa profilu..."));
        name.setMaxLength(32);
        addDrawableChild(name);
        lx = px + 12;
        ly = py + 72;
        lw = pw - 24;
        lh = ph - 72 - 36;
        refresh();
    }

    private static Path file(String n) {
        return ModConfig.profilesDir().resolve(n + ".json");
    }

    private static String clean(String raw) {
        String s = raw.replaceAll("[^\\p{L}\\p{N} _-]", "").trim();
        return s.isEmpty() ? "Profil" : s;
    }

    private void refresh() {
        profiles.clear();
        try (Stream<Path> st = Files.list(ModConfig.profilesDir())) {
            st.map(p -> p.getFileName().toString())
                    .filter(n -> n.endsWith(".json"))
                    .map(n -> n.substring(0, n.length() - 5))
                    .forEach(profiles::add);
        } catch (IOException ignored) {
        }
        Collections.sort(profiles, String.CASE_INSENSITIVE_ORDER);
    }

    private void saveAs(String raw, ModConfig cfg) {
        String n = clean(raw);
        try {
            Files.writeString(file(n), ModConfig.toJson(cfg));
            status = "Zapisano profil: " + n;
        } catch (IOException e) {
            status = "Nie udało się zapisać profilu.";
        }
        refresh();
    }

    private void load(String n) {
        try {
            ModConfig c = ModConfig.fromJson(Files.readString(file(n)));
            if (c == null) {
                status = "Profil jest uszkodzony.";
                return;
            }
            ModConfig.I = c;
            ModConfig.save();
            client.setScreen(new ConfigScreen(null));
        } catch (IOException e) {
            status = "Nie udało się wczytać profilu.";
        }
    }

    private void copy(String n) {
        String base = n + " kopia", t = base;
        int i = 2;
        while (Files.exists(file(t))) t = base + " " + i++;
        try {
            Files.copy(file(n), file(t));
            status = "Skopiowano jako: " + t;
        } catch (IOException e) {
            status = "Nie udało się skopiować.";
        }
        refresh();
    }

    private void export(String n) {
        try {
            client.keyboard.setClipboard(Files.readString(file(n)));
            status = "Profil \"" + n + "\" w schowku. Wklej go komuś i użyj \"Importuj\".";
        } catch (IOException e) {
            status = "Nie udało się odczytać profilu.";
        }
    }

    private void delete(String n) {
        try {
            Files.deleteIfExists(file(n));
            status = "Usunięto: " + n;
        } catch (IOException e) {
            status = "Nie udało się usunąć.";
        }
        refresh();
    }

    private void importClipboard() {
        String text = client.keyboard.getClipboard();
        ModConfig c = text != null && text.trim().startsWith("{") ? ModConfig.fromJson(text) : null;
        if (c == null) {
            status = "W schowku nie ma poprawnego profilu.";
            return;
        }
        String n = name.getText().isBlank() ? "Import" : name.getText();
        String cl = clean(n), t = cl;
        int i = 2;
        while (Files.exists(file(t))) t = cl + " " + i++;
        saveAs(t, c);
        status = "Zaimportowano jako: " + t;
    }

    @Override
    public void renderBackground(DrawContext c, int mx, int my, float d) {
        c.fill(0, 0, width, height, 0x77000000);
    }

    private void button(DrawContext c, TextRenderer tr, int x, int y, int w, int h, String label, int mx, int my, Runnable run, boolean clip) {
        boolean visible = !clip || (y >= ly && y + h <= ly + lh);
        if (!visible) return;
        ModConfig k = ModConfig.I;
        boolean over = mx >= x && mx < x + w && my >= y && my < y + h;
        Gfx.rounded(c, x, y, w, h, 5, over ? k.accent : Gfx.withAlpha(k.accent, 0.6f));
        c.drawCenteredTextWithShadow(tr, label, x + w / 2, y + (h - 8) / 2 + 1, 0xFFFFFFFF);
        hits.add(new Hit(x, y, w, h, run));
    }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        ModConfig k = ModConfig.I;
        TextRenderer tr = textRenderer;
        hits.clear();
        renderBackground(c, mx, my, delta);
        Gfx.rounded(c, px, py, pw, ph, k.menuRadius, Gfx.withAlpha(k.menuColor, Math.max(0.88f, k.menuOpacity)));
        Gfx.ring(c, px, py, pw, ph, k.menuRadius, Gfx.withAlpha(k.accent, 0.8f));
        c.drawTextWithShadow(tr, "Profile ustawień", px + 14, py + 10, k.accent);

        int bw = (lw - 8) / 3;
        int by = py + 50;
        button(c, tr, lx, by, bw, 16, "Zapisz bieżące", mx, my, () -> saveAs(name.getText(), ModConfig.I), false);
        button(c, tr, lx + bw + 4, by, bw, 16, "Importuj ze schowka", mx, my, this::importClipboard, false);
        button(c, tr, lx + 2 * (bw + 4), by, bw, 16, "Bieżące do schowka", mx, my, () -> {
            client.keyboard.setClipboard(ModConfig.toJson(ModConfig.I));
            status = "Bieżące ustawienia skopiowane do schowka.";
        }, false);

        c.enableScissor(lx, ly, lx + lw, ly + lh);
        int rowH = 22;
        int off = (int) scroll;
        for (int i = 0; i < profiles.size(); i++) {
            String n = profiles.get(i);
            int y = ly + i * rowH - off;
            if (y + rowH < ly || y > ly + lh) continue;
            String addr = ServerProfiles.address(client);
            boolean bound = addr != null && n.equals(ServerProfiles.get(addr));
            Gfx.rounded(c, lx, y + 1, lw, rowH - 2, 6, 0x30FFFFFF);
            c.drawTextWithShadow(tr, tr.trimToWidth(n + (bound ? "  [serwer]" : ""), lw - 285), lx + 8, y + 7, 0xFFFFFFFF);
            int x = lx + lw - 4;
            int[] ws = {38, 56, 46, 56, 62};
            String[] labs = {"Usuń", "Schowek", "Kopiuj", "Wczytaj", bound ? "Odepnij" : "Serwer"};
            Runnable[] runs = {() -> delete(n), () -> export(n), () -> copy(n), () -> load(n), () -> {
                if (addr == null) {
                    status = "Wejdź na serwer, żeby przypisać do niego profil.";
                } else if (bound) {
                    ServerProfiles.unbind(addr);
                    status = "Odpięto profil od serwera " + addr;
                } else {
                    ServerProfiles.bind(addr, n);
                    status = "Profil \"" + n + "\" będzie wczytywany na " + addr;
                }
            }};
            for (int j = 0; j < 5; j++) {
                x -= ws[j];
                button(c, tr, x, y + 3, ws[j], 16, labs[j], mx, my, runs[j], true);
                x -= 3;
            }
        }
        c.disableScissor();
        if (profiles.isEmpty()) c.drawTextWithShadow(tr, "Brak profili. Wpisz nazwę i kliknij \"Zapisz bieżące\".", lx + 4, ly + 6, 0xFF8E9AB8);

        c.drawTextWithShadow(tr, tr.trimToWidth(status, pw - 120), px + 14, py + ph - 24, 0xFF9AA0B5);
        button(c, tr, px + pw - 86, py + ph - 26, 72, 16, "Wróć", mx, my, this::close, false);
        super.render(c, mx, my, delta);
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubled) {
        double mx = click.x(), my = click.y();
        int button = click.button();
        if (super.mouseClicked(click, doubled)) return true;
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
        int max = Math.max(0, profiles.size() * 22 - lh);
        scroll = MathHelper.clamp(scroll - v * 22, 0, max);
        return true;
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }
}
