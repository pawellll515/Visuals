package pl.pvphud.gui;

import net.minecraft.client.MinecraftClient;
import pl.pvphud.Profiles;
import pl.pvphud.ServerProfiles;
import pl.pvphud.util.Gfx;

import java.util.List;

/** Przycisk profilu w lewym dolnym rogu i rozwijana nad nim lista profili. */
final class ProfilePopup {
    static final int CHIP_W = 145, CHIP_H = 36;
    private static final int W = 196, ROW = 22, MAX_ROWS = 6;

    boolean open;
    private final Runnable changed;     // po zmianie profilu menu buduje ustawienia od nowa
    private List<String> names = List.of();
    private int scroll;
    private String menuFor;             // profil z rozwiniętymi akcjami (⋯)
    private String renaming;            // nazwa zmieniana; "" = tworzenie nowego
    private final StringBuilder input = new StringBuilder();
    private String status = "";
    private long deleteArmed;

    ProfilePopup(Runnable changed) {
        this.changed = changed;
    }

    void toggle() {
        open = !open;
        menuFor = null;
        renaming = null;
        status = "";
        deleteArmed = 0;
        if (open) refresh();
    }

    void close() {
        open = false;
        renaming = null;
    }

    boolean typing() {
        return open && renaming != null;
    }

    private void refresh() {
        names = Profiles.list();
        scroll = Math.max(0, Math.min(scroll, names.size() - MAX_ROWS));
    }

    private int rows() {
        return Math.min(MAX_ROWS, names.size());
    }

    private int height() {
        return 30 + rows() * ROW + (menuFor != null ? 22 : 0) + (renaming != null ? 26 : 0) + 52 + (status.isEmpty() ? 0 : 13);
    }

    // ------------------------------------------------------------ rysowanie

    void drawChip(Ui u, int x, int y, int mx, int my) {
        float hv = u.anim("chip", open || Ui.in(mx, my, x, y, CHIP_W, CHIP_H) ? 1f : 0f);
        u.glass(x, y, CHIP_W, CHIP_H, 10);
        u.ring(x, y, CHIP_W, CHIP_H, 10, Gfx.withAlpha(Ui.accent(), hv));
        u.rect(x + 8, y + 7, 21, 21, 11, Gfx.withAlpha(Ui.accent(), 0.28f));
        u.icon("user", x + 13, y + 12, 11, 0xFFD5C8FF);
        u.text(Ui.Font.BOLD, u.trim(Ui.Font.BOLD, "Profil: " + Profiles.current(), CHIP_W - 52), x + 35, y + 13, Ui.TEXT);
        u.text(Ui.Font.SMALL, ServerProfiles.overridden() ? "Profil tego serwera" : "Kliknij, aby zmienić", x + 35, y + 24, Ui.MUTED);
        u.icon("up", x + CHIP_W - 16, y + 14, 9, Ui.MUTED);
    }

    /** bottom = dolna krawędź okienka. */
    void draw(Ui u, int x, int bottom, int mx, int my) {
        float t = u.anim("popup", open ? 1f : 0f);
        if (t < 0.02f) return;
        int h = height(), y = bottom - h;
        u.alpha = t;
        u.c.getMatrices().pushMatrix();
        u.c.getMatrices().translate(0f, (1f - Ui.easeOut(t)) * 14f);
        u.glass(x, y, W, h, 12);
        u.text(Ui.Font.NAME, "Profile", x + 12, y + 15, Ui.TEXT);
        u.textRight(Ui.Font.SMALL, "zapisują się same", x + W - 12, y + 15, Ui.MUTED);

        int cy = y + 28;
        for (int i = scroll; i < scroll + rows() && i < names.size(); i++) {
            String n = names.get(i);
            boolean cur = n.equals(Profiles.current());
            boolean hov = Ui.in(mx, my, x + 6, cy, W - 12, ROW - 2);
            float hv = u.anim("pr:" + n, hov ? 1f : 0f);
            u.rect(x + 6, cy, W - 12, ROW - 2, 7, cur ? Gfx.withAlpha(Ui.accent(), 0.25f) : Gfx.withAlpha(0x22FFFFFF, hv));
            if (cur) u.icon("check", x + 11, cy + 5, 10, 0xFFD5C8FF);
            u.text(Ui.Font.UI, u.trim(Ui.Font.UI, n, W - 62), x + 26, cy + 10, Ui.TEXT);
            u.icon("dots", x + W - 24, cy + 4, 12, n.equals(menuFor) ? Ui.TEXT : Ui.MUTED);
            cy += ROW;
            if (n.equals(menuFor)) {
                String addr = ServerProfiles.address(MinecraftClient.getInstance());
                boolean bound = addr != null && n.equals(ServerProfiles.get(addr));
                String[] labs = {"Zmień nazwę", bound ? "Odepnij" : "Dla serwera", "Do schowka"};
                for (int j = 0; j < 3; j++) {
                    int bx = x + 8 + j * 61;
                    u.button("pa" + j, bx, cy + 1, 58, 17, "", Ui.in(mx, my, bx, cy + 1, 58, 17), false);
                    u.textCentered(Ui.Font.SMALL, labs[j], bx + 29, cy + 9.5f, Ui.TEXT);
                }
                cy += 22;
            }
        }
        if (renaming != null) {
            u.rect(x + 8, cy + 2, W - 16, 19, 7, Ui.FIELD);
            u.ring(x + 8, cy + 2, W - 16, 19, 7, Ui.accent());
            String shown = input + (System.currentTimeMillis() / 500 % 2 == 0 ? "|" : "");
            u.text(Ui.Font.UI, input.length() == 0 ? "Wpisz nazwę i naciśnij Enter" : shown, x + 14, cy + 11.5f,
                    input.length() == 0 ? Ui.MUTED : Ui.TEXT);
            cy += 26;
        }
        String[] labs = {"+ Nowy", "Kopiuj", System.currentTimeMillis() < deleteArmed ? "Na pewno?" : "Usuń"};
        for (int j = 0; j < 3; j++) {
            int bx = x + 8 + j * 61;
            u.button("pb" + j, bx, cy + 4, 58, 19, labs[j], Ui.in(mx, my, bx, cy + 4, 58, 19), j == 0);
        }
        u.button("pimp", x + 8, cy + 27, W - 16, 19, "Importuj ze schowka", Ui.in(mx, my, x + 8, cy + 27, W - 16, 19), false);
        if (!status.isEmpty()) u.text(Ui.Font.SMALL, u.trim(Ui.Font.SMALL, status, W - 16), x + 10, cy + 55, Ui.MUTED);
        u.c.getMatrices().popMatrix();
        u.alpha = 1f;
    }

