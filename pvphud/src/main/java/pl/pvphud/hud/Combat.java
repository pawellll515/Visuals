package pl.pvphud.hud;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import pl.pvphud.ModConfig;

/** Dystans ostatniego uderzenia i combo. Wszystko liczone po stronie klienta z twoich własnych trafień. */
public final class Combat {
    private Combat() {}

    public static float lastDist;
    public static long lastDistMs;
    public static int combo;

    private static long lastHitMs;
    private static int lastTargetId = -1;
    private static int lastHurt;

    /** Wywoływane przy uderzeniu gracza. Dystans = od oczu do najbliższego punktu hitboxu celu. */
    public static void onHit(PlayerEntity me, Entity target) {
        long now = System.currentTimeMillis();
        Box b = target.getBoundingBox();
        Vec3d eye = me.getEyePos();
        double dx = eye.x - MathHelper.clamp(eye.x, b.minX, b.maxX);
        double dy = eye.y - MathHelper.clamp(eye.y, b.minY, b.maxY);
        double dz = eye.z - MathHelper.clamp(eye.z, b.minZ, b.maxZ);
        lastDist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        lastDistMs = now;

        long window = (long) (ModConfig.I.comboTimeout * 1000f);
        if (now - lastHitMs > window || target.getId() != lastTargetId) combo = 0;
        combo++;
        lastHitMs = now;
        lastTargetId = target.getId();
    }

    /** Co klatkę: reset combo po czasie albo gdy to ciebie trafiono. */
    public static void tick(MinecraftClient mc) {
        if (mc.player == null) return;
        int h = mc.player.hurtTime;
        if (h > lastHurt) combo = 0;
        lastHurt = h;
        if (combo > 0 && System.currentTimeMillis() - lastHitMs > (long) (ModConfig.I.comboTimeout * 1000f)) combo = 0;
    }
}
