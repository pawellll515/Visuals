package pl.pvphud.mixin;

import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import pl.pvphud.hud.HitColor;

@Mixin(ItemRenderState.class)
public abstract class ItemRenderStateMixin {
    @ModifyVariable(method = "render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;II)V",
            at = @At("HEAD"), argsOnly = true, ordinal = 1, require = 0)
    private int pvphud$itemOverlay(int overlay) {
        return HitColor.itemOverlay(overlay);
    }
}
