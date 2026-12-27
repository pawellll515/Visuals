package pl.pvphud.hud;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import pl.pvphud.ModConfig;
import pl.pvphud.gui.ConfigScreen;
import pl.pvphud.gui.HudEditorScreen;
import pl.pvphud.hud.Cells.Cell;
import pl.pvphud.util.Gfx;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Dodatkowe moduły HUD: koordynaty z kompasem, ping/CPS, keystrokes, cooldowny, combo/dystans, licznik itemów. */
public final class Extras {
    private Extras() {}

    private static final String[] DIR8 = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
    private static final String[] DIR4 = {"N", "E", "S", "W"};

    // Licznik ekwipunku nie musi skanować 37 slotów przy każdej klatce.
    private static boolean counterCacheValid;
    private static PlayerEntity counterCachePlayer;
    private static List<String> counterCacheConfig = List.of();
    private static List<Cell> counterCacheCells = List.of();

    /** Unieważniane raz na tick; render pobiera gotowy snapshot do końca bieżącego ticka. */
    public static void tick() {
        counterCacheValid = false;
    }

    /** Raz na tick: lista cooldownów (skan ekwipunku) budowana jest tutaj, a nie w każdej klatce. */
    public static void tick(MinecraftClient mc) {
        if (ModConfig.I.cooldownHud.enabled) Cooldowns.tick(mc);
    }

    public static void render(DrawContext c, MinecraftClient mc, ModConfig k) {
        TextRenderer tr = mc.textRenderer;
        boolean ed = Hud.editing;
        if (k.coordsHud.enabled) coords(c, mc, tr, k, ed);
        if (k.pingHud.enabled) ping(c, mc, tr, k, ed);
        if (k.keysHud.enabled) keys(c, mc, tr, k);
        if (k.cooldownHud.enabled) cooldowns(c, mc, tr, k, ed);
        if (k.comboHud.enabled) combo(c, tr, k, ed);
        if (k.counterHud.enabled) counter(c, mc, tr, k, ed);
    }

    // ------------------------------------------------------------ pomocnicze

    private static void begin(DrawContext c, String key, ModConfig.Elem e, int w, int h, boolean bg) {
        ModConfig k = ModConfig.I;
        int px = (int) (c.getScaledWindowWidth() * e.x);
        int py = (int) (c.getScaledWindowHeight() * e.y);
        Hud.BOUNDS.put(key, new int[]{px, py, (int) (w * e.scale), (int) (h * e.scale)});
        c.getMatrices().pushMatrix();
        c.getMatrices().translate(px, py);
        c.getMatrices().scale(e.scale, e.scale);
        if (bg) {
            Gfx.rounded(c, 0, 0, w, h, k.targetRadius, k.targetBg);
            Gfx.ring(c, 0, 0, w, h, k.targetRadius, k.targetBorder);
        }
    }

    private static void end(DrawContext c) {
        c.getMatrices().popMatrix();
    }

    // Szerokości stałych napisów (etykiety klawiszy itp.) liczymy raz, nie w każdej klatce.
    private static final java.util.HashMap<String, Integer> WIDTHS = new java.util.HashMap<>();

    private static int width(TextRenderer tr, String s) {
        Integer w = WIDTHS.get(s);
        if (w == null) {
            if (WIDTHS.size() > 256) WIDTHS.clear();
            w = tr.getWidth(s);
            WIDTHS.put(s, w);
        }
        return w;
    }

    private static final String[] SMALL_NUMS = new String[100];

    static {
        for (int i = 0; i < SMALL_NUMS.length; i++) SMALL_NUMS[i] = String.valueOf(i);
    }

    /** Liczba jako napis bez tworzenia nowego obiektu w każdej klatce (CPS rzadko przekracza 99). */
    private static String num(int v) {
        return v >= 0 && v < SMALL_NUMS.length ? SMALL_NUMS[v] : String.valueOf(v);
    }

    private static void centered(DrawContext c, TextRenderer tr, String s, int cx, int y, int color) {
        c.drawText(tr, s, cx - width(tr, s) / 2, y, color, true);
    }

