package pl.pvphud.mixin;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.entity.equipment.EquipmentRenderer;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pl.pvphud.hud.HitColor;

/**
 * Zbroja: warstwa "armor cutout" nie ma nakładki obrażeń. Dla rannego bytu używamy warstwy
 * "entity cutout no cull" (ma nakładkę) i UV obrażeń zamiast DEFAULT_UV.
 */
@Mixin(EquipmentRenderer.class)
public abstract class EquipmentRendererOverlayMixin {

    private static boolean loggedLayer;
    private static int enteredLogs;
    private static int layerSeen;

    @Inject(method = "render", at = @At("HEAD"), require = 0)
    private void pvphud$head(CallbackInfo ci) {
        if (enteredLogs < 4 && (HitColor.armorTint() || enteredLogs == 0)) {
            enteredLogs++;
            System.out.println("[PvpHUD] 2/3 EquipmentRenderer.render wywolany (" + HitColor.debugState() + ")");
        }
    }

    @Redirect(
            method = "render",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/render/RenderLayers;armorCutoutNoCull(Lnet/minecraft/util/Identifier;)Lnet/minecraft/client/render/RenderLayer;"),
            require = 0
    )
    private RenderLayer pvphud$layer(Identifier texture) {
        if (layerSeen < 2) {
            layerSeen++;
            System.out.println("[PvpHUD] redirect warstwy dotarl (" + HitColor.debugState() + ")");
        }
        if (HitColor.armorTint()) {
            if (!loggedLayer) {
                loggedLayer = true;
                System.out.println("[PvpHUD] 3/3 zbroja: warstwa z nakladka obrazen aktywna");
            }
            return RenderLayers.entityCutoutNoCull(texture);
        }
        return RenderLayers.armorCutoutNoCull(texture);
    }

    @Redirect(
            method = "render",
            at = @At(value = "FIELD", target = "Lnet/minecraft/client/render/OverlayTexture;DEFAULT_UV:I"),
            require = 0
    )
    private int pvphud$overlay() {
        return HitColor.armorTint() ? OverlayTexture.getUv(0.0F, true) : OverlayTexture.DEFAULT_UV;
    }
}
