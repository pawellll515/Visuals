package pl.pvphud.mixin;

import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.PlayerHeldItemFeatureRenderer;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Arm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pl.pvphud.hud.HitColor;

@Mixin(PlayerHeldItemFeatureRenderer.class)
public abstract class PlayerHeldItemFeatureRendererMixin {
    @Inject(method = "renderItem", at = @At("HEAD"), require = 0)
    private void pvphud$beginItems(PlayerEntityRenderState state, ItemRenderState itemState, Arm arm,
                                   MatrixStack matrices, VertexConsumerProvider consumers, int light,
                                   CallbackInfo ci) {
        HitColor.beginItems(state.hurt);
    }

    @Inject(method = "renderItem", at = @At("RETURN"), require = 0)
    private void pvphud$endItems(PlayerEntityRenderState state, ItemRenderState itemState, Arm arm,
                                 MatrixStack matrices, VertexConsumerProvider consumers, int light,
                                 CallbackInfo ci) {
        HitColor.endItems();
    }
}
