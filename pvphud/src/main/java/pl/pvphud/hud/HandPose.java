package pl.pvphud.hud;

import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.math.RotationAxis;
import pl.pvphud.ModConfig;

/** Przekształcenie itemu w ręce: przesunięcie, obrót i skala wokół typowego punktu trzymania przedmiotu. */
public final class HandPose {
    private HandPose() {}

    public static void apply(PlayerEntity p, Hand hand, MatrixStack m) {
        ModConfig k = ModConfig.I;
        if (!k.hudEnabled) return;
        Arm main = p.getMainArm();
        Arm arm = hand == Hand.MAIN_HAND ? main : main.getOpposite();
        ModConfig.HandCfg h = arm == Arm.RIGHT ? k.handRight : k.handLeft;
        if (h == null || !h.enabled) return;
        float side = arm == Arm.RIGHT ? 1f : -1f;
        m.translate(h.x, h.y, h.z);
        m.translate(side * 0.56f, -0.52f, -0.72f);
        m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(h.rx));
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(h.ry));
        m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(h.rz));
        m.scale(h.scale, h.scale, h.scale);
        m.translate(-side * 0.56f, 0.52f, 0.72f);
    }
}
