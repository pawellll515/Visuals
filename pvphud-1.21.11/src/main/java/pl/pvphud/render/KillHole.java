package pl.pvphud.render;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/**
 * Efekt zabójstwa "Czarna dziura": nad ofiarą otwiera się wirująca dziura, rozciąga model jak spaghetti, wciąga go
 * i zapada się z błyskiem.
 */
public final class KillHole {
    private KillHole() {}

    // ---------------- oś czasu (sekundy) ----------------
    private static final float T_OPEN = 0.9f;          // dziura w pełni otwarta
    private static final float T_PULL = 1.7f;          // ciało odrywa się od ziemi
    private static final float T_SWALLOW = 4.4f;       // ciało całe w środku
    private static final float T_COLLAPSE = 4.75f;     // dziura zaczyna się zapadać
    private static final float T_FLASH = T_COLLAPSE + 0.45f;
    static final float T_END = T_FLASH + 0.9f;

    private static final float RADIUS = 0.7f;          // czarny środek
    private static final float SIDE = 1.7f, BACK = 0.7f, HEIGHT = 3.5f;

    private static double baseX, baseY, baseZ;
    private static float hx, hz;                        // poziome położenie dziury względem ofiary
    private static float time;

    public static void start(Vec3d feet) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (feet == null || mc.world == null || mc.player == null || mc.gameRenderer == null) return;
        double gy = feet.y;
        BlockHitResult down = mc.world.raycast(new RaycastContext(feet.add(0, 0.5, 0), feet.add(0, -12, 0),
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player));
        if (down.getType() != HitResult.Type.MISS) gy = down.getPos().y;
        baseX = feet.x;
        baseY = gy;
        baseZ = feet.z;
        Vec3d cam = mc.gameRenderer.getCamera().getCameraPos();
        double dx = feet.x - cam.x, dz = feet.z - cam.z;
        double dl = Math.sqrt(dx * dx + dz * dz);
        if (dl < 1e-3) {
            dx = 0;
            dz = -1;
        } else {
            dx /= dl;
            dz /= dl;
        }
        // w prawo od kamery i trochę za ofiarą
        hx = (float) (-dz * SIDE + dx * BACK);
        hz = (float) (dx * SIDE + dz * BACK);
        time = 0f;
        KillCrystals.beginBody(feet, KillCrystals.HOLE);
    }

    // ---------------- ciało ofiary ----------------

    private static float pull(float t) {
        return clamp01((t - T_PULL) / (T_SWALLOW - T_PULL));
    }

    static float bodyAlpha(float t) {
        return 1f - smooth((pull(t) - 0.9f) / 0.1f);
    }

    /** Głowa leci do dziury pierwsza, stopy długo zostają z tyłu - stąd "spaghetti". */
    static void transformBody(MatrixStack ms, double x, double y, double z, float t) {
        time = t;
        float f = smooth(t / 0.3f);
        ms.translate((baseX - x) * f, (baseY - y) * f, (baseZ - z) * f);
        float u = pull(t);
        if (u <= 0f) return;
        float head = (float) Math.pow(clamp01(u / 0.65f), 2.0);
        float foot = (float) Math.pow(u, 2.6);
        float wob = 0.3f * (float) Math.sin(Math.PI * foot);
        float fx = hx * foot + wob * (float) Math.cos(u * 14f);
        float fy = HEIGHT * foot;
        float fz = hz * foot + wob * (float) Math.sin(u * 14f);
        float tx = hx * head, ty = 1.8f + (HEIGHT - 1.8f) * head, tz = hz * head;
        float dx = tx - fx, dy = ty - fy, dz = tz - fz;
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        float thin = 1f - 0.82f * smooth(u);
        ms.translate((fx + tx) / 2f, (fy + ty) / 2f, (fz + tz) / 2f);
        if (len > 1e-3f) ms.multiply(new Quaternionf().rotationTo(0f, 1f, 0f, dx / len, dy / len, dz / len));
        ms.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(u * u * 900f));
        ms.scale(thin, Math.max(0.02f, len / 1.8f), thin);
        ms.translate(0.0, -0.9, 0.0);
    }

    /** Ofiara odwraca się do dziury i zadziera głowę. */
    static void aimBody(LivingEntityRenderState st) {
        st.bodyYaw = (float) Math.toDegrees(Math.atan2(-hx, hz));
        st.pitch = -55f * smooth((time - 0.25f) / 0.5f) * (1f - smooth(pull(time) * 2f));
        st.relativeHeadYaw = 0f;
    }

    /** Najpierw machanie rękami w panice, potem ręce i nogi ciągną się bezwładnie. Wołane z BipedFloatMixin. */
    public static void limbs(ModelPart rightArm, ModelPart leftArm, ModelPart rightLeg, ModelPart leftLeg) {
        float a = smooth((time - T_OPEN) / 0.4f);
        float u = smooth(pull(time) * 2.5f);
        float flail = a * (1f - u);
        float w = time * 13f;
        rightArm.pitch += flail * (-1.3f + 1.0f * (float) Math.sin(w)) + u * (-2.9f - rightArm.pitch);
        leftArm.pitch += flail * (-1.3f - 1.0f * (float) Math.sin(w)) + u * (-2.9f - leftArm.pitch);
        rightArm.roll += 0.5f * flail + 0.15f * u;
        leftArm.roll -= 0.5f * flail + 0.15f * u;
        rightLeg.pitch += 0.7f * u * (float) Math.sin(w * 0.8f);
        leftLeg.pitch -= 0.7f * u * (float) Math.sin(w * 0.8f);
        rightLeg.roll += 0.12f * u;
        leftLeg.roll -= 0.12f * u;
    }

    // ---------------- render ----------------

    // baza widoku: środek dziury (względem kamery), prawo (r), góra (v), w głąb (f)
    private static float cx, cy, cz, rx, rz, vx, vy, vz, fx, fy, fz;
    private static VertexConsumer vc;
    private static Matrix4f m;

    static void render(WorldRenderContext ctx, float t) {
        MatrixStack ms = ctx.matrices();
        VertexConsumerProvider vcp = ctx.consumers();
        if (ms == null || vcp == null) return;
        Vec3d cam = MinecraftClient.getInstance().gameRenderer.getCamera().getCameraPos();
        vc = vcp.getBuffer(RenderLayers.debugQuads());
        m = ms.peek().getPositionMatrix();

        float gx = (float) (baseX - cam.x), gy = (float) (baseY - cam.y), gz = (float) (baseZ - cam.z);
        cx = gx + hx;
        cy = gy + HEIGHT;
        cz = gz + hz;
        float d = (float) Math.sqrt(cx * cx + cy * cy + cz * cz);
        if (d < 1e-3f) return;
        fx = cx / d;
        fy = cy / d;
        fz = cz / d;
        float hl = (float) Math.sqrt(fx * fx + fz * fz);
        if (hl < 1e-3f) {
            rx = 1f;
            rz = 0f;
        } else {
            rx = -fz / hl;
            rz = fx / hl;
        }
        vx = -rz * fy;
        vy = rz * fx - rx * fz;
        vz = rx * fy;

        // rozmiar dziury: otwarcie, "przełknięcie", zapadnięcie
        float open = smooth(t / T_OPEN);
        float gulp = (float) Math.exp(-Math.pow((t - T_SWALLOW) / 0.14f, 2));
        float size = open * (1f + 0.25f * gulp + 0.04f * (float) Math.sin(t * 9f));
        if (t > T_COLLAPSE) {
            float k = clamp01((t - T_COLLAPSE) / (T_FLASH - T_COLLAPSE));
            size *= (1f - k * k * k) * (1f + 0.45f * (float) Math.sin(Math.PI * Math.min(1f, k * 2f)) * (1f - k));
        }

        shadow(gx, gy + 0.02f, gz, t, size);
        if (size > 0.01f) {
            float R = RADIUS * size;
            glow(R);
            disk(R, t, false);
            core(R);
            halo(R, t);
            disk(R, t, true);
            particles(gx, gy, gz, t, R, d);
        }
        if (t >= T_FLASH) flash(t - T_FLASH);
    }

    /** Punkt w płaszczyźnie widoku: a w prawo, b w górę, c bliżej kamery. */
    private static void p(float a, float b, float c, int col) {
        vc.vertex(m, cx + rx * a + vx * b - fx * c, cy + vy * b - fy * c, cz + rz * a + vz * b - fz * c).color(col);
    }

    /** Czworokąt w obu kierunkach; q = {a, b, c} x 4. */
    private static void quad(float[] q, int c0, int c1, int c2, int c3) {
        p(q[0], q[1], q[2], c0);
        p(q[3], q[4], q[5], c1);
        p(q[6], q[7], q[8], c2);
        p(q[9], q[10], q[11], c3);
        p(q[9], q[10], q[11], c3);
        p(q[6], q[7], q[8], c2);
        p(q[3], q[4], q[5], c1);
        p(q[0], q[1], q[2], c0);
    }

    private static void annulus(float r0, float r1, float from, float to, int seg, int inner, int outer) {
        for (int i = 0; i < seg; i++) {
            double a0 = from + (to - from) * i / seg, a1 = from + (to - from) * (i + 1) / seg;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            quad(new float[]{c0 * r0, s0 * r0, 0, c0 * r1, s0 * r1, 0, c1 * r1, s1 * r1, 0, c1 * r0, s1 * r0, 0},
                    inner, outer, outer, inner);
        }
    }

    private static final float TAU = (float) (Math.PI * 2);

    private static void glow(float R) {
        annulus(R, R * 1.8f, 0f, TAU, 40, argb(0.55f, 0x7A2BD6), argb(0.18f, 0x4A148C));
        annulus(R * 1.8f, R * 3.0f, 0f, TAU, 40, argb(0.18f, 0x4A148C), argb(0f, 0x1A0033));
    }

    private static void core(float R) {
        annulus(0f, R, 0f, TAU, 40, argb(1f, 0x000000), argb(1f, 0x000000));
    }

    /** Jasny pierścień dookoła środka i łuk światła zagiętego nad dziurą. */
    private static void halo(float R, float t) {
        float fl = 0.9f + 0.1f * (float) Math.sin(t * 17f);
        annulus(R * 0.98f, R * 1.08f, 0f, TAU, 48, argb(fl, 0xFFF3D0), argb(fl, 0xFFB347));
        annulus(R * 1.08f, R * 1.5f, -0.2f, TAU / 2 + 0.2f, 28, argb(0.75f, 0xFF9A2E), argb(0f, 0xFF4D00));
    }

    private static final float[] RING = {1.15f, 1.45f, 1.8f, 2.15f, 2.55f, 2.95f};
    private static final int[] RING_COL = {0xFFF6DC, 0xFFC04D, 0xFF7A1F, 0xE0366B, 0x9B30D9, 0x4A148C};
    private static final float[] RING_A = {0.95f, 0.9f, 0.8f, 0.65f, 0.45f, 0f};

    /** Wirujący dysk ze spiralnymi ramionami, pochylony; osobno połowa za dziurą i przed nią. */
    private static void disk(float R, float t, boolean front) {
        float cr = (float) Math.cos(0.3f), sr = (float) Math.sin(0.3f);
        int seg = 36;
        float from = front ? 0f : TAU / 2;
        for (int j = 0; j < RING.length - 1; j++) {
            for (int i = 0; i < seg; i++) {
                float a0 = from + TAU / 2 * i / seg, a1 = from + TAU / 2 * (i + 1) / seg;
                float[] q = new float[12];
                int[] col = new int[4];
                for (int k = 0; k < 4; k++) {
                    float a = k == 0 || k == 1 ? a0 : a1;
                    int ring = k == 1 || k == 2 ? j + 1 : j;
                    float rad = RING[ring] * R;
                    float e1 = (float) Math.cos(a) * rad, e2 = (float) Math.sin(a) * rad;
                    float up = -e2 * 0.26f;
                    q[k * 3] = e1 * cr - up * sr;
                    q[k * 3 + 1] = e1 * sr + up * cr;
                    q[k * 3 + 2] = e2 * 0.96f;
                    float arm = 0.62f + 0.38f * (float) Math.sin(3f * a - t * 8f + RING[ring] * 3.2f);
                    col[k] = argb(RING_A[ring] * arm, RING_COL[ring]);
                }
                quad(q, col[0], col[1], col[2], col[3]);
            }
        }
    }

    /** Smugi materii i grudki ziemi wciągane po spirali. */
    private static void particles(float gx, float gy, float gz, float t, float R, float holeDist) {
        float on = smooth((t - 0.3f) / 0.6f) * (1f - smooth((t - T_SWALLOW) / 0.4f));
        if (on <= 0.01f) return;
        for (int i = 0; i < 90; i++) {
            float phase = t * (0.55f + (i % 4) * 0.08f) + i * 0.618034f;
            phase -= (float) Math.floor(phase);
            float[] a = particle(gx, gy, gz, i, phase);
            float[] b = particle(gx, gy, gz, i, Math.max(0f, phase - 0.05f));
            // cząstki schowane za czarnym środkiem pomijamy
            float along = a[0] * fx + a[1] * fy + a[2] * fz;
            float px = a[0] - fx * along, py = a[1] - fy * along, pz = a[2] - fz * along;
            float ox = px - (cx - fx * holeDist), oy = py - (cy - fy * holeDist), oz = pz - (cz - fz * holeDist);
            if (along > holeDist && ox * ox + oy * oy + oz * oz < R * R) continue;
            float w = (0.02f + (i % 3) * 0.012f) * (1f - 0.6f * phase);
            int rgb = i % 3 == 0 ? (i % 2 == 0 ? 0x6B4F35 : 0x5C8A3A) : (i % 3 == 1 ? 0xC77DFF : 0xFFD9A0);
            int col = argb(on * Math.min(1f, phase * 5f), rgb);
            int tail = argb(0f, rgb);
            float ux = vx * w, uy = vy * w, uz = vz * w;
            line(a, b, ux, uy, uz, col, tail);
            line(a, b, rx * w, 0f, rz * w, col, tail);
        }
    }

    private static void line(float[] a, float[] b, float ux, float uy, float uz, int head, int tail) {
        vc.vertex(m, a[0] - ux, a[1] - uy, a[2] - uz).color(head);
        vc.vertex(m, a[0] + ux, a[1] + uy, a[2] + uz).color(head);
        vc.vertex(m, b[0] + ux, b[1] + uy, b[2] + uz).color(tail);
        vc.vertex(m, b[0] - ux, b[1] - uy, b[2] - uz).color(tail);
        vc.vertex(m, b[0] - ux, b[1] - uy, b[2] - uz).color(tail);
        vc.vertex(m, b[0] + ux, b[1] + uy, b[2] + uz).color(tail);
        vc.vertex(m, a[0] + ux, a[1] + uy, a[2] + uz).color(head);
        vc.vertex(m, a[0] - ux, a[1] - uy, a[2] - uz).color(head);
    }

    private static float[] particle(float gx, float gy, float gz, int i, float phase) {
        float ang = i * 2.39996f;
        float rad = 0.8f + (i % 6) * 0.45f;
        float sx = gx + (float) Math.cos(ang) * rad, sy = gy + 0.05f + (i % 5 == 0 ? 1.6f : 0f), sz = gz + (float) Math.sin(ang) * rad;
        float k = phase * phase;
        float swirl = 1.3f * (float) Math.sin(Math.PI * phase) * (1f - 0.4f * phase);
        float s = ang + phase * 7f;
        return new float[]{sx + (cx - sx) * k + (float) Math.cos(s) * swirl * 0.7f, sy + (cy - sy) * k,
                sz + (cz - sz) * k + (float) Math.sin(s) * swirl * 0.7f};
    }

    /** Wirujący cień na ziemi pod ofiarą. */
    private static void shadow(float x, float y, float z, float t, float size) {
        float s = Math.min(1f, size);
        if (s <= 0.01f) return;
        int seg = 36;
        for (int i = 0; i < seg; i++) {
            float a0 = TAU * i / seg, a1 = TAU * (i + 1) / seg;
            float r0 = 1.5f * s * (0.85f + 0.15f * (float) Math.sin(3f * a0 - t * 5f));
            float r1 = 1.5f * s * (0.85f + 0.15f * (float) Math.sin(3f * a1 - t * 5f));
            int mid = argb(0.6f * s, 0x12001F), edge = argb(0f, 0x3A0066);
            vc.vertex(m, x, y, z).color(mid);
            vc.vertex(m, x + (float) Math.cos(a0) * r0, y, z + (float) Math.sin(a0) * r0).color(edge);
            vc.vertex(m, x + (float) Math.cos(a1) * r1, y, z + (float) Math.sin(a1) * r1).color(edge);
            vc.vertex(m, x, y, z).color(mid);
            vc.vertex(m, x, y, z).color(mid);
            vc.vertex(m, x + (float) Math.cos(a1) * r1, y, z + (float) Math.sin(a1) * r1).color(edge);
            vc.vertex(m, x + (float) Math.cos(a0) * r0, y, z + (float) Math.sin(a0) * r0).color(edge);
            vc.vertex(m, x, y, z).color(mid);
        }
    }

    /** Błysk po zapadnięciu: promienie i rozchodzący się pierścień. */
    private static void flash(float k) {
        float u = clamp01(k / 0.45f);
        if (u < 1f) {
            float a = 1f - u;
            annulus(0f, 0.3f + 1.1f * u, 0f, TAU, 32, argb(a, 0xFFFFFF), argb(0f, 0xC77DFF));
            for (int i = 0; i < 8; i++) {
                float ang = TAU * i / 8 + 0.3f;
                float len = (i % 2 == 0 ? 3.6f : 2.0f) * (0.35f + 0.65f * u), w = 0.11f * a;
                float c = (float) Math.cos(ang), s = (float) Math.sin(ang);
                quad(new float[]{-s * w, c * w, 0, c * len, s * len, 0, c * len, s * len, 0, s * w, -c * w, 0},
                        argb(a, 0xFFFFFF), argb(0f, 0xC77DFF), argb(0f, 0xC77DFF), argb(a, 0xFFFFFF));
            }
        }
        float q = clamp01(k / 0.85f);
        float rad = 0.2f + 4f * (1f - (1f - q) * (1f - q));
        int col = argb(0.8f * (1f - q), 0xE8CCFF);
        annulus(rad - 0.25f * (1f - q), rad, 0f, TAU, 48, col, col);
    }

    private static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    private static float smooth(float u) {
        u = clamp01(u);
        return u * u * (3f - 2f * u);
    }

    private static int argb(float a, int rgb) {
        return ((int) (clamp01(a) * 255f) << 24) | (rgb & 0xFFFFFF);
    }
}
