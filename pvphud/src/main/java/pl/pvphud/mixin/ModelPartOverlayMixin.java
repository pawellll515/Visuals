package pl.pvphud.mixin;

import net.minecraft.client.model.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import pl.pvphud.hud.HitColor;

/**
 * Zmienia overlay na najniższym poziomie renderowania części modeli.
 * Dzięki temu obejmuje również modele zbroi, które nie przechodzą
 * przez Model.render() w każdej ścieżce renderowania.
 */
@Mixin(ModelPart.class)
public abstract class ModelPartOverlayMixin {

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
