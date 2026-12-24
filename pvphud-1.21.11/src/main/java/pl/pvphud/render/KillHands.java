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
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.joml.Matrix4f;

import java.util.Arrays;

/**
 * Efekt zabójstwa "Ręce zombie": ziemia pod ofiarą pęka, wychodzą z niej gnijące ręce, łapią gracza
 * i szarpnięciami wciągają go pod ziemię.
 *
 * Układ lokalny: f = w prawo z kamery, y = w górę od ziemi, z = od kamery.
 */
public final class KillHands {
    private KillHands() {}

    // ---------------- oś czasu (sekundy) ----------------
    private static final float T_EMERGE = 0.5f;        // pierwsza ręka wychodzi
    private static final float T_PULL = 2.7f;          // zaczynają ciągnąć
    private static final float T_UNDER = 5.4f;         // ofiara pod ziemią
    private static final float T_CLOSE = 5.8f;         // ziemia się zamyka
    static final float T_END = 6.6f;
    private static final float DEPTH = 2.7f;           // jak głęboko wciągają

    // ręce: {kąt (stopnie, 270 = od strony kamery), wysokość chwytu, opóźnienie, promień wyjścia z ziemi}
    private static final float[][] ARMS = {
            {200, 0.55f, 0.00f, 0.80f}, {340, 0.75f, 0.14f, 0.82f}, {250, 0.30f, 0.30f, 0.70f},
            {60, 1.10f, 0.42f, 0.78f}, {130, 0.90f, 0.55f, 0.85f}, {300, 0.42f, 0.68f, 0.95f},
            {165, 0.22f, 0.80f, 1.05f}, {20, 0.35f, 0.92f, 1.10f}};

