package pl.pvphud.hud;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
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

    public static void render(DrawContext c) {
        MinecraftClient mc = MinecraftClient.getInstance();
        ModConfig k = ModConfig.I;
        BOUNDS.clear();
        ClickStats.poll(mc);
        Combat.tick(mc);
        HitColor.apply(mc);
        Warnings.tick(mc);
        Fx.tick(mc);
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
        for (int i = 0; i < n * n; i++) {
            int col = k.crossPixels[i];
            if ((col >>> 24) == 0) continue;
            int x = i % n, y = i / n;
            c.fill(x, y, x + 1, y + 1, Gfx.withAlpha(col, k.crossOpacity));
        }
        c.getMatrices().popMatrix();
    }

    // ------------------------------------------------------------------ TARGET

    private static void renderTarget(DrawContext c, MinecraftClient mc, ModConfig k) {
        if (!k.targetEnabled) return;
        PlayerEntity t = TargetTracker.current(mc);
        if (t == null) return;
        TextRenderer tr = mc.textRenderer;

        // itemy przeciwnika: same ikony, bez wytrzymałości i liczników
        List<Cell> eq = new ArrayList<>();
        if (k.targetShowHands) {
            addIfNotEmpty(eq, t.getMainHandStack());
            addIfNotEmpty(eq, t.getOffHandStack());
        }
        if (k.targetShowArmor) {
            for (EquipmentSlot s : ARMOR) addIfNotEmpty(eq, t.getEquippedStack(s));
        }

        int chEq = Cells.cellH(false);
        int pad = 5;
        int W = Cells.W;
        boolean vert = k.targetVertical;

        String name = t.getName().getString();
        float hp = t.getHealth();
        float max = Math.max(1f, t.getMaxHealth());
        float abs = t.getAbsorptionAmount();
        float div = k.targetHearts ? 2f : 1f;
        String hpStr = fmt1(hp / div);
        String absStr = abs > 0 ? fmt1(abs / div) : null;
        boolean icons = k.targetHealthIcons;
        boolean hpNum = k.targetShowHealth && k.targetHealthStyle != 0;
        boolean hpBar = k.targetShowHealth && k.targetHealthStyle != 1;

        // szerokość liczb zdrowia po prawej stronie nagłówka
        String textMode = hpStr + (absStr != null ? "+" + absStr : "");
        int numW = 0;
        if (hpNum) {
            if (icons) {
                numW = 11 + tr.getWidth(hpStr);
                if (absStr != null) numW += 7 + 11 + tr.getWidth(absStr);
            } else {
                numW = tr.getWidth(textMode);
            }
        }

        int headW = tr.getWidth(name) + (hpNum ? numW + 10 : 0);
        int headH = 10 + (hpBar ? 6 : 0);

        int ne = eq.size();
        int eqW = ne == 0 ? 0 : (vert ? W : ne * W);
        int eqH = ne == 0 ? 0 : (vert ? ne * chEq : chEq);

        int w = Math.max(Math.max(headW, eqW), 96) + pad * 2;
        int h = pad + headH + 2 + (ne > 0 ? eqH + 2 : 0) + pad - 2;

        float sc = k.targetScale;
        int px = (int) (c.getScaledWindowWidth() * k.targetX - w * sc / 2f);
        int py = (int) (c.getScaledWindowHeight() * k.targetY - h * sc / 2f);
        BOUNDS.put("target", new int[]{px, py, (int) (w * sc), (int) (h * sc)});

        c.getMatrices().pushMatrix();
        c.getMatrices().translate(px, py);
        c.getMatrices().scale(sc, sc);

        Gfx.rounded(c, 0, 0, w, h, k.targetRadius, k.targetBg);
        Gfx.ring(c, 0, 0, w, h, k.targetRadius, k.targetBorder);

        int y = pad;
        c.drawTextWithShadow(tr, name, pad, y, k.targetText);
        if (hpNum) {
            int x = w - pad - numW;
            if (icons) {
                c.drawGuiTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, HEART, x, y, 9, 9);
                c.drawTextWithShadow(tr, hpStr, x + 11, y + 1, k.targetText);
                if (absStr != null) {
                    int ax = x + 11 + tr.getWidth(hpStr) + 7;
                    c.drawGuiTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, HEART_ABS, ax, y, 9, 9);
                    c.drawTextWithShadow(tr, absStr, ax + 11, y + 1, k.targetText);
                }
            } else {
                int col = 0xFF000000 | MathHelper.hsvToRgb(MathHelper.clamp(hp / max, 0f, 1f) / 3f, 0.8f, 1f);
                c.drawTextWithShadow(tr, textMode, x, y, col);
            }
        }
        y += 10;
        if (hpBar) {
            int bw = w - pad * 2;
            float ratio = MathHelper.clamp(hp / max, 0f, 1f);
            int col = 0xFF000000 | MathHelper.hsvToRgb(ratio / 3f, 0.8f, 1f);
            c.fill(pad, y, pad + bw, y + 4, 0x80000000);
            c.fill(pad, y, pad + (int) (bw * ratio), y + 4, col);
            if (abs > 0) {
                float ar = MathHelper.clamp(abs / max, 0f, 1f);
                c.fill(pad, y, pad + (int) (bw * ar), y + 1, 0xFFFFD700);
            }
            y += 6;
        }
        y += 2;

        if (ne > 0) drawGrid(c, tr, eq, pad, y, Integer.MAX_VALUE, vert, chEq, -1, k.targetText);
        c.getMatrices().popMatrix();
    }

    // -------------------------------------------------------------------- SELF

    private static void renderSelf(DrawContext c, MinecraftClient mc, ModConfig k) {
        PlayerEntity p = mc.player;
        TextRenderer tr = mc.textRenderer;

        if (k.effectsHud.enabled) {
            List<Cell> cells = new ArrayList<>();
            int n = 0;
            for (StatusEffectInstance e : orderedEffects(p)) {
                if (n++ >= k.effectsHud.max) break;
                cells.add(Cell.effect(e));
            }
            if (cells.isEmpty() && editing) {
                cells.add(Cell.effect(new StatusEffectInstance(StatusEffects.SPEED, 2400, 1)));
                cells.add(Cell.effect(new StatusEffectInstance(StatusEffects.STRENGTH, 1200, 0)));
            }
            drawElem(c, tr, "effects", k.effectsHud, cells, true, k.statusDurStyle, true);
        }

        if (k.armorHud.enabled) {
            List<Cell> cells = new ArrayList<>();
            for (EquipmentSlot s : ARMOR) addIfNotEmpty(cells, p.getEquippedStack(s));
            if (cells.isEmpty() && editing) {
                cells.add(Cell.item(new ItemStack(Items.DIAMOND_HELMET)));
                cells.add(Cell.item(new ItemStack(Items.DIAMOND_CHESTPLATE)));
                cells.add(Cell.item(new ItemStack(Items.DIAMOND_LEGGINGS)));
                cells.add(Cell.item(new ItemStack(Items.DIAMOND_BOOTS)));
            }
            for (Cell cl : cells) cl.warn = cl.stack != null && Warnings.armorLow(cl.stack);
            drawElem(c, tr, "armor", k.armorHud, cells, k.statusDurStyle != 0, k.statusDurStyle, false);
        }

        if (k.itemHud.enabled) {
            List<Cell> cells = new ArrayList<>();
            addHeld(cells, p, p.getMainHandStack(), k);
            addHeld(cells, p, p.getOffHandStack(), k);
            if (cells.isEmpty() && editing) {
                cells.add(Cell.item(new ItemStack(Items.DIAMOND_SWORD)));
                cells.add(Cell.item(new ItemStack(Items.TOTEM_OF_UNDYING), "3"));
            }
            boolean num = k.statusDurStyle != 0 || k.itemCountInsteadOfDura;
            drawElem(c, tr, "items", k.itemHud, cells, num, k.statusDurStyle, false);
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

    /** Liczy takie same itemy w głównym ekwipunku i offhandzie (bez pancerza). */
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
     */
    private static void drawElem(DrawContext c, TextRenderer tr, String key, ModConfig.Elem e, List<Cell> cells,
                                 boolean withNumber, int style, boolean growInward) {
        if (cells.isEmpty()) return;
        ModConfig k = ModConfig.I;
        int ch = Cells.cellH(withNumber);
        int n = cells.size();
        int w = (e.vertical ? Cells.W : n * Cells.W) + 8;
        int h = (e.vertical ? n * ch : ch) + 8;

        boolean rightSide = growInward && !e.vertical && e.x >= 0.5f;
        List<Cell> toDraw = cells;
        if (rightSide) {
            toDraw = new ArrayList<>(cells);
            Collections.reverse(toDraw);
        }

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
        drawGrid(c, tr, toDraw, 4, 4, Integer.MAX_VALUE, e.vertical, ch, style, k.targetText);
        c.getMatrices().popMatrix();
    }

    // ----------------------------------------------------------------- HELPERS

    /** Układa komórki w siatce. Poziomo: linia = rząd. Pionowo: linia = kolumna. */
    private static void drawGrid(DrawContext c, TextRenderer tr, List<Cell> cells, int x, int y, int perLine,
                                 boolean vertical, int ch, int style, int textColor) {
        for (int i = 0; i < cells.size(); i++) {
            int line = i / perLine;
            int idx = i % perLine;
            int cx = vertical ? x + line * Cells.W : x + idx * Cells.W;
            int cy = vertical ? y + idx * ch : y + line * ch;
            Cells.draw(c, tr, cells.get(i), cx, cy, style, textColor);
        }
    }

    private static void addIfNotEmpty(List<Cell> list, ItemStack s) {
        if (!s.isEmpty()) list.add(Cell.item(s));
    }

    private static String fmt1(float v) {
        return Math.abs(v - Math.round(v)) < 0.05f ? String.valueOf(Math.round(v)) : String.format("%.1f", v);
    }
}
