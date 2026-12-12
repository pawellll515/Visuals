package pl.pvphud.hud;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import pl.pvphud.ModConfig;
import pl.pvphud.util.Gfx;

import java.util.IdentityHashMap;
import java.util.Map;

/** Ostrzeżenie o niskim HP (czerwone brzegi ekranu) i o zbroi (wykrzyknik + dźwięk). */
public final class Warnings {
    private Warnings() {}

    private static final EquipmentSlot[] ARMOR = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    public static long previewUntil;
    private static final Item[] lastItem = new Item[4];
    private static final boolean[] wasLow = new boolean[4];

    /** Wynik ostrzeżenia liczymy ponownie dopiero po zmianie obrażeń przedmiotu lub ustawień. */
    private static final Map<ItemStack, ArmorCache> ARMOR_CACHE = new IdentityHashMap<>();

    private static final class ArmorCache {
        int damage;
        int maxDamage;
        float threshold;
        boolean enabled;
        boolean low;
    }

    public static boolean armorLow(ItemStack s) {
        ModConfig k = ModConfig.I;
        if (!k.armorWarnEnabled || s.isEmpty() || !s.isDamageable()) return false;

        int damage = s.getDamage();
        int maxDamage = s.getMaxDamage();
        float threshold = k.armorWarnPercent;
        ArmorCache cached = ARMOR_CACHE.get(s);

        if (cached != null && cached.damage == damage && cached.maxDamage == maxDamage
                && cached.threshold == threshold && cached.enabled == k.armorWarnEnabled) {
            return cached.low;
        }

        boolean low = (maxDamage - damage) / (float) Math.max(1, maxDamage) * 100f <= threshold;
        if (cached == null) {
            // Ograniczenie pamięci podręcznej: interesują nas tylko aktualnie używane stacki.
            if (ARMOR_CACHE.size() >= 64) ARMOR_CACHE.clear();
            cached = new ArmorCache();
            ARMOR_CACHE.put(s, cached);
        }
        cached.damage = damage;
        cached.maxDamage = maxDamage;
        cached.threshold = threshold;
        cached.enabled = k.armorWarnEnabled;
        cached.low = low;
        return low;
    }

    /** Dźwięk tylko wtedy, gdy ten sam kawałek zbroi SPADA poniżej progu (nie przy zakładaniu już zniszczonego). */
    public static void tick(MinecraftClient mc) {
        PlayerEntity p = mc.player;
        if (p == null) return;
        boolean beep = false;
        for (int i = 0; i < 4; i++) {
            ItemStack s = p.getEquippedStack(ARMOR[i]);
            Item it = s.isEmpty() ? null : s.getItem();
            boolean low = armorLow(s);
            if (it != null && it == lastItem[i] && low && !wasLow[i]) beep = true;
            lastItem[i] = it;
            wasLow[i] = low;
        }
        if (beep && ModConfig.I.armorWarnSound) SoundFx.play(ModConfig.I.armorWarnVolume);
    }

    public static void renderVignette(DrawContext c, MinecraftClient mc, ModConfig k) {
        if (!k.lowHpEnabled) return;
        PlayerEntity p = mc.player;
        boolean preview = System.currentTimeMillis() < previewUntil;
        boolean low = p.isAlive() && p.getHealth() < k.lowHpHearts * 2f;
        if (!low && !preview) return;

        float pulse = k.lowHpPulse ? 0.8f + 0.2f * (float) Math.sin(System.currentTimeMillis() / 220.0) : 1f;
        float alpha = Math.max(0f, Math.min(1f, k.lowHpOpacity)) * pulse;
        int base = (k.lowHpColor & 0xFFFFFF) | 0xFF000000;
        int w = c.getScaledWindowWidth(), h = c.getScaledWindowHeight();
        int edge = Math.max(8, (int) (Math.min(w, h) * k.lowHpSize));
        int n = 24;
        float st = edge / (float) n;
        for (int i = 0; i < n; i++) {
            float f = 1f - i / (float) n;
            int col = Gfx.withAlpha(base, alpha * f * f);
            int a = (int) (i * st), b = Math.max(a + 1, (int) ((i + 1) * st));
            c.fill(0, a, w, b, col);
            c.fill(0, h - b, w, h - a, col);
            c.fill(a, 0, b, h, col);
            c.fill(w - b, 0, w - a, h, col);
        }
    }
}
