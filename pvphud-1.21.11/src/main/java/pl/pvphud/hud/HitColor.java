package pl.pvphud.hud;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import pl.pvphud.ModConfig;

import java.lang.reflect.Field;
import java.util.ArrayDeque;

public final class HitColor {
    private HitColor() {}

    private static final int VANILLA = 0xB2FF0000;

    private static Field textureField;
    private static boolean failed;
    private static int applied = Integer.MIN_VALUE;

    // Rysowanie bytów odbywa się na jednym wątku renderującym, więc zwykłe pola i mały stos wystarczą.
    // Wcześniej każdy rysowany byt wołał kilka razy ThreadLocal i ArrayDeque (a armorTint() robiło to dla każdej części modelu).
    private static boolean entityHurt;
    private static final boolean[] hurtStack = new boolean[32];
    private static int hurtSp;

    private static boolean loggedHurt;

    public static void beginEntity(boolean hurt) {
        if (hurt && !loggedHurt) {
            loggedHurt = true;
            System.out.println("[PvpHUD] 1/3 flaga hurt dziala (LivingEntityRendererMixin)");
        }
        if (hurtSp < hurtStack.length) hurtStack[hurtSp] = entityHurt;
        hurtSp++;
        entityHurt = hurt;
    }

    public static void endEntity() {
        if (hurtSp <= 0) {
            hurtSp = 0;
            entityHurt = false;
            return;
        }
        hurtSp--;
        entityHurt = hurtSp > 0 && hurtSp < hurtStack.length && hurtStack[hurtSp];
    }

    /** Do logów diagnostycznych. */
    public static String debugState() {
        return "hurt=" + entityHurt + ", zbroja=" + ModConfig.I.hitColorArmorEnabled;
    }

    /** True, gdy aktualnie rysowany byt jest ranny i podświetlanie zbroi jest włączone. */
    public static boolean armorTint() {
        return entityHurt && ModConfig.I.hitColorArmorEnabled;
    }

    /**
     * Kolor wierzchołków zbroi po trafieniu: zbroja nie ma nakładki obrażeń, ale respektuje kolor modelu
     * (tak jak farbowanie), więc mnożymy go przez kolor trafienia (własny albo vanilla czerwony) z siłą = krycie.
     */
    public static int armorColor(int base) {
        ModConfig k = ModConfig.I;
        int tint = k.hitColorEnabled ? k.hitColor : 0xFFFF0000;
        // "Krycie" jak w nakładce obrażeń: to ile ORYGINALNEJ tekstury zostaje (1 = brak koloru, 0.1 = prawie sam kolor).
        // Siła koloru trafienia to więc 1 - krycie (vanilla: alfa 0.7 -> 30% koloru).
        float keep = k.hitColorEnabled ? Math.max(0f, Math.min(1f, k.hitOpacity)) : 0.7f;
        float o = 1f - keep;

        int a = base >>> 24;
        int r = mul((base >> 16) & 255, (tint >> 16) & 255, o);
        int g = mul((base >> 8) & 255, (tint >> 8) & 255, o);
        int b = mul(base & 255, tint & 255, o);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static int mul(int c, int t, float o) {
        return Math.max(0, Math.min(255, Math.round(c * ((1f - o) + o * t / 255f))));
    }

    public static void apply(MinecraftClient mc) {
        if (failed || mc.gameRenderer == null) return;

        ModConfig k = ModConfig.I;

        int want = VANILLA;

        if (k.hitColorEnabled) {
            int alpha = Math.max(0, Math.min(255,
                    (int) (k.hitOpacity * 255f)));

            want = (alpha << 24) | (k.hitColor & 0xFFFFFF);
        }

        if (want == applied) return;

        try {
            OverlayTexture overlay = mc.gameRenderer.getOverlayTexture();

            if (textureField == null) {
                for (Field f : OverlayTexture.class.getDeclaredFields()) {
                    if (NativeImageBackedTexture.class.isAssignableFrom(f.getType())) {
                        f.setAccessible(true);
                        textureField = f;
                        break;
                    }
                }
            }

            if (textureField == null) {
                failed = true;
                return;
            }

            NativeImageBackedTexture texture =
                    (NativeImageBackedTexture) textureField.get(overlay);

            NativeImage image = texture.getImage();

            if (image == null) return;

            for (int y = 0; y < 8; y++) {
                for (int x = 0; x < 16; x++) {
                    image.setColorArgb(x, y, want);
                }
            }

            texture.upload();
            applied = want;

        } catch (Throwable t) {
            failed = true;
            System.err.println("[PvpHUD] HitColor error: " + t);
        }
    }
}
