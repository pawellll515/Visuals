
package pl.pvphud.mixin;

import net.minecraft.client.render.entity.equipment.EquipmentRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import pl.pvphud.hud.HitColor;

@Mixin(EquipmentRenderer.class)
public abstract class EquipmentRendererOverlayMixin {

    private static boolean logged4;
    private static boolean logged5;
    private static boolean loggedTexture4;
    private static boolean loggedTexture5;

    @ModifyArg(
            method = "render(Lnet/minecraft/client/render/entity/equipment/EquipmentModel$LayerType;Lnet/minecraft/registry/RegistryKey;Lnet/minecraft/client/model/Model;Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/model/Model;render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumer;II)V"
            ),
            index = 3,
            require = 0
    )
    private int pvphud$armorOverlay4(int overlay) {
        if (!logged4) {
            logged4 = true;
            System.out.println("[PvpHUD] ZADZIALAL wariant 4 argumenty");
        }
        return HitColor.armorOverlay(overlay);
    }

    @ModifyArg(
            method = "render(Lnet/minecraft/client/render/entity/equipment/EquipmentModel$LayerType;Lnet/minecraft/registry/RegistryKey;Lnet/minecraft/client/model/Model;Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/model/Model;render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumer;III)V"
            ),
            index = 3,
            require = 0
    )
    private int pvphud$armorOverlay5(int overlay) {
        if (!logged5) {
            logged5 = true;
            System.out.println("[PvpHUD] ZADZIALAL wariant 5 argumentow");
        }
        return HitColor.armorOverlay(overlay);
    }

    @ModifyArg(
            method = "render(Lnet/minecraft/client/render/entity/equipment/EquipmentModel$LayerType;Lnet/minecraft/registry/RegistryKey;Lnet/minecraft/client/model/Model;Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;ILnet/minecraft/util/Identifier;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/model/Model;render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumer;II)V"
            ),
            index = 3,
            require = 0
    )
    private int pvphud$armorOverlayWithTexture4(int overlay) {
        if (!loggedTexture4) {
            loggedTexture4 = true;
            System.out.println("[PvpHUD] ZADZIALAL wariant z tekstura - 4 argumenty");
        }
        return HitColor.armorOverlay(overlay);
    }

    @ModifyArg(
            method = "render(Lnet/minecraft/client/render/entity/equipment/EquipmentModel$LayerType;Lnet/minecraft/registry/RegistryKey;Lnet/minecraft/client/model/Model;Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;ILnet/minecraft/util/Identifier;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/model/Model;render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumer;III)V"
            ),
            index = 3,
            require = 0
    )
    private int pvphud$armorOverlayWithTexture5(int overlay) {
        if (!loggedTexture5) {
            loggedTexture5 = true;
            System.out.println("[PvpHUD] ZADZIALAL wariant z tekstura - 5 argumentow");
        }
        return HitColor.armorOverlay(overlay);
    }
}
