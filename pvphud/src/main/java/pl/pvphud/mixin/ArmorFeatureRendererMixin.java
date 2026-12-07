package pl.pvphud.mixin;

import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.ArmorFeatureRenderer;
import net.minecraft.client.render.entity.state.BipedEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pl.pvphud.hud.HitColor;

@Mixin(ArmorFeatureRenderer.class)
public abstract class ArmorFeatureRendererMixin {
    @Inject(method = "render", at = @At("HEAD"), require = 0)
    private void pvphud$beginArmor(MatrixStack matrices, VertexConsumerProvider consumers, int light,
                                   BipedEntityRenderState state, float limbAngle, float limbDistance,
                                   CallbackInfo ci) {
        HitColor.beginArmor(state.hurt);
    }

    @Inject(method = "render", at = @At("RETURN"), require = 0)
    private void pvphud$endArmor(MatrixStack matrices, VertexConsumerProvider consumers, int light,
                                 BipedEntityRenderState state, float limbAngle, float limbDistance,
                                 CallbackInfo ci) {
        HitColor.endArmor();
    }
}