    // ------------------------------------------------------------ wejście

    /** @return true, gdy kliknięcie było w okienku. */
    boolean click(int x, int bottom, double mx, double my) {
        int h = height(), y = bottom - h;
        if (!Ui.in(mx, my, x, y, W, h)) return false;
        status = "";
        MinecraftClient mc = MinecraftClient.getInstance();
        int cy = y + 28;
        for (int i = scroll; i < scroll + rows() && i < names.size(); i++) {
            String n = names.get(i);
            if (Ui.in(mx, my, x + 6, cy, W - 12, ROW - 2)) {
                if (mx >= x + W - 30) {
                    menuFor = n.equals(menuFor) ? null : n;
                } else if (!n.equals(Profiles.current())) {
                    if (Profiles.use(n)) changed.run();
                    else status = "Profil jest uszkodzony.";
                }
                return true;
            }
            cy += ROW;
            if (n.equals(menuFor)) {
                for (int j = 0; j < 3; j++) {
                    if (!Ui.in(mx, my, x + 8 + j * 61, cy + 1, 58, 17)) continue;
                    if (j == 0) {
                        renaming = n;
                        input.setLength(0);
                        input.append(n);
                    } else if (j == 1) {
                        String addr = ServerProfiles.address(mc);
                        if (addr == null) status = "Najpierw wejdź na serwer.";
                        else if (n.equals(ServerProfiles.get(addr))) {
                            ServerProfiles.unbind(addr);
                            status = "Odpięto od " + addr;
                        } else {
                            ServerProfiles.bind(addr, n);
                            status = "Będzie wczytywany na " + addr;
                        }
                    } else {
                        var cfg = Profiles.read(n);
                        if (cfg != null) {
                            mc.keyboard.setClipboard(pl.pvphud.ModConfig.toJson(cfg));
                            status = "Skopiowano do schowka.";
                        }
                    }
                    return true;
                }
                cy += 22;
            }
        }
        if (renaming != null) cy += 26;
        if (Ui.in(mx, my, x + 8, cy + 4, 58, 19)) {
            renaming = "";
            input.setLength(0);
            menuFor = null;
        } else if (Ui.in(mx, my, x + 69, cy + 4, 58, 19)) {
            status = "Utworzono: " + Profiles.create(Profiles.current() + " kopia");
            refresh();
            changed.run();
        } else if (Ui.in(mx, my, x + 130, cy + 4, 58, 19)) {
            if (names.size() <= 1) status = "To jedyny profil.";
            else if (System.currentTimeMillis() < deleteArmed) {
                String n = Profiles.current();
                if (Profiles.delete(n)) status = "Usunięto: " + n;
                deleteArmed = 0;
                menuFor = null;
                refresh();
                changed.run();
            } else {
                deleteArmed = System.currentTimeMillis() + 3000;
            }
        } else if (Ui.in(mx, my, x + 8, cy + 27, W - 16, 19)) {
            String n = Profiles.importJson(mc.keyboard.getClipboard(), "Import");
            status = n == null ? "W schowku nie ma profilu." : "Zaimportowano: " + n;
            refresh();
        }
        return true;
    }

    void scroll(double v) {
        scroll = Math.max(0, Math.min(scroll - (int) Math.signum(v), names.size() - MAX_ROWS));
        menuFor = null;
    }

    void type(String s) {
        if (input.length() < 32) input.append(s);
    }

    void backspace() {
        if (input.length() > 0) input.setLength(input.length() - 1);
    }

    void cancel() {
        renaming = null;
    }

    void submit() {
        if (renaming == null) return;
        String name = input.toString().trim();
        if (renaming.isEmpty()) {
            status = "Utworzono: " + Profiles.create(name.isEmpty() ? "Profil" : name);
        } else if (!name.isEmpty()) {
            Profiles.rename(renaming, name);
        }
        renaming = null;
        menuFor = null;
        refresh();
        changed.run();
    }
}
