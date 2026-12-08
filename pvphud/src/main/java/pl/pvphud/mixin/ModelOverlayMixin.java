package pl.pvphud.mixin;

import net.minecraft.client.model.Model;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import pl.pvphud.hud.HitColor;

/** Model rysowany bez nakładki obrażeń (zbroja) dostaje ją, gdy aktualny byt jest ranny. */
@Mixin(Model.class)
public abstract class ModelOverlayMixin {

    @ModifyVariable(
            method = "render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumer;II)V",
            at = @At("HEAD"), argsOnly = true, ordinal = 1, require = 0)
    private int pvphud$overlay4(int overlay) {
        return HitColor.armorOverlay(overlay);
    }

    @ModifyVariable(
            method = "render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumer;III)V",
            at = @At("HEAD"), argsOnly = true, ordinal = 1, require = 0)
    private int pvphud$overlay5(int overlay) {
        return HitColor.armorOverlay(overlay);
    }
}
