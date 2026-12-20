package pl.pvphud.mixin;

import net.minecraft.client.model.Model;
import net.minecraft.client.render.RenderLayer;

import net.minecraft.client.render.command.ModelCommandRenderer;
import net.minecraft.client.render.command.OrderedRenderCommandQueueImpl;
import net.minecraft.client.render.command.RenderCommandQueue;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pl.pvphud.hud.ArmorTint;

@Mixin(OrderedRenderCommandQueueImpl.class)
public abstract class ArmorTintOrderedMixin {

    @Inject(method = "submitModel", at = @At("HEAD"), cancellable = true, require = 0)
    private <S> void pvphud$armor(Model<? super S> model, S state, MatrixStack matrices, RenderLayer layer,
                                  int light, int overlay, int color, Sprite sprite, int outline,
                                  ModelCommandRenderer.CrumblingOverlayCommand crumbling, CallbackInfo ci) {
        if (ArmorTint.tint((RenderCommandQueue) (Object) this, model, state, matrices, layer, light, overlay,
                color, sprite, outline, crumbling)) {
            ci.cancel();
        }
    }
}
