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

    private static final ThreadLocal<Boolean> ENTITY_HURT =
            ThreadLocal.withInitial(() -> false);

    private static final ThreadLocal<ArrayDeque<Boolean>> HURT_STACK =
            ThreadLocal.withInitial(ArrayDeque::new);

    private static boolean loggedHurt;

    public static void beginEntity(boolean hurt) {
        if (hurt && !loggedHurt) {
            loggedHurt = true;
            System.out.println("[PvpHUD] 1/3 flaga hurt dziala (LivingEntityRendererMixin)");
        }
        HURT_STACK.get().push(ENTITY_HURT.get());
        ENTITY_HURT.set(hurt);
    }

    public static void endEntity() {
        ArrayDeque<Boolean> stack = HURT_STACK.get();

        if (stack.isEmpty()) {
            ENTITY_HURT.set(false);
            return;
        }

        ENTITY_HURT.set(stack.pop());

        if (stack.isEmpty()) {
            HURT_STACK.remove();
            ENTITY_HURT.remove();
        }
    }

    /** Do logów diagnostycznych. */
    public static String debugState() {
        return "hurt=" + ENTITY_HURT.get() + ", zbroja=" + ModConfig.I.hitColorArmorEnabled;
    }

    /** True, gdy aktualnie rysowany byt jest ranny i podświetlanie zbroi jest włączone. */
    public static boolean armorTint() {
        return Boolean.TRUE.equals(ENTITY_HURT.get()) && ModConfig.I.hitColorArmorEnabled;
    }

    /** Modele bez nakładki (UV domyślne) dostają nakładkę obrażeń, gdy byt jest ranny. */
    public static int armorOverlay(int original) {
        if (original == OverlayTexture.DEFAULT_UV && armorTint()) {
            return OverlayTexture.getUv(0.0F, true);
        }
        return original;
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
