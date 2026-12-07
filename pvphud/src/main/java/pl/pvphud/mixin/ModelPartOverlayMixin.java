
package pl.pvphud.mixin;

import net.minecraft.client.model.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import pl.pvphud.hud.HitColor;

@Mixin(ModelPart.class)
public abstract class ModelPartOverlayMixin {

    // Standardowe renderowanie części modelu
    @ModifyVariable(
            method = "render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumer;II)V",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 1,
            require = 0
    )
    private int pvphud$armorOverlay(int overlay) {
        return HitColor.armorOverlay(overlay);
    }

    // Renderowanie modelu z dodatkowymi parametrami koloru
    @ModifyVariable(
            method = "render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumer;IIFFFF)V",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 1,
            require = 0
    )
    private int pvphud$armorOverlayColored(int overlay) {
        return HitColor.armorOverlay(overlay);
    }
}
