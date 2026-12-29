package pl.pvphud.hud;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.registry.Registries;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;
import pl.pvphud.util.Fmt;

import java.util.List;

/** Pojedyncza "komórka" HUD: item (z durability / licznikiem) albo efekt (ikona + czas). */
public final class Cells {
    private Cells() {}

    public static final int W = 22;

    public static final class Cell {
        public ItemStack stack;
        public StatusEffectInstance eff;
        public boolean warn;        // czerwony wykrzyknik nad itemem (ostrzeżenie o zbroi)
        public String override;     // tekst zamiast durability (np. liczba totemów)

        // --- zapamiętane wartości do rysowania (liczone tylko gdy się zmienią, nie w każdej klatce)
        int durLeft = Integer.MIN_VALUE;   // ostatnia wartość "zostało użyć" dla której policzono tekst
        int durMax = -1;
        String durText;
        int durColor;
        int effSec = Integer.MIN_VALUE;    // ostatnia wartość czasu efektu (sekundy; -1 = nieskończony)
        String effText;
        String effLevel;
        net.minecraft.util.Identifier effSprite;

        public static Cell item(ItemStack s) {
            Cell c = new Cell();
            c.stack = s;
            return c;
        }

        public static Cell item(ItemStack s, String override) {
            Cell c = item(s);
            c.override = override;
            return c;
        }

        public static Cell effect(StatusEffectInstance e) {
            Cell c = new Cell();
            c.eff = e;
            return c;
        }
    }

    /**
     * Szerokość komórki w tej siatce: tyle, żeby napisy (np. durability 2031) obok siebie się nie stykały.
     * Wszystkie komórki jednej siatki mają tę samą szerokość.
     */
    public static int cellW(TextRenderer tr, List<Cell> cells, int style) {
        int max = 0;
        for (Cell cell : cells) {
            if (cell.eff != null) {
                max = Math.max(max, tr.getWidth(cell.eff.isInfinite() ? "**:**" : Fmt.duration(cell.eff)));
                continue;
            }
            ItemStack s = cell.stack;
            if (s == null || s.isEmpty() || style < 0) continue;
            if (cell.override != null) max = Math.max(max, tr.getWidth(cell.override));
            // liczymy od pełnej wytrzymałości, żeby panel nie zmieniał szerokości w trakcie walki
            else if (s.isDamageable() && style != 0) max = Math.max(max, tr.getWidth(String.valueOf(s.getMaxDamage())));
        }
        return Math.max(W, max + 7);
    }

    public static int cellH(boolean withNumber) {
        return withNumber ? 27 : 18;
    }

    /**
     * Rysuje całą siatkę komórek w kilku przebiegach: najpierw wszystkie ikony, potem wszystkie paski (fill),
     * na końcu wszystkie teksty. Gra przy każdej zmianie rodzaju rysowania (item, prostokąt, tekst) opróżnia bufor
     * i wysyła osobne wywołanie do GPU, więc rysowanie "komórka po komórce" robiło ich wielokrotnie więcej.
     * Komórki się nie nakładają, więc wygląd jest identyczny.
     * style: 0 = pasek vanilla, 1 = liczba, 2 = oba, -1 = bez paska i liczb (np. itemy przeciwnika).
     * cw: szerokość komórki (patrz cellW).
     */
    public static void drawGrid(DrawContext c, TextRenderer tr, List<Cell> cells, int x, int y, boolean vertical,
                                int cw, int ch, int style, int textColor) {
        int n = cells.size();
        // 1) ikony
        for (int i = 0; i < n; i++) {
            Cell cell = cells.get(i);
            int cx = vertical ? x : x + i * cw;
            int cy = vertical ? y + i * ch : y;
            icon(c, cell, cx + (cw - W) / 2, cy);
        }
        // 2) paski wytrzymałości (nad itemem)
        if (style >= 0 && style != 1) {
            c.getMatrices().pushMatrix();
            c.getMatrices().translate(0f, 0f);
            for (int i = 0; i < n; i++) {
                Cell cell = cells.get(i);
                ItemStack s = cell.stack;
                if (cell.eff != null || s == null || s.isEmpty()) continue;
                if (!s.isDamageable() || !s.isItemBarVisible()) continue;
                int cx = vertical ? x : x + i * cw;
                int cy = vertical ? y + i * ch : y;
                int bx = cx + (cw - W) / 2 + 5, by = cy + 14;
                c.fill(bx, by, bx + 13, by + 2, 0xFF000000);
                c.fill(bx, by, bx + s.getItemBarStep(), by + 1, 0xFF000000 | s.getItemBarColor());
            }
            c.getMatrices().popMatrix();
        }
        // 3) teksty
        for (int i = 0; i < n; i++) {
            Cell cell = cells.get(i);
            int cx = vertical ? x : x + i * cw;
            int cy = vertical ? y + i * ch : y;
            text(c, tr, cell, cx, cy, cw, style, textColor);
        }
    }

