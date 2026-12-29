package pl.pvphud.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.EntityStatusS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pl.pvphud.hud.Fx;

/**
 * Wykrywanie zabójstwa w multiplayerze: serwer wysyła pakiet statusu 3 (śmierć) dla każdego umierającego bytu.
 * Działa tak samo na każdym serwerze, nie wymaga ustawień.
 */
@Mixin(ClientPlayNetworkHandler.class)
public abstract class ClientPlayNetworkHandlerMixin {
    private static boolean pvphud$logged;

    @Inject(method = "onEntityStatus(Lnet/minecraft/network/packet/s2c/play/EntityStatusS2CPacket;)V",
            at = @At("HEAD"), require = 0)
    private void pvphud$death(EntityStatusS2CPacket packet, CallbackInfo ci) {
        MinecraftClient mc = MinecraftClient.getInstance();
        // pakiet jest najpierw odbierany w wątku sieci, a potem przekładany do głównego: liczymy tylko ten drugi raz
        if (mc == null || !mc.isOnThread() || mc.world == null) return;
        if (!pvphud$logged) {
            pvphud$logged = true;
            System.out.println("[PvpHUD kill] hook pakietu statusu działa");
        }
        if (packet.getStatus() != 3) return;
        Fx.onDeathPacket(packet.getEntity(mc.world));
    }
}
