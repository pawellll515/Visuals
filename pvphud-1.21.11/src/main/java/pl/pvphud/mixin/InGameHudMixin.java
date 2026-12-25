package pl.pvphud.mixin;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pl.pvphud.ModConfig;
import pl.pvphud.hud.Fx;

@Mixin(InGameHud.class)
public abstract class InGameHudMixin {

    /** Ukrywa vanilla ikony efektów w prawym górnym rogu. require = 0: gdyby metoda się nie zgadzała, gra się nie wywali. */
    @Inject(method = "renderStatusEffectOverlay", at = @At("HEAD"), cancellable = true, require = 0)
    private void pvphud$hideVanillaEffects(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
        ModConfig k = ModConfig.I;
        if (k.hudEnabled && k.hideVanillaEffects) ci.cancel();
    }

    /** Napisy na ekranie: część serwerów tylko tak informuje o zabójstwie. */
    @Inject(method = "setTitle", at = @At("HEAD"), require = 0)
    private void pvphud$title(Text title, CallbackInfo ci) {
        if (title != null) Fx.onTitle(title.getString(), false);
    }

    @Inject(method = "setSubtitle", at = @At("HEAD"), require = 0)
    private void pvphud$subtitle(Text subtitle, CallbackInfo ci) {
        if (subtitle != null) Fx.onTitle(subtitle.getString(), true);
    }
}
