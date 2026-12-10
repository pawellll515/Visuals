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

    private static void centered(DrawContext c, TextRenderer tr, String s, int cx, int y, int color) {
        c.drawText(tr, s, cx - tr.getWidth(s) / 2, y, color, true);
    }

    private static void small(DrawContext c, TextRenderer tr, String s, int cx, int y, int color, float sc) {
        c.getMatrices().pushMatrix();
        c.getMatrices().translate(cx, y);
        c.getMatrices().scale(sc, sc);
        c.drawText(tr, s, -tr.getWidth(s) / 2, 0, color, true);
        c.getMatrices().popMatrix();
    }

    // ------------------------------------------------------------ koordynaty

    private static String direction(float yaw, boolean eight) {
        float a = MathHelper.wrapDegrees(yaw) + 180f;
        a = ((a % 360f) + 360f) % 360f;
        if (eight) return DIR8[(int) Math.floor((a + 22.5f) / 45f) % 8];
        return DIR4[(int) Math.floor((a + 45f) / 90f) % 4];
    }

    private static void coords(DrawContext c, MinecraftClient mc, TextRenderer tr, ModConfig k, boolean ed) {
        PlayerEntity p = mc.player;
        String dim = mc.world == null ? "overworld" : mc.world.getRegistryKey().getValue().getPath();
        boolean nether = dim.equals("the_nether");
        boolean end = dim.equals("the_end");
        boolean other = k.coordsShowOther && !end;

        int x = MathHelper.floor(p.getX()), y = MathHelper.floor(p.getY()), z = MathHelper.floor(p.getZ());
        int ox = nether ? x * 8 : Math.floorDiv(x, 8);
        int oz = nether ? z * 8 : Math.floorDiv(z, 8);
        String h1 = nether ? "NT" : end ? "END" : "OW";
        String h2 = nether ? "OW" : "NT";

        String[] lab = {"X", "Y", "Z"};
        String[] v1 = {String.valueOf(x), String.valueOf(y), String.valueOf(z)};
        String[] v2 = {String.valueOf(ox), "-", String.valueOf(oz)};

        int labW = tr.getWidth("X");
        int c1 = Math.max(tr.getWidth(h1), 0), c2 = Math.max(tr.getWidth(h2), 0);
        for (int i = 0; i < 3; i++) {
            c1 = Math.max(c1, tr.getWidth(v1[i]));
            c2 = Math.max(c2, tr.getWidth(v2[i]));
        }
        String dir = direction(p.getYaw(), k.compass8);
        int tableW = labW + 6 + c1 + (other ? 10 + c2 : 0);
        int dirH = 18;
        int tableH = 10 + 3 * 11;
        int side = Math.max(tableW, 40) + 16;
        int h = dirH + 4 + tableH + 8;
        side = Math.max(side, h);          // równy kwadrat
        int w = side;
        h = side;

        begin(c, "coords", k.coordsHud, w, h, k.coordsHud.bg);
        int top = (h - (dirH + 4 + tableH)) / 2;
        c.getMatrices().pushMatrix();
        c.getMatrices().translate(w / 2f, top);
        c.getMatrices().scale(1.6f, 1.6f);
        c.drawText(tr, dir, -tr.getWidth(dir) / 2, 0, k.accent, true);
        c.getMatrices().popMatrix();

        int ty = top + dirH + 4;
        int startX = (w - tableW) / 2;
        int col1 = startX + labW + 6;
        int col2 = col1 + c1 + 10;
        c.drawText(tr, h1, col1 + c1 - tr.getWidth(h1), ty, 0xFF9AA0B5, true);
        if (other) c.drawText(tr, h2, col2 + c2 - tr.getWidth(h2), ty, 0xFF9AA0B5, true);
        for (int i = 0; i < 3; i++) {
            int ry = ty + 10 + i * 11;
            c.drawText(tr, lab[i], startX, ry, k.accent, true);
            c.drawText(tr, v1[i], col1 + c1 - tr.getWidth(v1[i]), ry, k.targetText, true);
            if (other) c.drawText(tr, v2[i], col2 + c2 - tr.getWidth(v2[i]), ry, 0xFFB8BDD0, true);
        }
        end(c);
    }

    // ------------------------------------------------------------ ping + CPS

    private static void ping(DrawContext c, MinecraftClient mc, TextRenderer tr, ModConfig k, boolean ed) {
        List<String> parts = new ArrayList<>();
        List<Integer> cols = new ArrayList<>();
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
            parts.add(ms < 0 ? "Ping -" : "Ping " + ms + " ms");
            cols.add(ms < 0 ? 0xFF9AA0B5 : ms < 80 ? 0xFF6BE675 : ms < 150 ? 0xFFFFD166 : 0xFFFF5C5C);
        }
        if (k.cpsShow) {
            String s = k.cpsRight ? "CPS " + ClickStats.left() + " | " + ClickStats.right() : "CPS " + ClickStats.left();
            parts.add(s);
            cols.add(k.targetText);
        }
        if (parts.isEmpty()) return;
        int w = 0;
        for (String s : parts) w = Math.max(w, tr.getWidth(s));
        w += 12;
        int h = parts.size() * 11 + 7;
        begin(c, "ping", k.pingHud, w, h, k.pingHud.bg);
        for (int i = 0; i < parts.size(); i++) c.drawText(tr, parts.get(i), 6, 4 + i * 11, cols.get(i), true);
        end(c);
    }

    // ------------------------------------------------------------ keystrokes

    private static void keyCell(DrawContext c, TextRenderer tr, ModConfig k, int x, int y, int w, int h, String label,
                                boolean down, String sub) {
        boolean bg = k.keysHud.bg;
        if (down || bg) Gfx.rounded(c, x, y, w, h, 4, down ? Gfx.withAlpha(k.accent, 0.85f) : k.targetBg);
        if (down || bg) Gfx.ring(c, x, y, w, h, 4, down ? k.accent : Gfx.withAlpha(k.targetBorder, 0.6f));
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
        begin(c, "keys", k.keysHud, w, h, false);
        keyCell(c, tr, k, s + g, 0, s, s, "W", o.forwardKey.isPressed(), null);
        keyCell(c, tr, k, 0, s + g, s, s, "A", o.leftKey.isPressed(), null);
        keyCell(c, tr, k, s + g, s + g, s, s, "S", o.backKey.isPressed(), null);
        keyCell(c, tr, k, 2 * (s + g), s + g, s, s, "D", o.rightKey.isPressed(), null);
        int y = 2 * s + 2 * g;
        if (mouse) {
            int bw = (w - g) / 2;
            keyCell(c, tr, k, 0, y, bw, 24, "LMB", ClickStats.leftDown(), String.valueOf(ClickStats.left()));
            keyCell(c, tr, k, bw + g, y, w - bw - g, 24, "RMB", ClickStats.rightDown(), String.valueOf(ClickStats.right()));
            y += 24 + g;
        }
        if (space) {
            keyCell(c, tr, k, 0, y, w, 10, "", o.jumpKey.isPressed(), null);
            Gfx.rounded(c, w / 2 - 10, y + 4, 20, 2, 1, 0xFFFFFFFF);
        }
        end(c);
    }

    // ------------------------------------------------------------ cooldowny

    private static void cooldowns(DrawContext c, MinecraftClient mc, TextRenderer tr, ModConfig k, boolean ed) {
        List<Cooldowns.Entry> list = Cooldowns.collect(mc);
        if (list.isEmpty() && ed) list = Cooldowns.sample();
        if (list.isEmpty()) return;
        if (list.size() > k.cooldownMax) list = list.subList(0, Math.max(1, k.cooldownMax));
        int cw = 150, chh = 28, gap = 3;
        boolean vert = k.cooldownHud.vertical;
        int n = list.size();
        int w = vert ? cw : n * cw + (n - 1) * gap;
        int h = vert ? n * chh + (n - 1) * gap : chh;
        begin(c, "cooldowns", k.cooldownHud, w, h, false);
        for (int i = 0; i < n; i++) {
            Cooldowns.Entry e = list.get(i);
            int x = vert ? 0 : i * (cw + gap);
            int y = vert ? i * (chh + gap) : 0;
            if (k.cooldownHud.bg) {
                Gfx.rounded(c, x, y, cw, chh, k.targetRadius, k.targetBg);
                Gfx.ring(c, x, y, cw, chh, k.targetRadius, Gfx.withAlpha(k.targetBorder, 0.7f));
            }
            c.drawItem(e.stack, x + 5, y + 6);
            String t = e.known ? String.format(Locale.ROOT, "%.1f s", e.remainingMs / 1000f) : "...";
            int avail = cw - 26 - tr.getWidth(t) - 12;
            String name = e.name;
            float ns = 0.85f;
            int nw = tr.getWidth(name);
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
            c.enableScissor(x + 26, y, x + 26 + avail, y + 16);
            c.getMatrices().pushMatrix();
            c.getMatrices().translate(x + 26 - shift, y + 6);
            c.getMatrices().scale(ns, ns);
            c.drawText(tr, name, 0, 0, k.targetText, true);
            c.getMatrices().popMatrix();
            c.disableScissor();
            c.drawText(tr, t, x + cw - 6 - tr.getWidth(t), y + 5, k.accent, true);
            String sub = (e.sub == null || (!k.cooldownCmd && e.sub.contains("·"))) ? "" : e.sub;
            if (!sub.isEmpty()) {
                c.getMatrices().pushMatrix();
                c.getMatrices().translate(x + 26, y + 15);
                c.getMatrices().scale(0.75f, 0.75f);
                c.drawText(tr, tr.trimToWidth(sub, 130), 0, 0, 0xFF9AA0B5, true);
                c.getMatrices().popMatrix();
            }
            int bx = x + 26, bw = cw - 32, by = y + chh - 6;
            Gfx.rounded(c, bx, by, bw, 3, 1, 0x60FFFFFF);
            int fw = Math.max(2, (int) (bw * MathHelper.clamp(e.progress, 0f, 1f)));
            Gfx.rounded(c, bx, by, fw, 3, 1, k.accent);
        }
        end(c);
    }

    // ------------------------------------------------------------ combo / dystans

    private static void combo(DrawContext c, TextRenderer tr, ModConfig k, boolean ed) {
        long now = System.currentTimeMillis();
        boolean showDist = k.comboShowDist && (ed || now - Combat.lastDistMs < (long) (k.distShowTime * 1000f));
        boolean showCombo = k.comboShowCombo && (ed || Combat.combo > 0);
        if (!showDist && !showCombo) return;
        float dist = ed && Combat.lastDistMs == 0 ? 3.12f : Combat.lastDist;
        int combo = ed && Combat.combo == 0 ? 4 : Combat.combo;
        String a = String.format(Locale.ROOT, "Dystans %.2f m", dist);
        String b = "x" + combo;
        int wa = showDist ? tr.getWidth(a) + 14 : 0;
        int wb = showCombo ? tr.getWidth(b) + 14 : 0;
        int gap = showDist && showCombo ? 4 : 0;
        int w = wa + gap + wb, h = 17;
        begin(c, "combo", k.comboHud, w, h, false);
        int x = 0;
        if (showDist) {
            if (k.comboHud.bg) {
                Gfx.rounded(c, x, 0, wa, h, k.targetRadius, k.targetBg);
                Gfx.ring(c, x, 0, wa, h, k.targetRadius, k.targetBorder);
            }
            c.drawText(tr, a, x + 7, 5, k.targetText, true);
            x += wa + gap;
        }
        if (showCombo) {
            if (k.comboHud.bg) {
                Gfx.rounded(c, x, 0, wb, h, k.targetRadius, k.targetBg);
                Gfx.ring(c, x, 0, wb, h, k.targetRadius, k.accent);
            }
            c.drawText(tr, b, x + 7, 5, k.accent, true);
        }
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
        int w = (vert ? Cells.W : n * Cells.W) + 8;
        int h = (vert ? n * ch : ch) + 8;
        begin(c, "counter", k.counterHud, w, h, k.counterHud.bg);
        for (int i = 0; i < n; i++) {
            Cells.draw(c, tr, cells.get(i), 4 + (vert ? 0 : i * Cells.W), 4 + (vert ? i * ch : 0), 1, k.targetText);
        }
        end(c);
    }
}
