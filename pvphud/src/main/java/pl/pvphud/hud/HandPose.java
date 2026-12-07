package pl.pvphud.hud;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import pl.pvphud.ModConfig;

/**
 * Ułożenie itemów w 1. osobie PER KATEGORIA (miecze, siekiery, perły...) i modyfikacja animacji uderzenia.
 * Przekształcamy tylko ITEM: pusta ręka (ramię) i mapy zostają bez zmian.
 */
public final class HandPose {
    private HandPose() {}

    public static final String[] CATS = {"sword", "axe", "mace", "trident", "pickaxe", "shovel", "hoe", "bow", "crossbow",
            "shield", "totem", "pearl", "potion", "food", "block", "other"};
    public static final String[] NAMES = {"Miecze", "Siekiery", "Maczugi", "Trójzęby", "Kilofy", "Łopaty", "Motyki", "Łuki",
            "Kusze", "Tarcze", "Totemy", "Perły Endu", "Mikstury", "Jedzenie", "Bloki", "Pozostałe"};

    public static String category(ItemStack s) {
        if (s.isEmpty()) return "other";
        if (s.isIn(ItemTags.SWORDS)) return "sword";
        if (s.isIn(ItemTags.AXES)) return "axe";
        if (s.isOf(Items.MACE)) return "mace";
        if (s.isOf(Items.TRIDENT)) return "trident";
        if (s.isIn(ItemTags.PICKAXES)) return "pickaxe";
        if (s.isIn(ItemTags.SHOVELS)) return "shovel";
        if (s.isIn(ItemTags.HOES)) return "hoe";
        if (s.isOf(Items.BOW)) return "bow";
        if (s.isOf(Items.CROSSBOW)) return "crossbow";
        if (s.isOf(Items.SHIELD)) return "shield";
        if (s.isOf(Items.TOTEM_OF_UNDYING)) return "totem";
        if (s.isOf(Items.ENDER_PEARL)) return "pearl";
        if (Potions.isPotionItem(s.getItem())) return "potion";
        if (s.contains(DataComponentTypes.FOOD)) return "food";
        if (s.getItem() instanceof BlockItem) return "block";
        return "other";
    }

    public static int indexOf(String cat) {
        for (int i = 0; i < CATS.length; i++) if (CATS[i].equals(cat)) return i;
        return CATS.length - 1;
    }

    private static long animStart;
    private static float lastReal;

    /** Podgląd uderzenia z edytora: uruchamia własną animację od razu. */
    public static void startPreview() {
        animStart = System.currentTimeMillis();
    }

    /**
     * Własny zegar animacji uderzenia: startuje, gdy zaczyna się prawdziwy zamach, i biegnie niezależnie od niego,
     * więc tempo można dowolnie zwiększać i zmniejszać. Zwraca 0..1 (0 = brak animacji).
     */
    private static float ownProgress(float real, float speed) {
        long now = System.currentTimeMillis();
        // nowy zamach: postęp rośnie od zera albo skacze w dół, ale NIE gdy zamach się kończy (real == 0)
        if (real > 0f && (lastReal == 0f || real < lastReal - 0.2f)) animStart = now;
        lastReal = real;
        if (animStart == 0) return 0f;
        float t = (now - animStart) / (300f / Math.max(0.1f, speed));
        if (t >= 1f) {
            animStart = 0;
            return 0f;
        }
        return t;
    }

    /** True w trakcie renderowania itemu, któremu wyłączamy vanilla zamach i opuszczanie (ustawia mixin). */
    public static boolean vanillaOff;

    public static boolean swingActive(ItemStack item, Hand hand) {
        ModConfig k = ModConfig.I;
        if (!k.hudEnabled || hand != Hand.MAIN_HAND || item.isEmpty() || item.isOf(Items.FILLED_MAP)) return false;
        ModConfig.HandCfg h = k.poses.get(category(item));
        return h != null && h.swingEnabled;
    }

    public static void apply(PlayerEntity p, Hand hand, ItemStack item, float tickDelta, float swingRaw, float equipRaw, MatrixStack m) {
        ModConfig k = ModConfig.I;
        if (!k.hudEnabled || item.isEmpty() || item.isOf(Items.FILLED_MAP)) return;
        ModConfig.HandCfg h = k.poses.get(category(item));
        if (h == null) return;
        // gdy wyłączamy vanilla ruch, item ma stać w pozycji spoczynkowej, więc pivot liczymy bez opuszczenia
        float equip = vanillaOff ? 0f : equipRaw;

        Arm main = p.getMainArm();
        Arm arm = hand == Hand.MAIN_HAND ? main : main.getOpposite();
        float side = arm == Arm.RIGHT ? 1f : -1f;

        if (h.enabled) {
            m.translate(side * h.x, h.y, h.z);
            pivot(m, side, equip, h.rx, side * h.ry, side * h.rz, h.scale);
        }
        // własna animacja uderzenia (niezależna od tego, co dostaje vanilla)
        if (hand == Hand.MAIN_HAND) {
            float real = p.getHandSwingProgress(tickDelta);
            float s = h.swingEnabled ? ownProgress(real, h.swingSpeed) : 0f;
            if (h.swingEnabled && s > 0f) {
                float g = (float) Math.sin(Math.sqrt(s) * Math.PI);        // 0 -> 1 -> 0
                float down = MathHelper.clamp(h.swingDown, 0f, 15f) / 15f;
                float fwd = MathHelper.clamp(h.swingForward, 0f, 15f) / 15f;
                m.translate(0f, -down * 1.2f * g, 0f);
                pivot(m, side, equip, -fwd * 90f * g, 0f, 0f, 1f + (h.swingScale - 1f) * g);
            }
        }

        // Vanilla (generyczny item) robi w renderFirstPersonItem: translate(o*n, m, f) zależne od zamachu oraz
        // przesunięcie w dół o 0.6*equip (opuszczanie po uderzeniu). Cofamy oba, dokładnie w tym samym układzie.
        boolean usingThis = p.isUsingItem() && p.getActiveHand() == hand;   // tarcza w drugiej ręce nie liczy się
        if (vanillaOff && !usingThis && !item.isOf(Items.CROSSBOW)) {
            double r = Math.sqrt(Math.max(0f, swingRaw));
            float n = (float) (-0.4 * Math.sin(r * Math.PI));
            float mm = (float) (0.2 * Math.sin(r * Math.PI * 2));
            float f = (float) (-0.2 * Math.sin(swingRaw * Math.PI));
            m.translate(-side * n, -mm, -f);
            m.translate(0f, 0.6f * equipRaw, 0f);
        }
    }

    /**
     * Obrót i skala wokół PRAWDZIWEGO punktu trzymania itemu. Vanilla po naszej transformacji przesuwa item do dłoni
     * o (±0.56, -0.52 - 0.6*equip, -0.72), więc pivot musi uwzględniać equip (opuszczanie itemu po uderzeniu).
     */
    private static void pivot(MatrixStack m, float side, float equip, float rx, float ry, float rz, float scale) {
        float px = side * 0.56f, py = -0.52f - 0.6f * equip, pz = -0.72f;
        m.translate(px, py, pz);
        m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(rx));
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(ry));
        m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(rz));
        m.scale(scale, scale, scale);
        m.translate(-px, -py, -pz);
    }
}
