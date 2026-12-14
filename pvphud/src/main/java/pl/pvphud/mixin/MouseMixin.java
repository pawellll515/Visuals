package pl.pvphud.mixin;

import net.minecraft.client.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pl.pvphud.hud.ClickStats;

@Mixin(Mouse.class)
public abstract class MouseMixin {

    /** Łapie KAŻDE kliknięcie z zdarzenia myszy (a nie stan co klatkę), więc CPS jest dokładne. */
    @Inject(method = "onMouseButton", at = @At("HEAD"), require = 0)
    private void pvphud$click(long window, int button, int action, int mods, CallbackInfo ci) {
        if (action == 1) ClickStats.press(button);
    }
}
