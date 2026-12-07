package pl.pvphud.mixin;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.entity.equipment.EquipmentRenderer;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pl.pvphud.hud.HitColor;

/**
 * Zbroja w vanilla jest rysowana warstwą "armor cutout", która w ogóle nie ma nakładki obrażeń
 * (dlatego sama zmiana UV nic nie dawała). Gdy byt jest ranny, podmieniamy warstwę na
 * "entity cutout", która nakładkę obsługuje, i podajemy UV obrażeń.
 */
@Mixin(EquipmentRenderer.class)
public abstract class EquipmentRendererOverlayMixin {

    private static boolean loggedHead;
    private static boolean loggedLayer;
    private static boolean loggedOverlay;

    @Inject(method = "render", at = @At("HEAD"), require = 0)
    private void pvphud$head(CallbackInfo ci) {
        if (HitColor.armorTint() && !loggedHead) {
            loggedHead = true;
            System.out.println("[PvpHUD] 2/3 EquipmentRenderer.render wywolany podczas rannego bytu");
        }
    }

    @Redirect(
            method = "render",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/render/RenderLayer;getArmorCutoutNoCull(Lnet/minecraft/util/Identifier;)Lnet/minecraft/client/render/RenderLayer;"),
            require = 0
    )
    private RenderLayer pvphud$armorLayer(Identifier texture) {
        if (HitColor.armorTint()) {
            if (!loggedLayer) {
                loggedLayer = true;
                System.out.println("[PvpHUD] zbroja: warstwa z nakladka obrazen aktywna");
            }
            return RenderLayer.getEntityCutoutNoCull(texture);
        }
        return RenderLayer.getArmorCutoutNoCull(texture);
    }

    @ModifyArg(
            method = "render",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/model/Model;render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumer;II)V"),
            index = 3,
            require = 0
    )
    private int pvphud$armorOverlay4(int overlay) {
        return pvphud$ov(overlay);
    }

    @ModifyArg(
            method = "render",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/model/Model;render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumer;III)V"),
            index = 3,
            require = 0
    )
    private int pvphud$armorOverlay5(int overlay) {
        return pvphud$ov(overlay);
    }

    private static int pvphud$ov(int overlay) {
        if (!loggedOverlay) {
            loggedOverlay = true;
            System.out.println("[PvpHUD] zbroja: nakladka UV aktywna");
        }
        return HitColor.armorOverlay(overlay);
    }
}