    private static void icon(DrawContext c, Cell cell, int x, int y) {
        if (cell.eff != null) {
            if (cell.effSprite == null) {
                net.minecraft.util.Identifier eid = Registries.STATUS_EFFECT.getId(cell.eff.getEffectType().value());
                cell.effSprite = net.minecraft.util.Identifier.of(eid.getNamespace(), "mob_effect/" + eid.getPath());
            }
            c.drawGuiTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, cell.effSprite, x + 3, y + 1, 16, 16);
            return;
        }
        ItemStack s = cell.stack;
        if (s == null || s.isEmpty()) return;
        c.drawItem(s, x + 3, y + 1);
    }

    private static void text(DrawContext c, TextRenderer tr, Cell cell, int x, int y, int cw, int style, int textColor) {
        if (cell.eff != null) {
            drawEffectText(c, tr, cell.eff, cell, x, y, cw, textColor);
            return;
        }
        ItemStack s = cell.stack;
        if (s == null || s.isEmpty()) return;

        if (cell.warn) {
            c.getMatrices().pushMatrix();
            c.getMatrices().translate(x + cw / 2f, y + 2);
            c.getMatrices().scale(1.6f, 1.6f);
            c.drawText(tr, "!", -tr.getWidth("!") / 2, 0, 0xFFFF2B2B, true);
            c.getMatrices().popMatrix();
        }

        // style < 0: brak wytrzymałości i liczników (np. itemy przeciwnika)
        if (style < 0) return;

        String t = null;
        int col = textColor;
        if (cell.override != null) {
            t = cell.override;
        } else if (s.isDamageable() && style != 0) {
            int max = s.getMaxDamage();
            int left = max - s.getDamage();
            if (left != cell.durLeft || max != cell.durMax) {
                cell.durLeft = left;
                cell.durMax = max;
                cell.durText = String.valueOf(left);
                float ratio = left / (float) Math.max(1, max);
                cell.durColor = 0xFF000000 | MathHelper.hsvToRgb(Math.max(0f, ratio) / 3f, 0.85f, 1f);
            }
            t = cell.durText;
            col = cell.durColor;
        }
        if (t != null) {
            // tekst musi być NAD itemem (item jest rysowany z przesunięciem Z), tak jak w vanilla
            c.getMatrices().pushMatrix();
            c.getMatrices().translate(0f, 0f);
            c.drawCenteredTextWithShadow(tr, t, x + cw / 2, y + 19, col);
            c.getMatrices().popMatrix();
        }
    }

    private static void drawEffectText(DrawContext c, TextRenderer tr, StatusEffectInstance e, Cell cell, int x, int y,
                                       int cw, int textColor) {
        if (e.getAmplifier() > 0) {
            if (cell.effLevel == null) cell.effLevel = Fmt.roman(e.getAmplifier() + 1);
            String lvl = cell.effLevel;
            c.getMatrices().pushMatrix();
            c.getMatrices().translate(0f, 0f);
            c.drawTextWithShadow(tr, lvl, x + (cw + W) / 2 - tr.getWidth(lvl), y, 0xFFFFFFFF);
            c.getMatrices().popMatrix();
        }
        // tekst czasu zmienia się co sekundę, więc nie budujemy go na nowo w każdej klatce
        int sec = e.isInfinite() ? -1 : Math.max(0, e.getDuration() / 20);
        if (sec != cell.effSec || cell.effText == null) {
            cell.effSec = sec;
            cell.effText = Fmt.duration(e);
        }
        c.drawCenteredTextWithShadow(tr, cell.effText, x + cw / 2, y + 19, textColor);
    }
}
