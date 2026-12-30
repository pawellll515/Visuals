package pl.pvphud.mixin;

import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pl.pvphud.hud.HitColor;
import pl.pvphud.render.KillCrystals;

/** Stan "ranny" dla HitColor oraz pozowanie i zanikanie ciała w kill efektach. */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {

    private static final String RENDER =
            "render(Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;"
                    + "Lnet/minecraft/client/util/math/MatrixStack;"
                    + "Lnet/minecraft/client/render/VertexConsumerProvider;I)V";

    @Inject(method = RENDER, at = @At("HEAD"), require = 0)
    private void pvphud$begin(LivingEntityRenderState state, MatrixStack matrices,
                              VertexConsumerProvider consumers, int light, CallbackInfo ci) {
        KillCrystals.observe(this, state, light);
        // zabity przez nas gracz: unosi się bez przechyłu śmierci (kill efekty)
        if (KillCrystals.applyBody(state.deathTime, state.x, state.y, state.z, matrices)) {
            state.deathTime = 0f;
            KillCrystals.hideLabel(state);
            KillCrystals.cleanBody(state);                       // czysty model: bez zbroi i przedmiotów, stojący, patrzy prosto
            KillCrystals.aimBody(state);                         // młot: obrót w jego stronę i patrzenie w górę
            KillCrystals.markState(state);
            if (KillCrystals.fading()) {                         // gra użyje przezroczystej warstwy jak dla niewidzialnych
                state.invisible = true;
                state.invisibleToPlayer = false;
            }
            KillCrystals.applyLimbs(state);
            if (KillCrystals.bodyCalm()) state.hurt = false;     // bez czerwonego błysku przez cały czas rozpływania
        } else {
            KillCrystals.markState(null);                        // ten sam obiekt stanu służy innym graczom
        }
        pl.pvphud.cosmetic.Cosmetics.hideVanillaCape(state);
        HitColor.beginEntity(state.hurt);
    }

    @ModifyArg(method = RENDER, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/render/entity/model/EntityModel;render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumer;III)V"),
            index = 4, require = 0)
    private int pvphud$fade(int color) {
        return KillCrystals.fadeColor(color);
    }

    @Inject(method = RENDER, at = @At("RETURN"), require = 0)
    private void pvphud$end(LivingEntityRenderState state, MatrixStack matrices,
                            VertexConsumerProvider consumers, int light, CallbackInfo ci) {
        HitColor.endEntity();
        KillCrystals.endBody(matrices);
    }
}