    private static void small(DrawContext c, TextRenderer tr, String s, int cx, int y, int color, float sc) {
        c.getMatrices().pushMatrix();
        c.getMatrices().translate(cx, y);
        c.getMatrices().scale(sc, sc);
        c.drawText(tr, s, -width(tr, s) / 2, 0, color, true);
        c.getMatrices().popMatrix();
    }

    // ------------------------------------------------------------ koordynaty

    private static String direction(float yaw, boolean eight) {
        float a = MathHelper.wrapDegrees(yaw) + 180f;
        a = ((a % 360f) + 360f) % 360f;
        if (eight) return DIR8[(int) Math.floor((a + 22.5f) / 45f) % 8];
        return DIR4[(int) Math.floor((a + 45f) / 90f) % 4];
    }

    /** Zapamiętane napisy i szerokości koordynatów: przeliczane tylko, gdy zmieni się blok, wymiar lub kierunek. */
    private static final class CoordsView {
        boolean valid;
        int x, y, z;
        String dim;
        boolean other, compass8;
        String dir;
        String h1, h2;
        String[] v1 = new String[3], v2 = new String[3];
        int[] w1 = new int[3], w2 = new int[3];
        int labW, c1, c2, tableW, w, h, top;
    }

    private static final CoordsView CV = new CoordsView();
    private static final String[] COORD_LABELS = {"X", "Y", "Z"};

    private static void coords(DrawContext c, MinecraftClient mc, TextRenderer tr, ModConfig k, boolean ed) {
        PlayerEntity p = mc.player;
        String dim = mc.world == null ? "overworld" : mc.world.getRegistryKey().getValue().getPath();
        boolean nether = dim.equals("the_nether");
        boolean end = dim.equals("the_end");
        boolean other = k.coordsShowOther && !end;

        int x = MathHelper.floor(p.getX()), y = MathHelper.floor(p.getY()), z = MathHelper.floor(p.getZ());
        String dir = direction(p.getYaw(), k.compass8);

        CoordsView v = CV;
        if (!v.valid || v.x != x || v.y != y || v.z != z || !dim.equals(v.dim) || v.other != other
                || v.compass8 != k.compass8 || !dir.equals(v.dir)) {
            int ox = nether ? x * 8 : Math.floorDiv(x, 8);
            int oz = nether ? z * 8 : Math.floorDiv(z, 8);
            v.h1 = nether ? "NT" : end ? "END" : "OW";
            v.h2 = nether ? "OW" : "NT";
            v.v1[0] = String.valueOf(x);
            v.v1[1] = String.valueOf(y);
            v.v1[2] = String.valueOf(z);
            v.v2[0] = String.valueOf(ox);
            v.v2[1] = "-";
            v.v2[2] = String.valueOf(oz);

            v.labW = tr.getWidth("X");
            int c1 = Math.max(tr.getWidth(v.h1), 0), c2 = Math.max(tr.getWidth(v.h2), 0);
            for (int i = 0; i < 3; i++) {
                v.w1[i] = tr.getWidth(v.v1[i]);
                v.w2[i] = tr.getWidth(v.v2[i]);
                c1 = Math.max(c1, v.w1[i]);
                c2 = Math.max(c2, v.w2[i]);
            }
            v.c1 = c1;
            v.c2 = c2;
            v.tableW = v.labW + 6 + c1 + (other ? 10 + c2 : 0);
            int dirH = 18;
            int tableH = 10 + 3 * 11;
            int side = Math.max(v.tableW, 40) + 16;
            int h = dirH + 4 + tableH + 8;
            side = Math.max(side, h);          // równy kwadrat
            v.w = side;
            v.h = side;
            v.top = (side - (dirH + 4 + tableH)) / 2;

            v.x = x;
            v.y = y;
            v.z = z;
            v.dim = dim;
            v.other = other;
            v.compass8 = k.compass8;
            v.dir = dir;
            v.valid = true;
        }

        int w = v.w, h = v.h;
        int dirH = 18;
        int labW = v.labW, c1 = v.c1, c2 = v.c2;
        begin(c, "coords", k.coordsHud, w, h, k.coordsHud.bg);
        int top = v.top;
        c.getMatrices().pushMatrix();
        c.getMatrices().translate(w / 2f, top);
        c.getMatrices().scale(1.6f, 1.6f);
        c.drawText(tr, dir, -width(tr, dir) / 2, 0, k.accent, true);
        c.getMatrices().popMatrix();

        int ty = top + dirH + 4;
        int startX = (w - v.tableW) / 2;
        int col1 = startX + labW + 6;
        int col2 = col1 + c1 + 10;
        c.drawText(tr, v.h1, col1 + c1 - width(tr, v.h1), ty, 0xFF9AA0B5, true);
        if (other) c.drawText(tr, v.h2, col2 + c2 - width(tr, v.h2), ty, 0xFF9AA0B5, true);
        for (int i = 0; i < 3; i++) {
            int ry = ty + 10 + i * 11;
            c.drawText(tr, COORD_LABELS[i], startX, ry, k.accent, true);
            c.drawText(tr, v.v1[i], col1 + c1 - v.w1[i], ry, k.targetText, true);
            if (other) c.drawText(tr, v.v2[i], col2 + c2 - v.w2[i], ry, 0xFFB8BDD0, true);
        }
        end(c);
    }

