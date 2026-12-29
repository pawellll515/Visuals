package pl.pvphud.mixin;

import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pl.pvphud.hud.HitColor;
import pl.pvphud.render.KillCrystals;

/** Zapamiętuje, czy aktualnie rysowany byt jest ranny (zbroja jest zgłaszana do kolejki synchronicznie w render). */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {

    private static final String RENDER =
            "render(Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;"
                    + "Lnet/minecraft/client/util/math/MatrixStack;"
                    + "Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;"
                    + "Lnet/minecraft/client/render/state/CameraRenderState;)V";

    @Inject(method = RENDER, at = @At("HEAD"), require = 0)
    private void pvphud$begin(LivingEntityRenderState state, MatrixStack matrices,
                              OrderedRenderCommandQueue queue, CameraRenderState camera, CallbackInfo ci) {
        KillCrystals.observe(this, state, camera);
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
        }
        pl.pvphud.cosmetic.Cosmetics.hideVanillaCape(state);
        HitColor.beginEntity(state.hurt);
    }

    @Inject(method = RENDER, at = @At("RETURN"), require = 0)
    private void pvphud$end(LivingEntityRenderState state, MatrixStack matrices,
                            OrderedRenderCommandQueue queue, CameraRenderState camera, CallbackInfo ci) {
        HitColor.endEntity();
        KillCrystals.endBody(matrices);
    }
}
