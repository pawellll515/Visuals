package pl.pvphud.hud;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import pl.pvphud.ModConfig;

import java.lang.reflect.Field;

/**
 * Kolor podświetlenia po trafieniu. Gra maluje ranną postać z małej tekstury (OverlayTexture),
 * więc podmieniamy w niej piksele "obrażeń". Pole znajdujemy po TYPIE, nie po nazwie.
 * Uwaga: dotyczy każdego trafionego bytu, nie tylko graczy. Przy jakimkolwiek błędzie funkcja się sama wyłącza.
 */
public final class HitColor {
    private HitColor() {}

    private static final int VANILLA = 0xB2FF0000;
    private static Field field;
    private static boolean failed;
    private static int applied = VANILLA;
    private static final ThreadLocal<Boolean> ARMOR_HURT = ThreadLocal.withInitial(() -> false);
    private static final ThreadLocal<Boolean> ITEMS_HURT = ThreadLocal.withInitial(() -> false);

    /** Kontekst renderowania zbroi: overlay jest aktywny tylko podczas animacji otrzymania obrażeń. */
    public static void beginArmor(boolean hurt) {
        ARMOR_HURT.set(hurt && ModConfig.I.hitColorEnabled && ModConfig.I.hitColorArmorEnabled);
    }

    public static void endArmor() {
        ARMOR_HURT.set(false);
    }

    /** Kontekst renderowania przedmiotów trzymanych przez renderowanego gracza. */
    public static void beginItems(boolean hurt) {
        ITEMS_HURT.set(hurt && ModConfig.I.hitColorEnabled && ModConfig.I.hitColorItemsEnabled);
    }

    public static void endItems() {
        ITEMS_HURT.set(false);
    }

    public static int armorOverlay(int original) {
        return ARMOR_HURT.get() ? OverlayTexture.getUv(0.0F, true) : original;
    }

    public static int itemOverlay(int original) {
        return ITEMS_HURT.get() ? OverlayTexture.getUv(0.0F, true) : original;
    }

    public static void apply(MinecraftClient mc) {
        if (failed || mc.gameRenderer == null) return;
        ModConfig k = ModConfig.I;
        int want = VANILLA;
        if (k.hitColorEnabled) {
            int a = Math.max(0, Math.min(255, (int) (k.hitOpacity * 255f)));
            want = (a << 24) | (k.hitColor & 0xFFFFFF);
        }
        if (want == applied) return;
        try {
            OverlayTexture ot = mc.gameRenderer.getOverlayTexture();
            if (field == null) {
                for (Field f : OverlayTexture.class.getDeclaredFields()) {
                    if (f.getType() == NativeImageBackedTexture.class) {
                        f.setAccessible(true);
                        field = f;
                    }
                }
            }
            if (field == null) {
                failed = true;
                return;
            }
            NativeImageBackedTexture tex = (NativeImageBackedTexture) field.get(ot);
            NativeImage img = tex.getImage();
            if (img == null) return;
            for (int y = 0; y < 8; y++) {
                for (int x = 0; x < 16; x++) img.setColorArgb(x, y, want);
            }
            tex.upload();
            applied = want;
        } catch (Throwable t) {
            failed = true;
            System.err.println("[pvphud] kolor trafienia wyłączony: " + t);
        }
    }
}