    // ------------------------------------------------------------ ping + CPS

    // Napisy ping/CPS budujemy tylko po zmianie wartości (nie w każdej klatce).
    private static int pingKey = Integer.MIN_VALUE;
    private static String pingStr = "";
    private static int pingW;
    private static int cpsL = -1, cpsR = -1;
    private static boolean cpsRightCached;
    private static String cpsStr = "";
    private static int cpsW;

    private static void ping(DrawContext c, MinecraftClient mc, TextRenderer tr, ModConfig k, boolean ed) {
        String l0 = null, l1 = null;
        int w0 = 0, w1 = 0, col0 = 0, col1 = 0;
        int n = 0;
        if (k.pingShow) {
            // W singleplayerze nie ma połączenia z serwerem, więc pokazujemy 0 ms.
            // W multiplayerze używamy latency własnego wpisu gracza, czyli tej samej
            // wartości, którą vanilla wykorzystuje na liście TAB.
            int ms = -1;
            if (mc.isInSingleplayer()) {
                ms = 0;
            } else if (mc.getNetworkHandler() != null && mc.player != null) {
                PlayerListEntry pe = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
                if (pe != null) ms = Math.max(0, pe.getLatency());
            }
            if (ms < 0 && ed) ms = 42;
            if (ms != pingKey) {
                pingKey = ms;
                pingStr = ms < 0 ? "Ping -" : "Ping " + ms + " ms";
                pingW = tr.getWidth(pingStr);
            }
            l0 = pingStr;
            w0 = pingW;
            col0 = ms < 0 ? 0xFF9AA0B5 : ms < 80 ? 0xFF6BE675 : ms < 150 ? 0xFFFFD166 : 0xFFFF5C5C;
            n = 1;
        }
        if (k.cpsShow) {
            int l = ClickStats.left(), r = ClickStats.right();
            if (l != cpsL || r != cpsR || k.cpsRight != cpsRightCached) {
                cpsL = l;
                cpsR = r;
                cpsRightCached = k.cpsRight;
                cpsStr = k.cpsRight ? "CPS " + l + " | " + r : "CPS " + l;
                cpsW = tr.getWidth(cpsStr);
            }
            if (n == 0) {
                l0 = cpsStr;
                w0 = cpsW;
                col0 = k.targetText;
            } else {
                l1 = cpsStr;
                w1 = cpsW;
                col1 = k.targetText;
            }
            n++;
        }
        if (n == 0) return;
        int w = Math.max(w0, w1) + 12;
        int h = n * 11 + 7;
        begin(c, "ping", k.pingHud, w, h, k.pingHud.bg);
        c.drawText(tr, l0, 6, 4, col0, true);
        if (l1 != null) c.drawText(tr, l1, 6, 4 + 11, col1, true);
        end(c);
    }

    // ------------------------------------------------------------ keystrokes

