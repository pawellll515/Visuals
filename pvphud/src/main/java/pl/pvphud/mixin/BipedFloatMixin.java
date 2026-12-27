package pl.pvphud.mixin;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.state.BipedEntityRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pl.pvphud.render.KillCrystals;
import pl.pvphud.render.KillHammer;
import pl.pvphud.render.KillRay;
import pl.pvphud.render.KillVan;
import pl.pvphud.render.KillCube;
import pl.pvphud.render.KillKnight;
import pl.pvphud.render.KillHole;
import pl.pvphud.render.KillAnvil;
import pl.pvphud.render.KillHands;
import pl.pvphud.render.KillDragon;
import pl.pvphud.render.KillUfo;
import pl.pvphud.render.KillReaper;

/**
 * Efekt kryształów: ręce i nogi unoszącego się ciała latają luźno na boki ("zero grawitacji").
 * Działa po ustawieniu kątów modelu (koniec setAngles), więc rękawy i spodnie, które kopiują transformacje, też to biorą.
 */
@Mixin(BipedEntityModel.class)
public abstract class BipedFloatMixin {
    @Shadow @Final public ModelPart rightArm;
    @Shadow @Final public ModelPart leftArm;
    @Shadow @Final public ModelPart rightLeg;
    @Shadow @Final public ModelPart leftLeg;

    @Inject(method = "setAngles(Lnet/minecraft/client/render/entity/state/BipedEntityRenderState;)V",
            at = @At("TAIL"), require = 0)
    private void pvphud$float(BipedEntityRenderState state, CallbackInfo ci) {
        if (!KillCrystals.isMarked(state)) return;
        if (KillCrystals.isHammer()) {                       // Ban Hammer: ręce w górę, próba utrzymania młota
            KillHammer.limbs(rightArm, leftArm, rightLeg, leftLeg);
            return;
        }
        if (KillCrystals.isUfo()) {
            KillUfo.limbs(rightArm, leftArm, rightLeg, leftLeg);
            return;
        }
        if (KillCrystals.isReaper()) {
            KillReaper.limbs(rightArm, leftArm, rightLeg, leftLeg);
            return;
        }
        if (KillCrystals.isDragon()) {
            KillDragon.limbs(rightArm, leftArm, rightLeg, leftLeg);
            return;
        }
        if (KillCrystals.isHands()) {
            KillHands.limbs(rightArm, leftArm, rightLeg, leftLeg);
            return;
        }
        if (KillCrystals.isAnvil()) {
            KillAnvil.limbs(rightArm, leftArm, rightLeg, leftLeg);
            return;
        }
        if (KillCrystals.isHole()) {
            KillHole.limbs(rightArm, leftArm, rightLeg, leftLeg);
            return;
        }
        if (KillCrystals.isKnight()) {
            KillKnight.limbs(rightArm, leftArm, rightLeg, leftLeg);
            return;
        }
        if (KillCrystals.isCube()) {
            KillCube.limbs(rightArm, leftArm, rightLeg, leftLeg);
            return;
        }
        if (KillCrystals.isVan()) {
            KillVan.limbs(rightArm, leftArm, rightLeg, leftLeg);
            return;
        }
        if (KillCrystals.isRay()) {
            KillRay.limbs(rightArm, leftArm);
            return;
        }
        float t = KillCrystals.floatTime();
        float u = KillCrystals.floatStrength();
        // w tym modelu prawa strona: dodatni roll = na zewnątrz, lewa: ujemny
        float ra = 0.9f + 0.5f * (float) Math.sin(t * 1.3f);
        float la = 0.9f + 0.5f * (float) Math.sin(t * 1.1f + 1.7f);
        float rl = 0.25f + 0.2f * (float) Math.sin(t * 1.2f + 2.1f);
        float ll = 0.25f + 0.2f * (float) Math.sin(t * 1.0f + 0.6f);
        rightArm.roll += u * ra;
        leftArm.roll -= u * la;
        rightLeg.roll += u * rl;
        leftLeg.roll -= u * ll;
        rightArm.pitch += u * 0.4f * (float) Math.sin(t * 0.9f + 0.4f);
        leftArm.pitch += u * 0.4f * (float) Math.sin(t * 0.8f + 2.5f);
    }
}
