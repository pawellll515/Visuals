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
        HitColor.beginEntity(state.hurt);
    }

    @Inject(method = RENDER, at = @At("RETURN"), require = 0)
    private void pvphud$end(LivingEntityRenderState state, MatrixStack matrices,
                            OrderedRenderCommandQueue queue, CameraRenderState camera, CallbackInfo ci) {
        HitColor.endEntity();
    }
}