    /** Tło klawisza (prostokąty). Teksty rysujemy osobno, w drugim przebiegu: mniej przełączeń rodzaju rysowania. */
    private static void keyBg(DrawContext c, ModConfig k, int x, int y, int w, int h, boolean down) {
        boolean bg = k.keysHud.bg;
        if (down) Gfx.gradient(c, x, y, w, h, 6, Gfx.mix(0xFF000000 | k.accent, 0xFF4620E0, 0.35f), Gfx.mix(0xFF000000 | k.accent, 0xFFFFFFFF, 0.14f));
        else if (bg) Gfx.rounded(c, x, y, w, h, 6, k.targetBg);
        if (down || bg) Gfx.ring(c, x, y, w, h, 6, down ? 0x60FFFFFF : k.targetBorder);
    }

    private static void keyLabel(DrawContext c, TextRenderer tr, int x, int y, int w, int h, String label, String sub) {
        if (sub == null) {
            centered(c, tr, label, x + w / 2, y + (h - 8) / 2, 0xFFFFFFFF);
        } else {
            centered(c, tr, label, x + w / 2, y + 3, 0xFFFFFFFF);
            small(c, tr, sub, x + w / 2, y + 14, 0xFFD0D4E4, 0.75f);
        }
    }

    private static void keys(DrawContext c, MinecraftClient mc, TextRenderer tr, ModConfig k) {
        var o = mc.options;
        int s = 20, g = 2;
        int w = s * 3 + g * 2;
        int h = s * 2 + g;
        boolean mouse = k.keysShowMouse, space = k.keysShowSpace;
        if (mouse) h += g + 24;
        if (space) h += g + 10;

        // Stan klawiszy czytamy raz na klatkę (to zwykłe odczyty pól, a nie to było drogie) i trzymamy w zmiennych.
        boolean fw = o.forwardKey.isPressed(), lf = o.leftKey.isPressed(), bk = o.backKey.isPressed(),
                rt = o.rightKey.isPressed();
        boolean ldown = ClickStats.leftDown(), rdown = ClickStats.rightDown();
        boolean jump = space && o.jumpKey.isPressed();
        int bw = (w - g) / 2;
        int y2 = 2 * s + 2 * g;
        int ySpace = y2 + (mouse ? 24 + g : 0);

        begin(c, "keys", k.keysHud, w, h, false);
        // przebieg 1: tła klawiszy
        keyBg(c, k, s + g, 0, s, s, fw);
        keyBg(c, k, 0, s + g, s, s, lf);
        keyBg(c, k, s + g, s + g, s, s, bk);
        keyBg(c, k, 2 * (s + g), s + g, s, s, rt);
        if (mouse) {
            keyBg(c, k, 0, y2, bw, 24, ldown);
            keyBg(c, k, bw + g, y2, w - bw - g, 24, rdown);
        }
        if (space) {
            keyBg(c, k, 0, ySpace, w, 10, jump);
            Gfx.rounded(c, w / 2 - 10, ySpace + 4, 20, 2, 1, 0xFFFFFFFF);
        }
        // przebieg 2: etykiety
        keyLabel(c, tr, s + g, 0, s, s, "W", null);
        keyLabel(c, tr, 0, s + g, s, s, "A", null);
        keyLabel(c, tr, s + g, s + g, s, s, "S", null);
        keyLabel(c, tr, 2 * (s + g), s + g, s, s, "D", null);
        if (mouse) {
            keyLabel(c, tr, 0, y2, bw, 24, "LMB", num(ClickStats.left()));
            keyLabel(c, tr, bw + g, y2, w - bw - g, 24, "RMB", num(ClickStats.right()));
        }
        end(c);
    }

    // ------------------------------------------------------------ cooldowny

