package pl.pvphud.cosmetic;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import pl.pvphud.ModConfig;

import java.util.ArrayDeque;
import java.util.Iterator;

/** Ślad pod nogami: świecące płatki zostające w miejscach, przez które przeszliśmy. */
final class TrailFx {
    private TrailFx() {}

    private record Dot(double x, double y, double z, long born, int n) {}

    private static final ArrayDeque<Dot> DOTS = new ArrayDeque<>();
    private static final long LIFE = 1200;
    private static int counter;
    private static Object world;

    static void init() {
        WorldRenderEvents.AFTER_ENTITIES.register(TrailFx::render);
    }

    private static void render(WorldRenderContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        ModConfig k = ModConfig.I;
        if (mc.player == null || mc.world != world || !k.cosmeticsEnabled || !k.cosWorn.contains("trail")) {
            DOTS.clear();
            world = mc.world;
            return;
        }
        long now = System.currentTimeMillis();
        ModConfig.Cosmetic c = k.item("trail");
        Vec3d pos = mc.player.getLerpedPos(mc.getRenderTickCounter().getTickProgress(false));
        Dot last = DOTS.peekLast();
        boolean moved = last == null || pos.squaredDistanceTo(last.x, last.y, last.z) > 0.09;
        if (moved && mc.player.isOnGround()) DOTS.addLast(new Dot(pos.x, pos.y, pos.z, now, counter++));
        while (!DOTS.isEmpty() && (now - DOTS.peekFirst().born > LIFE || DOTS.size() > 60)) DOTS.removeFirst();

        MatrixStack ms = ctx.matrices();
        VertexConsumerProvider vcp = ctx.consumers();
        if (ms == null || vcp == null || DOTS.isEmpty()) return;
        VertexConsumer vc = vcp.getBuffer(RenderLayers.debugQuads());
        Matrix4f m = ms.peek().getPositionMatrix();
        Vec3d cam = mc.gameRenderer.getCamera().getCameraPos();
        for (Iterator<Dot> it = DOTS.iterator(); it.hasNext(); ) {
            Dot d = it.next();
            float age = (now - d.born) / (float) LIFE;
            float fade = Math.max(0f, 1f - age);
            int rgb = Quads.mix(c.color1 & 0xFFFFFF, c.color2 & 0xFFFFFF, (d.n % 6) / 5f);
            float x = (float) (d.x - cam.x), y = (float) (d.y - cam.y) + 0.02f, z = (float) (d.z - cam.z);
            float side = (d.n % 2 == 0 ? 0.13f : -0.13f);
            float ox = side * (float) Math.cos(d.n * 1.7), oz = side * (float) Math.sin(d.n * 1.7);
            float r = 0.11f * c.size * (0.45f + 0.55f * fade);
            diamond(vc, m, x + ox, y, z + oz, r, argb(c.alpha * fade * 0.8f, rgb));
            float up = age * 0.35f * c.strength;
            diamond(vc, m, x - oz, y + up + 0.02f, z + ox, r * 0.35f, argb(c.alpha * fade, Quads.mix(rgb, 0xFFFFFF, 0.5f)));
            diamond(vc, m, x + ox, y + 0.004f, z + oz, r * 0.45f, argb(c.alpha * fade, Quads.mix(rgb, 0xFFFFFF, 0.65f)));
            for (int i = 0; i < 3; i++) {                    // drobne okruchy unoszące się wokół
                float a = d.n * 2.4f + i * 2.094f + age * 3f;
                diamond(vc, m, x + ox + r * 1.3f * (float) Math.cos(a), y + up * (0.4f + 0.3f * i), z + oz + r * 1.3f * (float) Math.sin(a),
                        r * 0.16f, argb(c.alpha * fade, rgb));
            }
        }
    }

    private static int argb(float a, int rgb) {
        return ((int) (Math.max(0f, Math.min(1f, a)) * 255f) << 24) | rgb;
    }

    private static void diamond(VertexConsumer v, Matrix4f m, float x, float y, float z, float r, int col) {
        v.vertex(m, x - r, y, z).color(col);
        v.vertex(m, x, y, z + r).color(col);
        v.vertex(m, x + r, y, z).color(col);
        v.vertex(m, x, y, z - r).color(col);
        v.vertex(m, x, y, z - r).color(col);
        v.vertex(m, x + r, y, z).color(col);
        v.vertex(m, x, y, z + r).color(col);
        v.vertex(m, x - r, y, z).color(col);
    }
}
