package pl.pvphud.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pl.pvphud.hud.Fx;

/**
 * Drugi, niezależny od sieci punkt wykrywania śmierci: gra po odebraniu pakietu statusu 3 wywołuje na kliencie
 * LivingEntity.handleStatus(3). Działa w głównym wątku, więc nie trzeba pilnować wątków.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityStatusMixin {
    private static boolean pvphud$logged;

    @Inject(method = "handleStatus(B)V", at = @At("HEAD"), require = 0)
    private void pvphud$status(byte status, CallbackInfo ci) {
        if (status != 3) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.world == null) return;
        Entity self = (Entity) (Object) this;
        if (mc.world.getEntityById(self.getId()) != self) return;          // tylko byty klienta
        if (!pvphud$logged) {
            pvphud$logged = true;
            System.out.println("[PvpHUD kill] hook handleStatus działa");
        }
        if (self instanceof PlayerEntity) Fx.onDeathPacket(self);
    }
}
