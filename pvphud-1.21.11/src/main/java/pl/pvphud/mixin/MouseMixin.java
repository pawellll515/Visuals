package pl.pvphud.mixin;

import net.minecraft.client.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.Coerce;
import pl.pvphud.hud.ClickStats;

import java.lang.reflect.Method;

@Mixin(Mouse.class)
public abstract class MouseMixin {

    private static Method pvphud$buttonGetter;
    private static boolean pvphud$failed;

    /** 1.21.9+: onMouseButton(long window, MouseInput input, int action). Przycisk czytamy z MouseInput przez refleksję. */
    @Inject(method = "onMouseButton", at = @At("HEAD"), require = 0)
    private void pvphud$click(long window, @Coerce Object input, int action, CallbackInfo ci) {
        if (action != 1 || pvphud$failed) return;
        try {
            if (pvphud$buttonGetter == null) pvphud$buttonGetter = input.getClass().getMethod("button");
            ClickStats.press((Integer) pvphud$buttonGetter.invoke(input));
        } catch (Throwable t) {
            pvphud$failed = true;
        }
    }
}