    private static double baseX, baseY, baseZ;
    private static float sx, sz, ax, az;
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
        ax = (float) dx;
        az = (float) dz;
        sx = -az;
        sz = ax;
        time = 0f;
        KillCrystals.beginBody(feet, KillCrystals.HANDS);
    }

    // ---------------- ciało ofiary ----------------

    /** O ile ofiara jest już wciągnięta: trzy szarpnięcia. */
    private static float sink(float t) {
        float u = clamp01((t - T_PULL) / (T_UNDER - T_PULL));
        return DEPTH * (0.14f * smooth(u / 0.14f) + 0.28f * smooth((u - 0.28f) / 0.18f) + 0.58f * smooth((u - 0.6f) / 0.4f));
    }

    static float bodyAlpha(float t) {
        return 1f - smooth((t - T_UNDER) / 0.15f);
    }

    static void transformBody(MatrixStack ms, double x, double y, double z, float t) {
        time = t;
        float f = smooth(t / 0.3f);
        float grabbed = smooth((t - 1.9f) / 0.4f);
        float shake = 0.035f * grabbed * (float) Math.sin(t * 31f);
        ms.translate((baseX - x) * f + sx * shake, (baseY - y) * f - sink(t), (baseZ - z) * f + sz * shake);
    }

    /** Twarzą do kamery: najpierw patrzy pod nogi, potem w górę, błagając o ratunek. */
    static void aimBody(LivingEntityRenderState st) {
        st.bodyYaw = (float) Math.toDegrees(Math.atan2(ax, -az));
        float down = smooth((time - 0.6f) / 0.3f) * (1f - smooth((time - T_PULL) / 0.3f));
        float up = smooth((time - T_PULL - 0.2f) / 0.4f);
        st.pitch = 45f * down - 45f * up;
        st.relativeHeadYaw = 0f;
    }

    /** Panika, potem ręce wyciągnięte do góry. Wołane z BipedFloatMixin. */
    public static void limbs(ModelPart rightArm, ModelPart leftArm, ModelPart rightLeg, ModelPart leftLeg) {
        float panic = smooth((time - 1.0f) / 0.3f);
        float up = smooth((time - T_PULL - 0.1f) / 0.4f);
        float w = time * 11f;
        float flail = panic * (1f - up);
        rightArm.pitch += flail * (-0.9f + 0.8f * (float) Math.sin(w)) + up * (-2.8f + 0.35f * (float) Math.sin(w) - rightArm.pitch);
        leftArm.pitch += flail * (-0.9f - 0.8f * (float) Math.sin(w)) + up * (-2.8f - 0.35f * (float) Math.sin(w) - leftArm.pitch);
        rightArm.roll += 0.6f * flail + 0.3f * up;
        leftArm.roll -= 0.6f * flail + 0.3f * up;
        float kick = smooth((time - 1.9f) / 0.3f) * (1f - up);
        rightLeg.pitch += 0.35f * kick * (float) Math.sin(w);
        leftLeg.pitch -= 0.35f * kick * (float) Math.sin(w);
    }

    // ---------------- siatka (budowana co klatkę) ----------------

    private static final int MAXQ = 3600;
    private static final float[] QV = new float[MAXQ * 12];
    private static final int[] QC = new int[MAXQ];
    private static final long[] KEY = new long[MAXQ];
    private static int qn;

    private static VertexConsumer vc;
    private static Matrix4f m;
    private static float ox, oy, oz;

    private static final int SKIN = 0x7F9367, SKIN_DARK = 0x586B45, BRUISE = 0x6E5866, WOUND = 0x5E1512,
            BONE = 0xD6CBAA, NAIL = 0x3E3424, CLOTH = 0x3C3830, DIRT = 0x5A4130, DIRT_DARK = 0x33241A;

    private static int hash(int a, int b) {
        int h = a * 73856093 ^ b * 19349663;
        return (h ^ (h >>> 13)) & 0x7FFFFFFF;
    }

    /** Dodaje czworokąt (punkty w układzie lokalnym), cieniuje i odrzuca ściany tyłem; in = punkt wewnątrz bryły. */
    private static void face(float[] a, float[] b, float[] c, float[] d, float[] in, int rgb, float alpha) {
        if (qn >= MAXQ) return;
        float[][] p = {a, b, c, d};
        int o = qn * 12;
        for (int k = 0; k < 4; k++) {
            QV[o + k * 3] = ox + sx * p[k][0] + ax * p[k][2];
            QV[o + k * 3 + 1] = oy + p[k][1];
            QV[o + k * 3 + 2] = oz + sz * p[k][0] + az * p[k][2];
        }
        float ix = ox + sx * in[0] + ax * in[2], iy = oy + in[1], iz = oz + sz * in[0] + az * in[2];
        float ux = QV[o + 6] - QV[o], uy = QV[o + 7] - QV[o + 1], uz = QV[o + 8] - QV[o + 2];
        float vx = QV[o + 9] - QV[o + 3], vy = QV[o + 10] - QV[o + 4], vz = QV[o + 11] - QV[o + 5];
        float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
        float nl = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (nl < 1e-10f) return;
        float cx = (QV[o] + QV[o + 3] + QV[o + 6] + QV[o + 9]) / 4, cy = (QV[o + 1] + QV[o + 4] + QV[o + 7] + QV[o + 10]) / 4,
                cz = (QV[o + 2] + QV[o + 5] + QV[o + 8] + QV[o + 11]) / 4;
        if (nx * (cx - ix) + ny * (cy - iy) + nz * (cz - iz) < 0) nl = -nl;
        nx /= nl;
        ny /= nl;
        nz /= nl;
        if (nx * cx + ny * cy + nz * cz >= 0f) return;
        float light = nx * (sx * 0.4f - ax * 0.5f) + ny * 0.7f + nz * (sz * 0.4f - az * 0.5f);
        float lit = 0.7f + 0.36f * Math.max(-0.35f, Math.min(1f, light));
        int r = Math.min(255, (int) (((rgb >> 16) & 0xFF) * lit)), g = Math.min(255, (int) (((rgb >> 8) & 0xFF) * lit)),
                bl = Math.min(255, (int) ((rgb & 0xFF) * lit));
        QC[qn] = argb(alpha, (r << 16) | (g << 8) | bl);
        KEY[qn] = ((long) Float.floatToIntBits(cx * cx + cy * cy + cz * cz) << 32) | qn;
        qn++;
    }

    private static float[] add(float[] a, float[] b, float k) {
        return new float[]{a[0] + b[0] * k, a[1] + b[1] * k, a[2] + b[2] * k};
    }

    private static float[] norm(float[] a) {
        float l = (float) Math.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]);
        return l < 1e-6f ? new float[]{0, 1, 0} : new float[]{a[0] / l, a[1] / l, a[2] / l};
    }

    private static float[] cross(float[] a, float[] b) {
        return new float[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }

    private static float[] lerp(float[] a, float[] b, float u) {
        return new float[]{a[0] + (b[0] - a[0]) * u, a[1] + (b[1] - a[1]) * u, a[2] + (b[2] - a[2]) * u};
    }

    /** Eliptyczny pierścień wokół punktu c, prostopadły do kierunku d; szerokość wzdłuż side. */
    private static float[][] ring(float[] c, float[] d, float[] side, float rw, float rt, int seg) {
        float[] u = norm(add(side, d, -(side[0] * d[0] + side[1] * d[1] + side[2] * d[2])));
        float[] v = cross(d, u);
        float[][] out = new float[seg][];
        for (int i = 0; i < seg; i++) {
            double g = i * Math.PI * 2 / seg;
            out[i] = add(add(c, u, rw * (float) Math.cos(g)), v, rt * (float) Math.sin(g));
        }
        return out;
    }

    private static void tube(float[][] r0, float[][] r1, float[] c0, float[] c1, int seed, int rgb, boolean rot, float alpha) {
        float[] in = lerp(c0, c1, 0.5f);
        for (int i = 0; i < r0.length; i++) {
            int j = (i + 1) % r0.length;
            int col = rgb;
            if (rot) {
                int h = hash(seed, i) % 17;
                col = h < 3 ? SKIN_DARK : h == 3 ? BRUISE : h == 4 ? WOUND : rgb;
            }
            face(r0[i], r0[j], r1[j], r1[i], in, col, alpha);
        }
    }

    private static void cap(float[][] r, float[] tip, float[] in, int rgb, float alpha) {
        for (int i = 0; i < r.length; i++) face(r[i], r[(i + 1) % r.length], tip, tip, in, rgb, alpha);
    }

    /**
     * Ręka: z ziemi przez łokieć do nadgarstka, dalej dłoń w kierunku d; n = strona wnętrza dłoni, curl = zgięcie palców.
     */
    private static void arm(int id, float[] root, float[] elbow, float[] wrist, float[] d, float[] n, float curl, float alpha) {
        d = norm(d);
        n = norm(add(n, d, -(n[0] * d[0] + n[1] * d[1] + n[2] * d[2])));
        float[] side = cross(d, n);

        // przedramię i ramię: gładki łuk przez łokieć
        float[][] path = new float[7][];
        for (int i = 0; i < 7; i++) {
            float u = i / 6f;
            path[i] = lerp(lerp(root, elbow, u), lerp(elbow, wrist, u), u);
        }
        float[] rad = {0.15f, 0.145f, 0.135f, 0.12f, 0.105f, 0.08f, 0.065f};
        float[][] prev = null;
        for (int i = 0; i < 7; i++) {
            float[] dir = norm(i == 6 ? add(wrist, path[5], -1f) : add(path[i + 1], path[Math.max(0, i - 1)], -1f));
            float[][] r = ring(path[i], dir, side, rad[i], rad[i] * 0.85f, 9);
            if (prev != null) {
                boolean cloth = i <= 3;                          // podarty rękaw
                tube(prev, r, path[i - 1], path[i], id * 31 + i, cloth ? CLOTH : SKIN, !cloth, alpha);
            }
            prev = r;
            if (i == 3) {                                        // poszarpane brzegi rękawa
                float[] fwd = norm(add(path[4], path[3], -1f));
                for (int k = 0; k < r.length; k++) {
                    float len = 0.03f + (hash(id, k) % 7) * 0.02f;
                    float[] tip = add(lerp(r[k], r[(k + 1) % r.length], 0.5f), fwd, len);
                    face(r[k], r[(k + 1) % r.length], tip, tip, path[3], CLOTH, alpha);
                }
            }
        }
        // rana z kością na przedramieniu
        if (id % 3 == 0) {
            float[] c = lerp(path[4], path[5], 0.3f);
            float[] out = add(new float[]{0, 0, 0}, n, -0.1f);
            float[] top = add(c, out, 1f);
            face(add(top, d, -0.09f), add(top, side, 0.04f), add(top, d, 0.09f), add(top, side, -0.04f), c, WOUND, alpha);
            float[] top2 = add(c, out, 1.08f);
            face(add(top2, d, -0.06f), add(top2, side, 0.015f), add(top2, d, 0.06f), add(top2, side, -0.015f), c, BONE, alpha);
        }

        // dłoń
        float[] mid = add(wrist, d, 0.09f), knuck = add(wrist, d, 0.18f);
        float[][] p0 = ring(wrist, d, side, 0.065f, 0.052f, 9), p1 = ring(mid, d, side, 0.105f, 0.048f, 9),
                p2 = ring(knuck, d, side, 0.115f, 0.038f, 9);
        tube(p0, p1, wrist, mid, id * 7 + 1, SKIN, true, alpha);
        tube(p1, p2, mid, knuck, id * 7 + 2, SKIN, true, alpha);
        cap(p2, add(knuck, d, 0.02f), mid, SKIN_DARK, alpha);

        // cztery palce, każdy z trzech członów
        for (int k = 0; k < 4; k++) {
            float off = (k - 1.5f) * 0.058f;
            float[] base = add(knuck, side, off);
            float spread = (k - 1.5f) * 0.12f * (1f - curl);
            float len = (k == 1 || k == 2) ? 1f : 0.82f;
            finger(id * 11 + k, base, norm(add(d, side, spread)), n, side, curl + (hash(id, k) % 5 - 2) * 0.05f, len, 0.03f, alpha);
        }
        // kciuk z boku
        float[] tb = add(add(wrist, d, 0.06f), side, -0.085f);
        finger(id * 11 + 9, tb, norm(add(add(d, side, -0.8f), n, 0.35f)), norm(add(n, side, 0.6f)), side, curl * 0.7f, 0.75f, 0.036f, alpha);
    }

    private static void finger(int seed, float[] base, float[] d, float[] n, float[] side, float curl, float len, float thick, float alpha) {
        float[] p = base;
        float[] lens = {0.095f, 0.078f, 0.062f};
        float ang = 0.15f;
        float[][] prev = ring(base, d, side, thick, thick, 6);
        for (int s = 0; s < 3; s++) {
            ang += curl * (s == 0 ? 0.75f : 0.95f);
            float[] dir = norm(add(add(new float[]{0, 0, 0}, d, (float) Math.cos(ang)), n, (float) Math.sin(ang)));
            float[] q = add(p, dir, lens[s] * len);
            float r = thick * (1f - 0.17f * (s + 1));
            float[][] next = ring(q, dir, side, r, r, 6);
            tube(prev, next, p, q, seed * 3 + s, SKIN, true, alpha);
            // zgrubienie stawu
            if (s < 2) tube(ring(add(q, dir, -0.012f), dir, side, r * 1.2f, r * 1.2f, 6), next, add(q, dir, -0.012f), q, seed, SKIN_DARK, false, alpha);
            if (s == 2) cap(next, add(q, dir, 0.05f), p, NAIL, alpha);
            prev = next;
            p = q;
        }
    }

    private static void arms(float t, float alpha) {
        float sink = sink(t);
        for (int i = 0; i < ARMS.length; i++) {
            float[] a = ARMS[i];
            float t0 = T_EMERGE + a[2];
            if (t < t0) continue;
            float rise = smooth((t - t0) / 0.55f);
            float grab = smooth((t - t0 - 0.85f) / 0.45f);
            float th = (float) Math.toRadians(a[0]);
            float c = (float) Math.cos(th), s = (float) Math.sin(th);
            float[] out = {c, 0, s}, tan = {-s, 0, c};

            // szukanie po omacku: ręka pionowo w górze, palce drapią powietrze
            float wob = (float) Math.sin(t * 6f + i * 2.1f);
            float[] reach = {c * (a[3] * 0.8f) - s * 0.1f * wob, -0.5f + rise * (a[1] + 0.75f), s * (a[3] * 0.8f) + c * 0.1f * wob};
            float[] reachDir = {-c * 0.35f + 0.15f * wob, 1f, -s * 0.35f};

            // chwyt: nadgarstek przy ciele, palce owijają się wokół ofiary
            float floor = 0.16f + a[1] * 0.3f;
            float pulling = smooth((t - T_PULL) / 0.2f);
            float low = Math.max(floor, a[1] - sink) + 0.11f * pulling * (float) Math.sin(t * 8f + i * 1.9f);   // szarpanie
            float[] hold = {c * 0.37f - s * 0.1f, low - 0.02f, s * 0.37f + c * 0.1f};
            float[] holdDir = add(add(new float[]{0, 0.18f, 0}, tan, -0.9f), out, -0.35f);

            float[] wrist = lerp(reach, hold, grab);
            float[] dir = lerp(norm(reachDir), norm(holdDir), grab);
            float[] palm = {-c, 0, -s};
            float curl = (1f - grab) * (0.28f + 0.22f * (float) Math.sin(t * 9f + i)) + grab * 0.62f;

            float er = a[3] + 0.22f;
            float[] root = {c * a[3], -0.85f - sink, s * a[3]};
            float ey = -0.45f + rise * (0.35f + a[1] * 0.75f) - (a[1] - low) * 0.8f * grab;
            float[] elbow = {c * er, ey, s * er};
            // po wciągnięciu ręce chowają się w ziemi
            float hide = smooth((t - T_UNDER + 0.2f) / 0.6f);
            wrist[1] -= hide * 1.2f;
            elbow[1] -= hide * 1.2f;
            arm(i, root, elbow, wrist, dir, palm, curl, alpha);
        }
    }

    /** Rozkopana ziemia przy każdej ręce. */
    private static void mounds(float t, float alpha) {
        for (int i = 0; i < ARMS.length; i++) {
            float[] a = ARMS[i];
            float grow = smooth((t - T_EMERGE - a[2] + 0.15f) / 0.3f) * (1f - smooth((t - T_CLOSE) / 0.6f));
            if (grow <= 0.02f) continue;
            float th = (float) Math.toRadians(a[0]);
            float cf = (float) Math.cos(th) * a[3], cz = (float) Math.sin(th) * a[3];
            for (int k = 0; k < 7; k++) {
                float g = k * 0.898f + i;
                float r = 0.17f + (hash(i, k) % 5) * 0.022f;
                float f = cf + (float) Math.cos(g) * r, z = cz + (float) Math.sin(g) * r;
                float h = (0.035f + (hash(k, i) % 4) * 0.022f) * grow;
                chunk(f, h * 0.5f, z, h * 1.3f, g, k % 2 == 0 ? DIRT : DIRT_DARK, alpha);
            }
            // grudki wyrzucone przy przebijaniu ziemi
            float k0 = t - T_EMERGE - a[2];
            if (k0 > 0f && k0 < 0.7f) {
                for (int k = 0; k < 7; k++) {
                    float g = k * 0.9f + i * 1.7f, v = 0.5f + (k % 3) * 0.35f, vy = 2.2f + (k % 4) * 0.35f;
                    float y = vy * k0 - 5f * k0 * k0;
                    if (y < 0f) continue;
                    chunk(cf + (float) Math.cos(g) * v * k0, y, cz + (float) Math.sin(g) * v * k0, 0.035f, g + k0 * 9f,
                            k % 3 == 0 ? DIRT_DARK : DIRT, alpha);
                }
            }
        }
    }

    /** Mała bryłka ziemi (ośmiościan). */
    private static void chunk(float f, float y, float z, float r, float rot, int rgb, float alpha) {
        float c = (float) Math.cos(rot) * r, s = (float) Math.sin(rot) * r;
        float[] in = {f, y, z}, top = {f, y + r * 0.8f, z}, bot = {f, y - r * 0.8f, z};
        float[][] q = {{f + c, y, z + s}, {f - s, y, z + c}, {f - c, y, z - s}, {f + s, y, z - c}};
        for (int i = 0; i < 4; i++) {
            face(q[i], q[(i + 1) % 4], top, top, in, rgb, alpha);
            face(q[i], q[(i + 1) % 4], bot, bot, in, rgb, alpha);
        }
    }

    // ---------------- render ----------------

    static void render(WorldRenderContext ctx, float t) {
        MatrixStack ms = ctx.matrices();
        VertexConsumerProvider vcp = ctx.consumers();
        if (ms == null || vcp == null) return;
        Vec3d cam = MinecraftClient.getInstance().gameRenderer.getCamera().getCameraPos();
        vc = vcp.getBuffer(RenderLayers.debugQuads());
        m = ms.peek().getPositionMatrix();
        ox = (float) (baseX - cam.x);
        oy = (float) (baseY - cam.y);
        oz = (float) (baseZ - cam.z);
        float fade = 1f - smooth((t - T_CLOSE - 0.2f) / (T_END - T_CLOSE - 0.2f));
        if (fade <= 0.01f) return;

        ground(t, fade);
        qn = 0;
        mounds(t, fade);
        arms(t, fade);
        Arrays.sort(KEY, 0, qn);
        for (int i = qn - 1; i >= 0; i--) {
            int f = (int) KEY[i], o = f * 12;
            for (int k = 0; k < 4; k++) vc.vertex(m, QV[o + k * 3], QV[o + k * 3 + 1], QV[o + k * 3 + 2]).color(QC[f]);
            for (int k = 3; k >= 0; k--) vc.vertex(m, QV[o + k * 3], QV[o + k * 3 + 1], QV[o + k * 3 + 2]).color(QC[f]);
        }
        mist(t, fade);
    }

    /** Ciemna, pęknięta dziura w ziemi. */
    private static void ground(float t, float fade) {
        float open = smooth(t / 0.7f) * (1f - smooth((t - T_CLOSE) / 0.6f));
        if (open <= 0.01f) return;
        int seg = 30;
        for (int i = 0; i < seg; i++) {
            float a0 = i * 6.2832f / seg, a1 = (i + 1) * 6.2832f / seg;
            float r0 = (1.15f + (hash(i, 3) % 10) * 0.04f) * open, r1 = (1.15f + (hash((i + 1) % seg, 3) % 10) * 0.04f) * open;
            int in = argb(0.95f * fade, 0x0C0805), edge = argb(0.8f * fade, DIRT_DARK);
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            flat(0, 0, c0 * r0 * 0.65f, s0 * r0 * 0.65f, c1 * r1 * 0.65f, s1 * r1 * 0.65f, 0, 0, 0.012f, in, in, in, in);
            flat(c0 * r0 * 0.65f, s0 * r0 * 0.65f, c0 * r0, s0 * r0, c1 * r1, s1 * r1, c1 * r1 * 0.65f, s1 * r1 * 0.65f,
                    0.012f, in, edge, edge, in);
        }
        for (int i = 0; i < 9; i++) {                                  // pęknięcia
            float a = i * 0.7f + 0.3f, r = 1.15f * open, len = (0.5f + (i % 3) * 0.3f) * open;
            float c = (float) Math.cos(a), s = (float) Math.sin(a);
            float mf = c * (r + len * 0.55f) - s * 0.14f, mz = s * (r + len * 0.55f) + c * 0.14f;
            int col = argb(0.85f * fade, 0x0C0805);
            flat(c * r - s * 0.06f, s * r + c * 0.06f, mf, mz, mf, mz, c * r + s * 0.06f, s * r - c * 0.06f, 0.014f, col, col, col, col);
            flat(mf - s * 0.025f, mz + c * 0.025f, c * (r + len), s * (r + len), c * (r + len), s * (r + len),
                    mf + s * 0.025f, mz - c * 0.025f, 0.014f, col, col, col, col);
        }
    }

    private static void flat(float f0, float z0, float f1, float z1, float f2, float z2, float f3, float z3, float y,
                             int c0, int c1, int c2, int c3) {
        v(f0, y, z0, c0);
        v(f1, y, z1, c1);
        v(f2, y, z2, c2);
        v(f3, y, z3, c3);
        v(f3, y, z3, c3);
        v(f2, y, z2, c2);
        v(f1, y, z1, c1);
        v(f0, y, z0, c0);
    }

    private static void v(float f, float y, float z, int col) {
        vc.vertex(m, ox + sx * f + ax * z, oy + y, oz + sz * f + az * z).color(col);
    }

    /** Zielonkawa mgła przy ziemi: płaskie, powoli krążące plamy. */
    private static void mist(float t, float fade) {
        float on = smooth((t - 0.2f) / 0.8f) * (1f - smooth((t - T_CLOSE) / 0.6f)) * fade;
        if (on <= 0.01f) return;
        for (int i = 0; i < 12; i++) {
            float a = i * 0.5236f + t * (0.25f + (i % 3) * 0.08f);
            float r = 1.0f + (i % 4) * 0.22f;
            float f = (float) Math.cos(a) * r, z = (float) Math.sin(a) * r, y = 0.05f + (i % 5) * 0.035f;
            float rad = 0.38f + 0.08f * (float) Math.sin(t * 2f + i);
            int mid = argb(0.17f * on, 0x7FBF5A), edge = argb(0f, 0x7FBF5A);
            for (int j = 0; j < 8; j++) {
                float b0 = j * 0.7854f, b1 = (j + 1) * 0.7854f;
                flat(f, z, f + (float) Math.cos(b0) * rad, z + (float) Math.sin(b0) * rad,
                        f + (float) Math.cos(b1) * rad, z + (float) Math.sin(b1) * rad, f, z, y, mid, edge, edge, mid);
            }
        }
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
