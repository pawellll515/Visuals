package pl.pvphud.mixin;

import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pl.pvphud.render.KillCrystals;

/**
 * Efekt kryształów: serwer usuwa zabitego gracza po ok. 1 s, a ciało ma się rozpływać kilka sekund.
 * Wstrzymujemy więc usunięcie tego jednego bytu (KillCrystals sam go usunie po efekcie albo gdy gracz się odrodzi).
 */
@Mixin(ClientWorld.class)
public abstract class ClientWorldMixin {

    @Inject(method = "removeEntity(ILnet/minecraft/entity/Entity$RemovalReason;)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void pvphud$holdBody(int entityId, Entity.RemovalReason reason, CallbackInfo ci) {
        if (KillCrystals.holdRemoval(entityId)) ci.cancel();
    }

    @Inject(method = "addEntity(Lnet/minecraft/entity/Entity;)V", at = @At("HEAD"), require = 0)
    private void pvphud$spawned(Entity entity, CallbackInfo ci) {
        KillCrystals.onEntityAdded(entity.getUuid());
    }
}
