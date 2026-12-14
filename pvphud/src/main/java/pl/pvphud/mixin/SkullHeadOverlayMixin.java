package pl.pvphud.mixin;

import net.minecraft.client.render.block.entity.SkullBlockEntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import pl.pvphud.hud.HitColor;

/** Nakładka trafienia dla wszystkich modeli główek/czaszek renderowanych jako wyposażenie. */
@Mixin(SkullBlockEntityRenderer.class)
public abstract class SkullHeadOverlayMixin {

    @ModifyArg(
            method = "renderSkull",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/model/Model;render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumer;II)V"
            ),
            index = 3,
            require = 0
    )
    private static int pvphud$headOverlay4(int overlay) {
        return HitColor.armorOverlay(overlay);
    }

    @ModifyArg(
            method = "renderSkull",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/model/Model;render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumer;III)V"
            ),
            index = 3,
            require = 0
    )
    private static int pvphud$headOverlay5(int overlay) {
        return HitColor.armorOverlay(overlay);
    }
    @ModifyArg(
            method = "renderSkull",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/render/block/entity/SkullBlockEntityModel;render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumer;II)V"
            ),
            index = 3,
            require = 0
    )
    private static int pvphud$skullModelOverlay4(int overlay) {
        return HitColor.armorOverlay(overlay);
    }

    @ModifyArg(
            method = "renderSkull",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/render/block/entity/SkullBlockEntityModel;render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumer;III)V"
            ),
            index = 3,
            require = 0
    )
    private static int pvphud$skullModelOverlay5(int overlay) {
        return HitColor.armorOverlay(overlay);
    }

}
