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

    private static long previewAt;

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

    /** Podgląd uderzenia z edytora: sztuczny postęp zamachu przez pół sekundy. */
    public static void startPreview() {
        previewAt = System.currentTimeMillis();
    }

    private static float swing(float real) {
        if (previewAt > 0) {
            float t = (System.currentTimeMillis() - previewAt) / 500f;
            if (t < 1f) return t;
            previewAt = 0;
        }
        return real;
    }

    /** Zmiana tempa zamachu: osobno faza w dół (pierwsza połowa) i powrót w górę (druga połowa). */
    public static float modSwing(float real) {
        float s = swing(real);
        if (s <= 0f || s >= 1f) return s;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || !ModConfig.I.hudEnabled) return s;
        ModConfig.HandCfg h = ModConfig.I.poses.get(category(mc.player.getMainHandStack()));
        if (h == null || !h.swingEnabled) return s;
        float down = Math.max(0.05f, h.speedDown), up = Math.max(0.05f, h.speedUp);
        if (s < 0.5f) return 0.5f * (float) Math.pow(s / 0.5f, 1.0 / down);
        return 0.5f + 0.5f * (float) Math.pow((s - 0.5f) / 0.5f, 1.0 / up);
    }

    public static void apply(PlayerEntity p, Hand hand, ItemStack item, float swingRaw, MatrixStack m) {
        ModConfig k = ModConfig.I;
        if (!k.hudEnabled || item.isEmpty() || item.isOf(Items.FILLED_MAP)) return;
        ModConfig.HandCfg h = k.poses.get(category(item));
        if (h == null) return;

        Arm main = p.getMainArm();
        Arm arm = hand == Hand.MAIN_HAND ? main : main.getOpposite();
        float side = arm == Arm.RIGHT ? 1f : -1f;

        if (h.enabled) {
            m.translate(side * h.x, h.y, h.z);
            pivot(m, side, h.rx, side * h.ry, side * h.rz, h.scale);
        }
        float s = swing(swingRaw);
        if (h.swingEnabled && s > 0f && s < 1f) {
            float c = (float) Math.sin(MathHelper.clamp(s, 0f, 1f) * Math.PI);
            m.translate(side * h.swingX * c, h.swingY * c, h.swingZ * c);
            float sc = 1f + (h.swingScale - 1f) * c;
            pivot(m, side, h.swingRx * c, side * h.swingRy * c, side * h.swingRz * c, sc);
        }
    }

    /** Obrót i skala wokół typowego punktu trzymania itemu (a nie wokół kamery). */
    private static void pivot(MatrixStack m, float side, float rx, float ry, float rz, float scale) {
        m.translate(side * 0.56f, -0.52f, -0.72f);
        m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(rx));
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(ry));
        m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(rz));
        m.scale(scale, scale, scale);
        m.translate(-side * 0.56f, 0.52f, 0.72f);
    }
}
