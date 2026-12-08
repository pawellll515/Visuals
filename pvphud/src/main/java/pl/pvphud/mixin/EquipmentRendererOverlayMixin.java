package pl.pvphud.mixin;

import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.equipment.EquipmentRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pl.pvphud.hud.ArmorLayers;
import pl.pvphud.hud.HitColor;

/** Zbroja: dla rannego bytu podmienia warstwy "armor cutout" na takie z nakładką obrażeń. */
@Mixin(EquipmentRenderer.class)
public abstract class EquipmentRendererOverlayMixin {

    private static boolean loggedHead;

    @Inject(method = "render", at = @At("HEAD"), require = 0)
    private void pvphud$head(CallbackInfo ci) {
        if (HitColor.armorTint() && !loggedHead) {
            loggedHead = true;
            System.out.println("[PvpHUD] 2/3 EquipmentRenderer.render wywolany podczas rannego bytu");
        }
    }

    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true, require = 0)
    private VertexConsumerProvider pvphud$wrap(VertexConsumerProvider original) {
        if (!HitColor.armorTint()) return original;
        return layer -> original.getBuffer(ArmorLayers.map(layer));
    }
}