    private static void cooldowns(DrawContext c, MinecraftClient mc, TextRenderer tr, ModConfig k, boolean ed) {
        List<Cooldowns.Entry> list = Cooldowns.frame(mc);
        if (list.isEmpty() && ed) list = Cooldowns.sample();
        if (list.isEmpty()) return;
        int n = list.size() > k.cooldownMax ? Math.max(1, k.cooldownMax) : list.size();
        int cw = 150, chh = 28, gap = 3;
        boolean vert = k.cooldownHud.vertical;
        int w = vert ? cw : n * cw + (n - 1) * gap;
        int h = vert ? n * chh + (n - 1) * gap : chh;
        begin(c, "cooldowns", k.cooldownHud, w, h, false);

        // przebieg 1: wszystkie prostokąty (tła kart i paski postępu)
        for (int i = 0; i < n; i++) {
            Cooldowns.Entry e = list.get(i);
            int x = vert ? 0 : i * (cw + gap);
            int y = vert ? i * (chh + gap) : 0;
            if (k.cooldownHud.bg) {
                Gfx.rounded(c, x, y, cw, chh, k.targetRadius, k.targetBg);
                Gfx.ring(c, x, y, cw, chh, k.targetRadius, k.targetBorder);
            }
            int bx = x + 26, bw = cw - 32, by = y + chh - 6;
            Gfx.rounded(c, bx, by, bw, 3, 1, 0x30FFFFFF);
            int fw = Math.max(2, (int) (bw * MathHelper.clamp(e.progress, 0f, 1f)));
            Gfx.rounded(c, bx, by, fw, 3, 1, k.accent);
        }
        // przebieg 2: ikony itemów
        for (int i = 0; i < n; i++) {
            int x = vert ? 0 : i * (cw + gap);
            int y = vert ? i * (chh + gap) : 0;
            c.drawItem(list.get(i).stack, x + 5, y + 6);
        }
        // przebieg 3: teksty
        for (int i = 0; i < n; i++) {
            Cooldowns.Entry e = list.get(i);
            int x = vert ? 0 : i * (cw + gap);
            int y = vert ? i * (chh + gap) : 0;
            String t = e.timeText();
            int tw = width(tr, t);
            int avail = cw - 26 - tw - 12;
            String name = e.name;
            float ns = 0.85f;
            int nw = e.nameWidth(tr);
            float over = nw * ns - avail;   // ile nazwa wystaje poza kartę
            float shift = 0f;
            if (over > 0) {
                // przewijanie tam i z powrotem: pauza, w lewo, pauza, w prawo
                float dur = Math.max(1200f, over * 45f);
                float ph = (System.currentTimeMillis() % (long) (dur * 2 + 1600)) ;
                if (ph < 400) shift = 0;
                else if (ph < 400 + dur) shift = over * (ph - 400) / dur;
                else if (ph < 800 + dur) shift = over;
                else shift = over * (1f - (ph - 800 - dur) / dur);
                shift = Math.max(0f, Math.min(over, shift));
            }
            // przycinanie (scissor) opróżnia bufor rysowania, więc włączamy je tylko, gdy nazwa faktycznie się nie mieści
            if (over > 0) c.enableScissor(x + 26, y, x + 26 + avail, y + 16);
            c.getMatrices().pushMatrix();
            c.getMatrices().translate(x + 26 - shift, y + 6);
            c.getMatrices().scale(ns, ns);
            c.drawText(tr, name, 0, 0, k.targetText, true);
            c.getMatrices().popMatrix();
            if (over > 0) c.disableScissor();
            c.drawText(tr, t, x + cw - 6 - tw, y + 5, k.accent, true);
            String sub = (e.sub == null || (!k.cooldownCmd && e.sub.contains("·"))) ? "" : e.sub;
            if (!sub.isEmpty()) {
                c.getMatrices().pushMatrix();
                c.getMatrices().translate(x + 26, y + 15);
                c.getMatrices().scale(0.75f, 0.75f);
                c.drawText(tr, e.subTrimmed(tr, 130), 0, 0, 0xFF9AA0B5, true);
                c.getMatrices().popMatrix();
            }
        }
        end(c);
    }

    // ------------------------------------------------------------ combo / dystans

    // Napisy combo i dystansu budujemy tylko po zmianie wartości.
    private static int distKey = Integer.MIN_VALUE;
    private static String distStr = "";
    private static int distW;
    private static int comboKey = Integer.MIN_VALUE;
    private static String comboStr = "";
    private static int comboW;

