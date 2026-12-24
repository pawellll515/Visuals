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
 * Efekt zabójstwa "Skoczek": wielki biały koń szachowy robi ruch w kształcie L i ląduje na zabitym.
 *
 * Model skoczka: f = w stronę pyska, y = w górę od podstawy, z = w bok. Wymiary zdjęte ze zdjęcia figury (piksele).
 */
public final class KillKnight {
    private KillKnight() {}

    // ---------------- oś czasu (sekundy) ----------------
    private static final float T_JUMP1 = 0.7f, T_LAND1 = 1.45f;     // pierwszy skok (długi bok L)
    private static final float T_JUMP2 = 2.0f;                      // drugi skok, na ofiarę
    private static final float T_HIT = 2.95f;
    private static final float T_FADE = T_HIT + 2.2f;
    static final float T_END = T_FADE + 0.6f;

    private static final float SIDE = 5f, BACK = 2.8f;              // ramiona litery L

    private static double baseX, baseY, baseZ;
    private static float sx, sz, ax, az;        // s = w prawo z kamery (tam patrzy koń), a = od kamery
    private static float time;
    private static Object yawState;
    private static float yaw0;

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
        yawState = null;
        KillCrystals.beginBody(feet, KillCrystals.KNIGHT);
    }

    // ---------------- ciało ofiary ----------------

    static float bodyAlpha(float t) {
        return 1f - smooth((t - T_FADE) / (T_END - T_FADE));
    }

    static void transformBody(MatrixStack ms, double x, double y, double z, float t) {
        time = t;
        float f = smooth(t / 0.3f);
        ms.translate((baseX - x) * f, (baseY - y) * f, (baseZ - z) * f);
        if (t >= T_HIT) ms.scale(1.7f, 0.05f, 1.7f);
    }

    /** Ofiara obraca się za skoczkiem i zadziera głowę, gdy ten leci na nią. */
    static void aimBody(LivingEntityRenderState st) {
        if (yawState != st) {
            yawState = st;
            yaw0 = st.bodyYaw;
        }
        float[] k = position(time);
        float dx = sx * k[0] + ax * k[2], dz = sz * k[0] + az * k[2];
        if (time < T_JUMP2 + 0.25f && dx * dx + dz * dz > 0.5f) {
            float want = (float) Math.toDegrees(Math.atan2(-dx, dz));
            float diff = ((want - yaw0) % 360f + 540f) % 360f - 180f;
            yaw0 += diff * 0.12f;
        }
        st.bodyYaw = yaw0;
        st.pitch = -60f * smooth((time - T_JUMP2) / 0.35f);
        st.relativeHeadYaw = 0f;
    }

    /** Zasłanianie się rękami. Wołane z BipedFloatMixin po setAngles. */
    public static void limbs(ModelPart rightArm, ModelPart leftArm, ModelPart rightLeg, ModelPart leftLeg) {
        float u = smooth((time - T_JUMP2 - 0.15f) / 0.3f);
        float shake = 0.08f * (float) Math.sin(time * 40f) * u;
        rightArm.pitch += u * (-2.6f + shake - rightArm.pitch);
        leftArm.pitch += u * (-2.6f - shake - leftArm.pitch);
        rightArm.roll += 0.25f * u;
        leftArm.roll -= 0.25f * u;
        rightLeg.roll += 0.2f * u;
        leftLeg.roll -= 0.2f * u;
    }

    /** Pozycja podstawy {bok, wysokość, głębia} względem ofiary. */
    private static float[] position(float t) {
        if (t < T_JUMP1) {
            float u = Math.min(1f, t / 0.4f);
            return new float[]{-SIDE, 6f * (1f - u * u), BACK};
        }
        if (t < T_JUMP2) {
            float u = Math.min(1f, (t - T_JUMP1) / (T_LAND1 - T_JUMP1));
            return new float[]{-SIDE * (1f - smooth(u)), 3.2f * 4f * u * (1f - u), BACK};
        }
        float u = Math.min(1f, (t - T_JUMP2) / (T_HIT - T_JUMP2));
        // wysoko w górę, chwila na szczycie, potem mocne uderzenie w dół
        float h = u < 0.55f ? 6f * (float) Math.sin(u / 0.55f * Math.PI / 2) : 6f * (1f - (float) Math.pow((u - 0.55f) / 0.45f, 2.4));
        return new float[]{0f, h, BACK * (1f - smooth(u / 0.7f))};
    }

    // ---------------- siatka skoczka (budowana raz) ----------------

    private static final float S = 4.5f / 395f;                    // bloków na piksel zdjęcia
    private static final int MAXM = 1400;
    private static final float[] MV = new float[MAXM * 12];        // wierzchołki (f, y, z)
    private static final float[] MI = new float[MAXM * 3];         // punkt wewnątrz bryły (do normalnej)
    private static final int[] MC = new int[MAXM];
    private static int mn;

    private static final int WHITE = 0xF4F4F2;

    static {
        lathe();
        // szyja: {tył x, tył y, przód x, przód y, pół szerokości}
        loft(new float[][]{
                {155, 270, 268, 268, 52}, {148, 236, 250, 238, 46}, {143, 200, 232, 212, 40}, {146, 160, 224, 185, 37},
                {154, 120, 230, 145, 37}, {166, 90, 245, 100, 35}, {182, 68, 240, 68, 29}, {202, 56, 224, 55, 12}});
        // głowa i pysk: {góra x, góra y, dół x, dół y, pół szerokości}
        loft(new float[][]{
                {208, 70, 180, 125, 24}, {240, 82, 186, 168, 39}, {262, 112, 208, 190, 36}, {276, 143, 236, 193, 26},
                {295, 165, 258, 212, 23}, {315, 180, 275, 228, 25}, {326, 196, 292, 230, 21}, {326, 208, 310, 224, 9}});
        ear(186, 74, 184, 30, 0.2f);
        ear(214, 72, 236, 32, -0.2f);
        mane();
        for (int side = -1; side <= 1; side += 2) {
            disc(244, 118, side * 38.6f, 11, 7, 0xC4C4C2);        // powieka
            disc(246, 119, side * 39.4f, 5, 4, 0x55555A);         // oko
            disc(309, 195, side * 25.8f, 5, 8, 0x8E8E90);         // nozdrze
            stripe(285, 213, 322, 214, side * 25.6f, 3, 0xA9A9A8); // pysk
        }
    }

    private static void quadM(float[][] p, float[] inside, int rgb) {
        if (mn >= MAXM) return;
        for (int k = 0; k < 4; k++) System.arraycopy(p[k], 0, MV, mn * 12 + k * 3, 3);
        System.arraycopy(inside, 0, MI, mn * 3, 3);
        MC[mn++] = rgb;
    }

    private static float[] pt(float px, float py, float z) {
        return new float[]{(px - 212f) * S, (425f - py) * S, z * S};
    }

    /** Podstawa: bryła obrotowa (promień zależny od wysokości). */
    private static void lathe() {
        float[][] pr = {{425, 0}, {424, 68}, {415, 85}, {402, 88}, {392, 83}, {384, 66}, {376, 68}, {364, 79}, {346, 85},
                {326, 83}, {310, 74}, {299, 60}, {293, 68}, {285, 70}, {279, 60}, {272, 65}, {265, 60}, {262, 0}};
        int seg = 24;
        for (int i = 0; i < pr.length - 1; i++) {
            float[] in = pt(212, (pr[i][0] + pr[i + 1][0]) / 2, 0);
            if (i == 0) in = pt(212, 415, 0);
            if (i == pr.length - 2) in = pt(212, 272, 0);
            for (int j = 0; j < seg; j++) {
                double a0 = j * Math.PI * 2 / seg, a1 = (j + 1) * Math.PI * 2 / seg;
                quadM(new float[][]{ring(pr[i], a0), ring(pr[i], a1), ring(pr[i + 1], a1), ring(pr[i + 1], a0)}, in, WHITE);
            }
        }
    }

    private static float[] ring(float[] pr, double a) {
        return pt(212 + (float) Math.cos(a) * pr[1], pr[0], (float) Math.sin(a) * pr[1]);
    }

    /** Gładka bryła z kolejnych eliptycznych przekrojów. */
    private static void loft(float[][] sec) {
        int seg = 16;
        for (int i = 0; i < sec.length - 1; i++) {
            float[] a = sec[i], b = sec[i + 1];
            float[] in = pt((a[0] + a[2] + b[0] + b[2]) / 4, (a[1] + a[3] + b[1] + b[3]) / 4, 0);
            for (int j = 0; j < seg; j++) {
                double g0 = j * Math.PI * 2 / seg, g1 = (j + 1) * Math.PI * 2 / seg;
                quadM(new float[][]{section(a, g0), section(a, g1), section(b, g1), section(b, g0)}, in, WHITE);
            }
        }
        for (float[] end : new float[][]{sec[0], sec[sec.length - 1]}) {          // zaślepki
            float[] mid = pt((end[0] + end[2]) / 2, (end[1] + end[3]) / 2, 0);
            float[] other = end == sec[0] ? sec[1] : sec[sec.length - 2];
            float[] in = pt((other[0] + other[2]) / 2, (other[1] + other[3]) / 2, 0);
            for (int j = 0; j < seg; j++) {
                double g0 = j * Math.PI * 2 / seg, g1 = (j + 1) * Math.PI * 2 / seg;
                quadM(new float[][]{mid, section(end, g0), section(end, g1), mid}, in, WHITE);
            }
        }
    }

    private static float[] section(float[] s, double g) {
        float c = (float) Math.cos(g), sn = (float) Math.sin(g);
        // przekrój lekko "kanciasty" - bardziej jak rzeźba niż rura
        float cc = Math.signum(c) * (float) Math.pow(Math.abs(c), 0.85), ss = Math.signum(sn) * (float) Math.pow(Math.abs(sn), 0.8);
        float k = (cc + 1f) / 2f;
        return pt(s[0] + (s[2] - s[0]) * k, s[1] + (s[3] - s[1]) * k, ss * s[4]);
    }

    private static void ear(float bx, float by, float tx, float ty, float lean) {
        float z = lean > 0 ? 17 : -17;
        float[] tip = pt(tx, ty, z * 1.25f), in = pt(bx, by - 8, z);
        float[][] base = {pt(bx - 16, by, z), pt(bx, by + 2, z + 11), pt(bx + 16, by, z), pt(bx, by + 2, z - 11)};
        for (int i = 0; i < 4; i++) quadM(new float[][]{base[i], base[(i + 1) % 4], tip, tip}, in, WHITE);
    }

    /** Karbowana grzywa wzdłuż karku. */
    private static void mane() {
        float[][] back = {{186, 62}, {168, 88}, {156, 120}, {148, 160}, {145, 200}, {150, 236}, {157, 266}};
        int n = 24;
        for (int i = 0; i < n; i++) {
            float q = i * (back.length - 1f) / n;
            int j = (int) q;
            float u = q - j;
            float px = back[j][0] + (back[j + 1][0] - back[j][0]) * u, py = back[j][1] + (back[j + 1][1] - back[j][1]) * u;
            float dx = back[j + 1][0] - back[j][0], dy = back[j + 1][1] - back[j][1];
            float l = (float) Math.sqrt(dx * dx + dy * dy);
            dx /= l;
            dy /= l;
            float nx = -dy, ny = dx;                    // na zewnątrz karku (do tyłu)
            float h = 5.2f, out = 19f, w = 9f;
            float[][] c = new float[8][];
            for (int k = 0; k < 8; k++) {
                float along = (k & 1) != 0 ? h : -h, o = (k & 2) != 0 ? out : -8f, zz = (k & 4) != 0 ? w : -w;
                if ((k & 2) != 0) along *= 0.7f;
                c[k] = pt(px + dx * along + nx * o, py + dy * along + ny * o, zz);
            }
            float[] in = pt(px + nx * 5, py + ny * 5, 0);
            int[][] faces = {{0, 1, 3, 2}, {4, 5, 7, 6}, {0, 1, 5, 4}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 3, 7, 5}};
            for (int[] f : faces) quadM(new float[][]{c[f[0]], c[f[1]], c[f[2]], c[f[3]]}, in, i % 2 == 0 ? WHITE : 0xDADAD8);
        }
    }

    private static void disc(float px, float py, float z, float rx, float ry, int rgb) {
        float[] mid = pt(px, py, z), in = pt(px, py, z - Math.signum(z) * 10);
        for (int i = 0; i < 8; i += 2) {
            double a0 = i * Math.PI / 4, a1 = (i + 1) * Math.PI / 4, a2 = (i + 2) * Math.PI / 4;
            quadM(new float[][]{mid, pt(px + rx * (float) Math.cos(a0), py + ry * (float) Math.sin(a0), z),
                    pt(px + rx * (float) Math.cos(a1), py + ry * (float) Math.sin(a1), z),
                    pt(px + rx * (float) Math.cos(a2), py + ry * (float) Math.sin(a2), z)}, in, rgb);
        }
    }

    private static void stripe(float x0, float y0, float x1, float y1, float z, float w, int rgb) {
        quadM(new float[][]{pt(x0, y0 - w, z), pt(x1, y1 - w, z), pt(x1, y1 + w, z), pt(x0, y0 + w, z)},
                pt((x0 + x1) / 2, y0, z - Math.signum(z) * 10), rgb);
    }

    // ---------------- render ----------------

    private static final float[] V = new float[(MAXM + 64) * 12];
    private static final int[] C = new int[MAXM + 64];
    private static final long[] KEY = new long[MAXM + 64];

    static void render(WorldRenderContext ctx, float t) {
        MatrixStack ms = ctx.matrices();
        VertexConsumerProvider vcp = ctx.consumers();
        if (ms == null || vcp == null) return;
        Vec3d cam = MinecraftClient.getInstance().gameRenderer.getCamera().getCameraPos();
        VertexConsumer vc = vcp.getBuffer(RenderLayers.debugQuads());
        Matrix4f m = ms.peek().getPositionMatrix();
        float fade = 1f - smooth((t - T_FADE) / (T_END - T_FADE));
        float alpha = smooth(t / 0.2f) * fade;
        if (alpha <= 0.01f) return;
        float ox = (float) (baseX - cam.x), oy = (float) (baseY - cam.y), oz = (float) (baseZ - cam.z);
        if (t >= T_HIT) impact(vc, m, ox, oy + 0.02f, oz, t - T_HIT, fade);

        float[] p = position(t);
        // ugięcie po każdym lądowaniu i pochylenie w locie
        float squash = 0f;
        for (float land : new float[]{0.4f, T_LAND1, T_HIT}) {
            float k = t - land;
            if (k > 0f) squash += 0.13f * (float) (Math.exp(-9f * k) * Math.cos(16f * k));
        }
        float lean = 0f;
        if (t > T_JUMP1 && t < T_LAND1) lean = 0.3f * (float) Math.sin((t - T_JUMP1) / (T_LAND1 - T_JUMP1) * Math.PI * 2);
        if (t > T_JUMP2 && t < T_HIT) lean = 0.35f * (float) Math.sin((t - T_JUMP2) / (T_HIT - T_JUMP2) * Math.PI * 2);
        float c = (float) Math.cos(lean), s = (float) Math.sin(lean);

        int n = 0;
        float[] w = new float[15];
        for (int q = 0; q < mn; q++) {
            for (int k = 0; k < 5; k++) {
                float[] src = k < 4 ? MV : MI;
                int o = k < 4 ? q * 12 + k * 3 : q * 3;
                float f = src[o], y = src[o + 1] * (1f - squash), z = src[o + 2];
                float f2 = f * c + (y - 1.2f) * s, y2 = -f * s + (y - 1.2f) * c + 1.2f;      // pochylenie
                w[k * 3] = ox + sx * (p[0] + f2) + ax * (p[2] + z);
                w[k * 3 + 1] = oy + p[1] + y2;
                w[k * 3 + 2] = oz + sz * (p[0] + f2) + az * (p[2] + z);
            }
            // normalna z przekątnych, skierowana od środka bryły
            float ux = w[6] - w[0], uy = w[7] - w[1], uz = w[8] - w[2];
            float vx = w[9] - w[3], vy = w[10] - w[4], vz = w[11] - w[5];
            float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
            float nl = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (nl < 1e-9f) continue;
            float cx = (w[0] + w[3] + w[6] + w[9]) / 4, cy = (w[1] + w[4] + w[7] + w[10]) / 4, cz = (w[2] + w[5] + w[8] + w[11]) / 4;
            if (nx * (cx - w[12]) + ny * (cy - w[13]) + nz * (cz - w[14]) < 0) nl = -nl;
            nx /= nl;
            ny /= nl;
            nz /= nl;
            if (nx * cx + ny * cy + nz * cz >= 0f) continue;                  // tył - niewidoczny
            float light = nx * (sx * 0.45f - ax * 0.45f) + ny * 0.75f + nz * (sz * 0.45f - az * 0.45f);
            float lit = 0.68f + 0.32f * Math.max(-0.35f, Math.min(1f, light));
            int rgb = MC[q];
            C[n] = argb(alpha, ((int) (((rgb >> 16) & 0xFF) * lit) << 16) | ((int) (((rgb >> 8) & 0xFF) * lit) << 8)
                    | (int) ((rgb & 0xFF) * lit));
            System.arraycopy(w, 0, V, n * 12, 12);
            KEY[n] = ((long) Float.floatToIntBits(cx * cx + cy * cy + cz * cz) << 32) | n;
            n++;
        }
        Arrays.sort(KEY, 0, n);
        for (int i = n - 1; i >= 0; i--) {
            int f = (int) KEY[i], o = f * 12;
            for (int k = 0; k < 4; k++) vc.vertex(m, V[o + k * 3], V[o + k * 3 + 1], V[o + k * 3 + 2]).color(C[f]);
            for (int k = 3; k >= 0; k--) vc.vertex(m, V[o + k * 3], V[o + k * 3 + 1], V[o + k * 3 + 2]).color(C[f]);
        }
    }

    /** Fala i pył po przygnieceniu. */
    private static void impact(VertexConsumer vc, Matrix4f m, float ox, float y, float oz, float k, float fade) {
        float u = k / 0.6f;
        if (u < 1f) {
            float rad = 1.1f + 2.8f * (1f - (1f - u) * (1f - u));
            int col = argb(0.7f * (1f - u), 0xFFFFFF);
            for (int i = 0; i < 32; i++) {
                double a0 = i * Math.PI / 16, a1 = (i + 1) * Math.PI / 16;
                float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
                float in = rad - 0.3f * (1f - u);
                flat(vc, m, col, ox + c0 * in, y, oz + s0 * in, ox + c0 * rad, oz + s0 * rad,
                        ox + c1 * rad, oz + s1 * rad, ox + c1 * in, oz + s1 * in);
            }
        }
        // odłamki ziemi i pył rozrzucone dookoła
        for (int i = 0; i < 60; i++) {
            float a = i * 2.39996f, v = 1.2f + (i % 7) * 0.3f, vy = 1.5f + (i % 5) * 0.6f;
            float q = Math.min(k, vy / 4.5f);
            float r = 1.05f + v * q, h = 0.04f + (i % 3) * 0.025f;
            float px = ox + (float) Math.cos(a) * r, pz = oz + (float) Math.sin(a) * r;
            float py = y + Math.max(0f, vy * q - 4.5f * q * q);
            flat(vc, m, argb(fade, i % 2 == 0 ? 0x8A7A64 : 0xC9BFB0), px - h, py, pz - h, px + h, pz - h, px + h, pz + h, px - h, pz + h);
        }
    }

    private static void flat(VertexConsumer v, Matrix4f m, int c, float x0, float y, float z0, float x1, float z1,
                             float x2, float z2, float x3, float z3) {
        v.vertex(m, x0, y, z0).color(c);
        v.vertex(m, x1, y, z1).color(c);
        v.vertex(m, x2, y, z2).color(c);
        v.vertex(m, x3, y, z3).color(c);
        v.vertex(m, x3, y, z3).color(c);
        v.vertex(m, x2, y, z2).color(c);
        v.vertex(m, x1, y, z1).color(c);
        v.vertex(m, x0, y, z0).color(c);
    }

    private static float smooth(float u) {
        u = Math.max(0f, Math.min(1f, u));
        return u * u * (3f - 2f * u);
    }

    private static int argb(float a, int rgb) {
        return ((int) (Math.max(0f, Math.min(1f, a)) * 255f) << 24) | (rgb & 0xFFFFFF);
    }
}
