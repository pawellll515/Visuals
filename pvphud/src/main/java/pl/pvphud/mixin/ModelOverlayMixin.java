
package pl.pvphud.mixin;

import net.minecraft.client.model.Model;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import pl.pvphud.hud.HitColor;

@Mixin(Model.class)
public abstract class ModelOverlayMixin {

    @ModifyVariable(
            method = "render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumer;II)V",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 1,
            require = 0
    )
    private int pvphud$armorOverlay4(int overlay) {
        return HitColor.armorOverlay(overlay);
    }

    @ModifyVariable(
            method = "render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumer;III)V",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 1,
            require = 0
    )
    private int pvphud$armorOverlay5(int overlay) {
        return HitColor.armorOverlay(overlay);
    }
}
