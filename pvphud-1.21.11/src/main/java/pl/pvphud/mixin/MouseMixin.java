package pl.pvphud.mixin;

import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pl.pvphud.hud.ClickStats;

/**
 * CPS: gra wywołuje KeyBinding.onKeyPressed przy KAŻDYM wciśnięciu przycisku myszy,
 * więc łapiemy tu zdarzenia (zamiast Mouse.onMouseButton, którego sygnatura zmieniła się w 1.21.9).
 */
@Mixin(KeyBinding.class)
public abstract class MouseMixin {

    @Inject(method = "onKeyPressed", at = @At("HEAD"), require = 0)
    private static void pvphud$press(InputUtil.Key key, CallbackInfo ci) {
        if (key.getCategory() == InputUtil.Type.MOUSE) ClickStats.press(key.getCode());
    }
}