    private static void combo(DrawContext c, TextRenderer tr, ModConfig k, boolean ed) {
        long now = System.currentTimeMillis();
        boolean showDist = k.comboShowDist && (ed || now - Combat.lastDistMs < (long) (k.distShowTime * 1000f));
        boolean showCombo = k.comboShowCombo && (ed || Combat.combo > 0);
        if (!showDist && !showCombo) return;
        float dist = ed && Combat.lastDistMs == 0 ? 3.12f : Combat.lastDist;
        int combo = ed && Combat.combo == 0 ? 4 : Combat.combo;
        if (showDist) {
            int dk = Math.round(dist * 100f);
            if (dk != distKey) {
                distKey = dk;
                distStr = String.format(Locale.ROOT, "Dystans %.2f m", dist);
                distW = tr.getWidth(distStr);
            }
        }
        if (showCombo && combo != comboKey) {
            comboKey = combo;
            comboStr = "x" + combo;
            comboW = tr.getWidth(comboStr);
        }
        int wa = showDist ? distW + 14 : 0;
        int wb = showCombo ? comboW + 14 : 0;
        int gap = showDist && showCombo ? 4 : 0;
        int w = wa + gap + wb, h = 17;
        begin(c, "combo", k.comboHud, w, h, false);
        // przebieg 1: tła, przebieg 2: teksty
        if (k.comboHud.bg) {
            int x = 0;
            if (showDist) {
                Gfx.rounded(c, x, 0, wa, h, k.targetRadius, k.targetBg);
                Gfx.ring(c, x, 0, wa, h, k.targetRadius, k.targetBorder);
                x += wa + gap;
            }
            if (showCombo) {
                Gfx.rounded(c, x, 0, wb, h, k.targetRadius, k.targetBg);
                Gfx.ring(c, x, 0, wb, h, k.targetRadius, Gfx.withAlpha(k.accent, 0.8f));
            }
        }
        int x = 0;
        if (showDist) {
            c.drawText(tr, distStr, x + 7, 5, k.targetText, true);
            x += wa + gap;
        }
        if (showCombo) c.drawText(tr, comboStr, x + 7, 5, k.accent, true);
        end(c);
    }

    // ------------------------------------------------------------ licznik itemów

    private static int countStack(ItemStack s, Item item, String cat) {
        if (!s.isOf(item)) return 0;
        if (cat != null && !cat.equals(Potions.category(s))) return 0;
        return s.getCount();
    }

    private static void counter(DrawContext c, MinecraftClient mc, TextRenderer tr, ModConfig k, boolean ed) {
        PlayerEntity p = mc.player;
        if (!counterCacheValid || counterCachePlayer != p || !counterCacheConfig.equals(k.counterItems)) {
            List<Cell> refreshed = new ArrayList<>();
            for (String entry : k.counterItems) {
                String id = entry;
                String cat = null;
                int bar = entry.indexOf('|');
                if (bar >= 0) {
                    id = entry.substring(0, bar);
                    cat = entry.substring(bar + 1);
                }
                Identifier ident = Identifier.tryParse(id);
                if (ident == null || !Registries.ITEM.containsId(ident)) continue;
                Item item = Registries.ITEM.get(ident);
                int count = 0;
                for (int i = 0; i < 36; i++) count += countStack(p.getInventory().getStack(i), item, cat);
                count += countStack(p.getInventory().getStack(40), item, cat);
                refreshed.add(Cell.item(Potions.stackFor(item, cat), String.valueOf(count)));
            }
            counterCacheCells = refreshed;
            counterCachePlayer = p;
            counterCacheConfig = new ArrayList<>(k.counterItems);
            counterCacheValid = true;
        }
        List<Cell> cells = counterCacheCells;
        if (cells.isEmpty()) return;
        boolean vert = k.counterHud.vertical;
        int ch = Cells.cellH(true);
        int n = cells.size();
        int cw = Cells.cellW(tr, cells, 1);
        int w = (vert ? cw : n * cw) + 8;
        int h = (vert ? n * ch : ch) + 8;
        begin(c, "counter", k.counterHud, w, h, k.counterHud.bg);
        Cells.drawGrid(c, tr, cells, 4, 4, vert, cw, ch, 1, k.targetText);
        end(c);
    }
}
