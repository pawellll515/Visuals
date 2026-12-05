package pl.pvphud.mixin;

import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pl.pvphud.hud.HandPose;

/** Ułożenie itemów w 1. osobie + własna animacja uderzenia. Osobny plik konfiguracji mixinów, "required": false. */
@Mixin(HeldItemRenderer.class)
public abstract class HeldItemRendererMixin {

    @Inject(method = "renderFirstPersonItem", at = @At("HEAD"), require = 0)
    private void pvphud$pre(AbstractClientPlayerEntity player, float tickDelta, float pitch, Hand hand,
                            float swingProgress, ItemStack item, float equipProgress, MatrixStack matrices,
                            VertexConsumerProvider vertexConsumers, int light, CallbackInfo ci) {
        matrices.push();
        HandPose.vanillaOff = HandPose.swingActive(item, hand);
        HandPose.apply(player, hand, item, tickDelta, equipProgress, matrices);
    }

    @Inject(method = "renderFirstPersonItem", at = @At("RETURN"), require = 0)
    private void pvphud$post(AbstractClientPlayerEntity player, float tickDelta, float pitch, Hand hand,
                             float swingProgress, ItemStack item, float equipProgress, MatrixStack matrices,
                             VertexConsumerProvider vertexConsumers, int light, CallbackInfo ci) {
        HandPose.vanillaOff = false;
        matrices.pop();
    }

    /** Vanilla zamach itemu (przechył + ruch) jest pomijany, gdy działa własna animacja. */
    @Inject(method = "applySwingOffset", at = @At("HEAD"), cancellable = true, require = 0)
    private void pvphud$noVanillaSwing(MatrixStack matrices, Arm arm, float swingProgress, CallbackInfo ci) {
        if (HandPose.vanillaOff) ci.cancel();
    }

    /** Vanilla opuszczanie itemu po uderzeniu (reequip) też wyłączone: jedyny float tej metody to equipProgress. */
    @ModifyVariable(method = "applyEquipOffset", at = @At("HEAD"), argsOnly = true, require = 0)
    private float pvphud$noEquipDip(float equipProgress) {
        return HandPose.vanillaOff ? 0f : equipProgress;
    }
}
