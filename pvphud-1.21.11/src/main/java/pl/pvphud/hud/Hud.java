package pl.pvphud.hud;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import pl.pvphud.ModConfig;
import pl.pvphud.gui.ConfigScreen;
import pl.pvphud.gui.HudEditorScreen;
import pl.pvphud.hud.Cells.Cell;
import pl.pvphud.util.Gfx;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class Hud {
    private Hud() {}

    private static final EquipmentSlot[] ARMOR = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private static final Identifier HEART = Identifier.ofVanilla("hud/heart/full");
    private static final Identifier HEART_ABS = Identifier.ofVanilla("hud/heart/absorbing_full");

    /** true, gdy otwarty jest edytor HUD: puste elementy pokazują przykładową zawartość. */
    public static boolean editing;

    /** Prostokąty ostatnio narysowanych elementów (x, y, w, h w jednostkach GUI) - dla edytora HUD. */
    public static final Map<String, int[]> BOUNDS = new LinkedHashMap<>();

    /** Kolejność, w jakiej efekty pojawiły się u gracza (najstarszy pierwszy). */
    private static final List<RegistryEntry<StatusEffect>> ORDER = new ArrayList<>();

    /** Licznik tyknięć klienta: dane, które zmieniają się co tick, przeliczamy raz na tick, a nie w każdej klatce. */
    private static int tickCounter;

    public static void tick() {
        tickCounter++;
    }

    public static void render(DrawContext c) {
        MinecraftClient mc = MinecraftClient.getInstance();
        ModConfig k = ModConfig.I;
        BOUNDS.clear();
        ClickStats.poll(mc);
        if (!k.hudEnabled || mc.player == null || mc.options.hudHidden) return;
        boolean ours = mc.currentScreen instanceof ConfigScreen || mc.currentScreen instanceof HudEditorScreen;
        if (mc.currentScreen != null && !ours) return;

        Warnings.renderVignette(c, mc, k);
        drawCrosshair(c, mc, k);
        renderTarget(c, mc, k);
        renderSelf(c, mc, k);
        Extras.render(c, mc, k);
        Fx.render(c, mc, k);
    }

    /** Własny celownik: siatka pikseli z edytora, rysowana na środku ekranu w pierwszej osobie. */
    private static void drawCrosshair(DrawContext c, MinecraftClient mc, ModConfig k) {
        if (!k.crossEnabled || mc.currentScreen != null || !mc.options.getPerspective().isFirstPerson()) return;
        int n = ModConfig.CROSS_N;
        float s = k.crossScale;
        int ox = Math.round(c.getScaledWindowWidth() / 2f - n / 2f * s);
        int oy = Math.round(c.getScaledWindowHeight() / 2f - n / 2f * s);
        c.getMatrices().pushMatrix();
        c.getMatrices().translate(ox, oy);
        c.getMatrices().scale(s, s);
        // sąsiednie piksele w wierszu o tym samym kolorze rysujemy jednym prostokątem (ten sam obraz, mniej wywołań)
        for (int y = 0; y < n; y++) {
            int x = 0;
            while (x < n) {
                int col = k.crossPixels[y * n + x];
                if ((col >>> 24) == 0) {
                    x++;
                    continue;
                }
                int x2 = x + 1;
                while (x2 < n && k.crossPixels[y * n + x2] == col) x2++;
                c.fill(x, y, x2, y + 1, Gfx.withAlpha(col, k.crossOpacity));
                x = x2;
            }
        }
        c.getMatrices().popMatrix();
    }

    // ------------------------------------------------------------------ TARGET

    private static final int PAD = 6;       // margines panelu przeciwnika
    private static final int HEAD = 22;     // rozmiar główki
    private static final int SLOT = 22;     // kafelek itemu przeciwnika

    /** Co ile ms odświeżamy zdrowie w panelu przeciwnika (pasek i liczby): maksymalnie 4 razy na sekundę. */
    private static final long HEALTH_REFRESH_MS = 250L;

    /**
     * Zapamiętany widok panelu przeciwnika. Zdrowie (teksty, kolor, szerokości) liczymy najwyżej 4 razy na sekundę,
     * a listę itemów i rozmiar panelu raz na tick. Rysowanie korzysta tylko z gotowych wartości.
     */
    private static final class TargetView {
        PlayerEntity target;
        long healthMs;
        int tick = -1;
        boolean editing;

        String name = "";
        float hp, max = 1f, abs;
        String hpStr = "", absStr, textMode = "";
        int hpCol, barCol;
        float ratio, absRatio;
        int numW, hpW;
        boolean hpNum, hpBar, icons, vert, head;
        int headerH;
        int w, h, chEq;
        final List<Cell> eq = new ArrayList<>();
    }

    private static final TargetView TV = new TargetView();

    private static void refreshTarget(MinecraftClient mc, ModConfig k, PlayerEntity t, TextRenderer tr) {
        long now = System.currentTimeMillis();
        TargetView v = TV;
        boolean healthStale = v.target != t || now - v.healthMs >= HEALTH_REFRESH_MS;
        boolean layoutStale = healthStale || v.tick != tickCounter || v.editing != editing;
        if (!layoutStale) return;

        if (healthStale) {
            v.target = t;
            v.healthMs = now;
            v.name = t.getName().getString();
            v.hp = t.getHealth();
            v.max = Math.max(1f, t.getMaxHealth());
            v.abs = t.getAbsorptionAmount();
            float div = k.targetHearts ? 2f : 1f;
            v.hpStr = fmt1(v.hp / div);
            v.absStr = v.abs > 0 ? fmt1(v.abs / div) : null;
            v.textMode = v.hpStr + (v.absStr != null ? "+" + v.absStr : "");
            v.ratio = MathHelper.clamp(v.hp / v.max, 0f, 1f);
            v.absRatio = MathHelper.clamp(v.abs / v.max, 0f, 1f);
            v.hpCol = 0xFF000000 | MathHelper.hsvToRgb(v.ratio / 3f, 0.8f, 1f);
        }

        v.tick = tickCounter;
        v.editing = editing;

        // itemy przeciwnika: same ikony, bez wytrzymałości i liczników
        v.eq.clear();
        if (k.targetShowHands) {
            addIfNotEmpty(v.eq, t.getMainHandStack());
            addIfNotEmpty(v.eq, t.getOffHandStack());
        }
        if (k.targetShowArmor) {
            for (EquipmentSlot s : ARMOR) addIfNotEmpty(v.eq, t.getEquippedStack(s));
        }

        int pad = PAD;
        v.chEq = SLOT;
        v.head = k.targetShowHead;
        v.vert = k.targetVertical;
        v.icons = k.targetHealthIcons;
        v.hpNum = k.targetShowHealth && k.targetHealthStyle != 0;
        v.hpBar = k.targetShowHealth && k.targetHealthStyle != 1;

        int numW = 0;
        v.hpW = tr.getWidth(v.hpStr);
        if (v.hpNum) {
            if (v.icons) {
                numW = 11 + v.hpW;
                if (v.absStr != null) numW += 7 + 11 + tr.getWidth(v.absStr);
            } else {
                numW = tr.getWidth(v.textMode);
            }
        }
        v.numW = numW;

        int left = v.head ? HEAD + 6 : 0;
        int headW = left + tr.getWidth(v.name) + (v.hpNum ? numW + 10 : 0);
        v.headerH = Math.max(v.head ? HEAD : 0, 10 + (v.hpBar ? 8 : 0));
        int ne = v.eq.size();
        int eqW = ne == 0 ? 0 : (v.vert ? SLOT : ne * SLOT);
        int eqH = ne == 0 ? 0 : (v.vert ? ne * v.chEq : v.chEq);
        v.w = Math.max(Math.max(headW, eqW), 100 + left / 2) + pad * 2;
        v.h = pad + v.headerH + (ne > 0 ? eqH + 4 : 0) + pad;
    }

    private static void renderTarget(DrawContext c, MinecraftClient mc, ModConfig k) {
        if (!k.targetEnabled) return;
        PlayerEntity t = TargetTracker.current(mc);
        if (t == null) return;
        TextRenderer tr = mc.textRenderer;

        refreshTarget(mc, k, t, tr);
        TargetView v = TV;
        int w = v.w, h = v.h;

        float sc = k.targetScale;
        int px = (int) (c.getScaledWindowWidth() * k.targetX - w * sc / 2f);
        int py = (int) (c.getScaledWindowHeight() * k.targetY - h * sc / 2f);
        BOUNDS.put("target", new int[]{px, py, (int) (w * sc), (int) (h * sc)});

        c.getMatrices().pushMatrix();
        c.getMatrices().translate(px, py);
        c.getMatrices().scale(sc, sc);
        drawPanel(c, tr, k, v);
        c.getMatrices().popMatrix();
    }

    /** Ten sam panel pomniejszony/powiększony tak, żeby zmieścił się w podanym prostokącie (podgląd w menu). */
    public static void drawTargetPreview(DrawContext c, int x, int y, int maxW, int maxH) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;
        ModConfig k = ModConfig.I;
        TextRenderer tr = mc.textRenderer;
        refreshTarget(mc, k, mc.player, tr);
        TargetView v = TV;
        float sc = Math.min(1.5f, Math.min(maxW / (float) v.w, maxH / (float) v.h));
        c.getMatrices().pushMatrix();
        c.getMatrices().translate(x + (maxW - v.w * sc) / 2f, y + (maxH - v.h * sc) / 2f);
        c.getMatrices().scale(sc, sc);
        drawPanel(c, tr, k, v);
        c.getMatrices().popMatrix();
    }

    private static void drawPanel(DrawContext c, TextRenderer tr, ModConfig k, TargetView v) {
        int pad = PAD;
        int w = v.w, h = v.h;
        int ne = v.eq.size();

        Gfx.rounded(c, 0, 0, w, h, k.targetRadius, k.targetBg);
        Gfx.ring(c, 0, 0, w, h, k.targetRadius, k.targetBorder);

        // główka po lewej stronie
        int left = pad;
        if (v.head) {
            Gfx.rounded(c, pad - 1, pad - 1, HEAD + 2, HEAD + 2, 3, Gfx.withAlpha(0xFF000000 | k.accent, 0.55f));
            if (v.target instanceof AbstractClientPlayerEntity player) {
                PlayerSkinDrawer.draw(c, player.getSkin(), pad, pad, HEAD);
            }
            left += HEAD + 6;
        }

        int y = pad + 1;
        int barY = y + 12;
        if (v.hpBar) {
            int bw = w - left - pad;
            Gfx.rounded(c, left, barY, bw, 5, 3, 0x50000000);
            if (v.ratio > 0) Gfx.rounded(c, left, barY, Math.max(4, (int) (bw * v.ratio)), 5, 3, v.hpCol);
            if (v.abs > 0) {
                c.fill(left + 1, barY, left + Math.max(2, (int) (bw * v.absRatio)) - 1, barY + 1, 0xFFFFD700);
            }
        }
        int x = w - pad - v.numW;
        int ax = x + 11 + v.hpW + 7;
        if (v.hpNum && v.icons) {
            c.drawGuiTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, HEART, x, y, 9, 9);
            if (v.absStr != null) c.drawGuiTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, HEART_ABS, ax, y, 9, 9);
        }
        c.drawTextWithShadow(tr, v.name, left, y, k.targetText);
        if (v.hpNum) {
            if (v.icons) {
                c.drawTextWithShadow(tr, v.hpStr, x + 11, y + 1, k.targetText);
                if (v.absStr != null) c.drawTextWithShadow(tr, v.absStr, ax + 11, y + 1, k.targetText);
            } else {
                c.drawTextWithShadow(tr, v.textMode, x, y, v.hpCol);
            }
        }

        if (ne > 0) {
            int gy = pad + v.headerH + 5;
            for (int i = 0; i < ne; i++) {
                int sx = v.vert ? pad : pad + i * SLOT;
                int sy = v.vert ? gy + i * v.chEq : gy;
                Gfx.rounded(c, sx + 1, sy, SLOT - 2, SLOT - 2, 4, 0x16FFFFFF);
            }
            // ikony w komórkach o szerokości SLOT, przesunięte o piksel, żeby siedziały na środku kafelka
            Cells.drawGrid(c, tr, v.eq, pad, gy + 1, v.vert, SLOT, v.chEq, -1, k.targetText);
        }
    }

    // -------------------------------------------------------------------- SELF

    /** Listy komórek własnego HUD-u: budowane raz na tick (itemy, efekty, liczniki), nie w każdej klatce. */
    private static final class SelfCache {
        int tick = -1;
        boolean editing;
        List<Cell> effects = new ArrayList<>();
        List<Cell> effectsRev = new ArrayList<>();
        List<Cell> armor = new ArrayList<>();
        List<Cell> items = new ArrayList<>();
    }

    private static final SelfCache SC = new SelfCache();

    private static void refreshSelf(PlayerEntity p, ModConfig k) {
        if (SC.tick == tickCounter && SC.editing == editing) return;
        SC.tick = tickCounter;
        SC.editing = editing;

        List<Cell> eff = new ArrayList<>();
        if (k.effectsHud.enabled) {
            int n = 0;
            for (StatusEffectInstance e : orderedEffects(p)) {
                if (n++ >= k.effectsHud.max) break;
                eff.add(Cell.effect(e));
            }
            if (eff.isEmpty() && editing) {
                eff.add(Cell.effect(new StatusEffectInstance(StatusEffects.SPEED, 2400, 1)));
                eff.add(Cell.effect(new StatusEffectInstance(StatusEffects.STRENGTH, 1200, 0)));
            }
        }
        List<Cell> rev = new ArrayList<>(eff);
        Collections.reverse(rev);
        SC.effects = eff;
        SC.effectsRev = rev;

        List<Cell> arm = new ArrayList<>();
        if (k.armorHud.enabled) {
            for (EquipmentSlot s : ARMOR) addIfNotEmpty(arm, p.getEquippedStack(s));
            if (arm.isEmpty() && editing) {
                arm.add(Cell.item(new ItemStack(Items.DIAMOND_HELMET)));
                arm.add(Cell.item(new ItemStack(Items.DIAMOND_CHESTPLATE)));
                arm.add(Cell.item(new ItemStack(Items.DIAMOND_LEGGINGS)));
                arm.add(Cell.item(new ItemStack(Items.DIAMOND_BOOTS)));
            }
            for (Cell cl : arm) cl.warn = cl.stack != null && Warnings.armorLow(cl.stack);
        }
        SC.armor = arm;

        List<Cell> its = new ArrayList<>();
        if (k.itemHud.enabled) {
            addHeld(its, p, p.getMainHandStack(), k);
            addHeld(its, p, p.getOffHandStack(), k);
            if (its.isEmpty() && editing) {
                its.add(Cell.item(new ItemStack(Items.DIAMOND_SWORD)));
                its.add(Cell.item(new ItemStack(Items.TOTEM_OF_UNDYING), "3"));
            }
        }
        SC.items = its;
    }

    private static void renderSelf(DrawContext c, MinecraftClient mc, ModConfig k) {
        PlayerEntity p = mc.player;
        TextRenderer tr = mc.textRenderer;

        refreshSelf(p, k);

        if (k.effectsHud.enabled) {
            drawElem(c, tr, "effects", k.effectsHud, SC.effects, SC.effectsRev, true, k.statusDurStyle, true);
        }

        if (k.armorHud.enabled) {
            drawElem(c, tr, "armor", k.armorHud, SC.armor, null, k.statusDurStyle != 0, k.statusDurStyle, false);
        }

        if (k.itemHud.enabled) {
            boolean num = k.statusDurStyle != 0 || k.itemCountInsteadOfDura;
            drawElem(c, tr, "items", k.itemHud, SC.items, null, num, k.statusDurStyle, false);
        }
    }

    /** Efekty w stałej kolejności: najstarszy pierwszy, nowe na końcu (gra sama potrafi zmieniać kolejność). */
    private static List<StatusEffectInstance> orderedEffects(PlayerEntity p) {
        ORDER.removeIf(e -> p.getStatusEffect(e) == null);
        for (StatusEffectInstance i : p.getStatusEffects()) {
            if (!ORDER.contains(i.getEffectType())) ORDER.add(i.getEffectType());
        }
        List<StatusEffectInstance> out = new ArrayList<>();
        for (RegistryEntry<StatusEffect> e : ORDER) {
            StatusEffectInstance inst = p.getStatusEffect(e);
            if (inst != null) out.add(inst);
        }
        return out;
    }

    private static void addHeld(List<Cell> out, PlayerEntity p, ItemStack s, ModConfig k) {
        if (s.isEmpty()) return;
        if (!s.isDamageable() && k.itemCountInsteadOfDura) {
            out.add(Cell.item(s, String.valueOf(countInInventory(p, s))));
        } else {
            out.add(Cell.item(s));
        }
    }

    /** Liczy takie same itemy w głównym ekwipunku i offhandzie (bez pancerza). Wołane raz na tick. */
    private static int countInInventory(PlayerEntity p, ItemStack ref) {
        PlayerInventory inv = p.getInventory();
        int total = 0;
        for (int i = 0; i < inv.size(); i++) {
            if (i >= 36 && i <= 39) continue; // sloty pancerza
            ItemStack s = inv.getStack(i);
            if (!s.isEmpty() && ItemStack.areItemsEqual(s, ref)) total += s.getCount();
        }
        return total;
    }

    /**
     * Rysuje element własnego HUD-u.
     * growInward = true (efekty): przy układzie poziomym po prawej połowie ekranu element jest zakotwiczony
     * prawą krawędzią, a nowe efekty dochodzą z lewej (najstarszy zostaje na swoim miejscu).
     * cellsRev: ta sama lista w odwróconej kolejności (zbudowana raz na tick), używana przy zakotwiczeniu z prawej.
     */
    private static void drawElem(DrawContext c, TextRenderer tr, String key, ModConfig.Elem e, List<Cell> cells,
                                 List<Cell> cellsRev, boolean withNumber, int style, boolean growInward) {
        if (cells.isEmpty()) return;
        ModConfig k = ModConfig.I;
        int ch = Cells.cellH(withNumber);
        int n = cells.size();
        int cw = Cells.cellW(tr, cells, style);
        int w = (e.vertical ? cw : n * cw) + 8;
        int h = (e.vertical ? n * ch : ch) + 8;

        boolean rightSide = growInward && !e.vertical && e.x >= 0.5f;
        List<Cell> toDraw = rightSide && cellsRev != null ? cellsRev : cells;

        int px = (int) (c.getScaledWindowWidth() * e.x);
        if (rightSide) px -= (int) (w * e.scale);
        int py = (int) (c.getScaledWindowHeight() * e.y);
        BOUNDS.put(key, new int[]{px, py, (int) (w * e.scale), (int) (h * e.scale)});

        c.getMatrices().pushMatrix();
        c.getMatrices().translate(px, py);
        c.getMatrices().scale(e.scale, e.scale);
        if (e.bg) {
            Gfx.rounded(c, 0, 0, w, h, k.targetRadius, k.targetBg);
            Gfx.ring(c, 0, 0, w, h, k.targetRadius, k.targetBorder);
        }
        Cells.drawGrid(c, tr, toDraw, 4, 4, e.vertical, cw, ch, style, k.targetText);
        c.getMatrices().popMatrix();
    }

    // ----------------------------------------------------------------- HELPERS

    private static void addIfNotEmpty(List<Cell> list, ItemStack s) {
        if (!s.isEmpty()) list.add(Cell.item(s));
    }

    private static String fmt1(float v) {
        return Math.abs(v - Math.round(v)) < 0.05f ? String.valueOf(Math.round(v)) : String.format("%.1f", v);
    }
}
