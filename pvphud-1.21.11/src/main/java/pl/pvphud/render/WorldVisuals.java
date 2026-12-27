package pl.pvphud.render;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import pl.pvphud.ModConfig;
import pl.pvphud.hud.TargetTracker;

/**
 * Renderowanie w świecie (1.21.11): własne hitboxy graczy + obracający się marker na celu.
 * Hitboxy respektują głębię, marker rysuje się tylko, gdy faktycznie patrzysz na gracza.
 */
public final class WorldVisuals {
    private WorldVisuals() {}

    public static void init() {
        WorldRenderEvents.AFTER_ENTITIES.register(WorldVisuals::render);
        CubeFx.init();
    }

    private static void render(WorldRenderContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        ModConfig k = ModConfig.I;
        if (!k.hudEnabled || mc.player == null || mc.world == null) return;

        MatrixStack ms = ctx.matrices();
        VertexConsumerProvider vcp = ctx.consumers();
        if (ms == null || vcp == null) return;

        Camera camera = mc.gameRenderer.getCamera();
        float td = mc.getRenderTickCounter().getTickProgress(false);
        Vec3d cam = camera.getCameraPos();
        PlayerEntity looked = TargetTracker.lookedAt(mc);

        if (k.hitboxEnabled) {
            VertexConsumer vc = vcp.getBuffer(RenderLayers.debugQuads());
            Matrix4f m = ms.peek().getPositionMatrix();
            double range2 = (double) k.hitboxRange * k.hitboxRange;
            float half = k.hitboxThickness * 0.005f;
            // kierunek patrzenia: gracze wyraźnie ZA kamerą nie są w ogóle rysowani (wcześniej szli do GPU i tak)
            org.joml.Vector3f look = new org.joml.Vector3f(0f, 0f, -1f).rotate(camera.getRotation());

            for (PlayerEntity p : mc.world.getPlayers()) {
                if (p == mc.player || p.isSpectator()) continue;
                if (p.squaredDistanceTo(mc.player) > range2) continue;

                Vec3d off = p.getLerpedPos(td).subtract(new Vec3d(p.getX(), p.getY(), p.getZ()));
                Box b = p.getBoundingBox().offset(off).offset(-cam.x, -cam.y, -cam.z);
                double bcx = (b.minX + b.maxX) * 0.5, bcy = (b.minY + b.maxY) * 0.5, bcz = (b.minZ + b.maxZ) * 0.5;
                if (bcx * look.x + bcy * look.y + bcz * look.z < -1.5) continue;   // cały hitbox jest za kamerą
                int color = (k.hitboxLookEnabled && p == looked) ? k.hitboxLookColor : k.hitboxColor;
                if ((color >>> 24) == 0) continue;
                edges(vc, m, b, half, color);
            }
        }

        if (k.markerEnabled && looked != null) {
            VertexConsumer vc = vcp.getBuffer(RenderLayers.debugQuads());
            Vec3d center = looked.getLerpedPos(td).add(0, looked.getHeight() / 2.0, 0);

            // Marker ma głębię (nie ma już warstwy "gui overlay"), więc przesuwamy go przed model gracza,
            // w stronę kamery, i skalujemy tak, by wyglądał tak samo jak na środku ciała.
            Vec3d toCam = cam.subtract(center);
            double dist = toCam.length();
            if (dist < 0.8) return;
            double shift = 0.55;
            Vec3d pos = center.add(toCam.multiply(shift / dist));
            float perspective = (float) ((dist - shift) / dist);

            ms.push();
            ms.translate(pos.x - cam.x, pos.y - cam.y, pos.z - cam.z);
            ms.multiply(camera.getRotation());
            float angle = (System.nanoTime() / 1.0e9f * 90f * k.markerSpeed) % 360f;
            ms.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(angle));
            Matrix4f m = ms.peek().getPositionMatrix();

            float s = k.markerSize * 0.01f * perspective;
            float t = Math.max(s * Math.max(0.03f, k.markerThickness), 0.003f);
            int col = k.markerColor;

            if (k.markerStyle == 0) {   // pełny: wypełnienie + ramka
                int fill = (col & 0xFFFFFF) | (((col >>> 24) / 4) << 24);
                rect(vc, m, fill, -s, -s, s, s);
            }
            if (k.markerStyle <= 1) {   // ramka
                rect(vc, m, col, -s, s - t, s, s);
                rect(vc, m, col, -s, -s, s, -s + t);
                rect(vc, m, col, -s, -s, -s + t, s);
                rect(vc, m, col, s - t, -s, s, s);
            } else {                    // same rogi
                float frac = Math.max(0.05f, Math.min(k.markerCornersSeparate ? 0.45f : 0.5f, k.markerCornerLen));
                float len = 2f * s * frac;
                for (int sx = -1; sx <= 1; sx += 2) {
                    for (int sy = -1; sy <= 1; sy += 2) {
                        float cx = sx * s, cy = sy * s;
                        rect(vc, m, col, cx, cy, cx - sx * len, cy - sy * t);   // ramię poziome
                        rect(vc, m, col, cx, cy, cx - sx * t, cy - sy * len);   // ramię pionowe
                    }
                }
            }
            ms.pop();
        }
    }

    private static void edges(VertexConsumer v, Matrix4f m, Box b, float h, int c) {
        float x0 = (float) b.minX, y0 = (float) b.minY, z0 = (float) b.minZ;
        float x1 = (float) b.maxX, y1 = (float) b.maxY, z1 = (float) b.maxZ;

        // 12 krawędzi. Każda to cienki prostopadłościan, ale rysujemy tylko jego 4 długie ściany: dwie ściany czołowe
        // leżą w płaszczyźnie ścian sąsiedniej krawędzi (w rogu), więc nic nie wnosiły, a kosztowały jedną trzecią quadów.
        for (int i = 0; i < 2; i++) {
            float y = i == 0 ? y0 : y1;
            for (int j = 0; j < 2; j++) {
                float z = j == 0 ? z0 : z1;
                box(v, m, x0 - h, y - h, z - h, x1 + h, y + h, z + h, c, 0);   // wzdłuż X
            }
        }
        for (int i = 0; i < 2; i++) {
            float x = i == 0 ? x0 : x1;
            for (int j = 0; j < 2; j++) {
                float z = j == 0 ? z0 : z1;
                box(v, m, x - h, y0 - h, z - h, x + h, y1 + h, z + h, c, 1);   // wzdłuż Y
            }
        }
        for (int i = 0; i < 2; i++) {
            float x = i == 0 ? x0 : x1;
            for (int j = 0; j < 2; j++) {
                float y = j == 0 ? y0 : y1;
                box(v, m, x - h, y - h, z0 - h, x + h, y + h, z1 + h, c, 2);   // wzdłuż Z
            }
        }
    }

    /** axis: oś, wzdłuż której biegnie krawędź (0 = X, 1 = Y, 2 = Z); jej dwie ściany czołowe pomijamy. */
    private static void box(VertexConsumer v, Matrix4f m,
                            float x0, float y0, float z0, float x1, float y1, float z1, int c, int axis) {
        if (axis != 1) {
            quad(v, m, c, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
            quad(v, m, c, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
        }
        if (axis != 2) {
            quad(v, m, c, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0);
            quad(v, m, c, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
        }
        if (axis != 0) {
            quad(v, m, c, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
            quad(v, m, c, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1);
        }
    }

    private static void rect(VertexConsumer v, Matrix4f m, int c, float x0, float y0, float x1, float y1) {
        quad2(v, m, c, x0, y0, 0, x0, y1, 0, x1, y1, 0, x1, y0, 0);
    }

    /** Rysuje quad z obu stron (marker jest cienki i bez tego znika przy włączonym culling). */
    private static void quad2(VertexConsumer v, Matrix4f m, int c,
                              float ax, float ay, float az, float bx, float by, float bz,
                              float cx, float cy, float cz, float dx, float dy, float dz) {
        quad(v, m, c, ax, ay, az, bx, by, bz, cx, cy, cz, dx, dy, dz);
        quad(v, m, c, dx, dy, dz, cx, cy, cz, bx, by, bz, ax, ay, az);
    }

    private static void quad(VertexConsumer v, Matrix4f m, int c,
                             float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz) {
        v.vertex(m, ax, ay, az).color(c);
        v.vertex(m, bx, by, bz).color(c);
        v.vertex(m, cx, cy, cz).color(c);
        v.vertex(m, dx, dy, dz).color(c);
    }
}
