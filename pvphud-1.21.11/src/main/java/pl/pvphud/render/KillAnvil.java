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
 * Efekt zabójstwa "Kowadło": kreskówkowe - cień pod ofiarą, spojrzenie w górę, wielkie kowadło "16T" spada,
 * robi z gracza naleśnik, wyskakuje "BONK!" i krążą gwiazdki.
 *
 * Układ modelu: f = w prawo z kamery (tam róg kowadła), y = w górę, z = od kamery.
 */
public final class KillAnvil {
    private KillAnvil() {}

    // ---------------- oś czasu (sekundy) ----------------
    private static final float T_FALL = 1.5f;          // kowadło zaczyna spadać
    private static final float T_HIT = 2.3f;
    private static final float T_FADE = T_HIT + 2.6f;
    static final float T_END = T_FADE + 0.6f;
    private static final float DROP = 13f;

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
        KillCrystals.beginBody(feet, KillCrystals.ANVIL);
    }

    // ---------------- ciało ofiary ----------------

    static float bodyAlpha(float t) {
        return 1f - smooth((t - T_FADE) / (T_END - T_FADE));
    }

    static void transformBody(MatrixStack ms, double x, double y, double z, float t) {
        time = t;
        float f = smooth(t / 0.3f);
        ms.translate((baseX - x) * f, (baseY - y) * f, (baseZ - z) * f);
        if (t >= T_HIT) ms.scale(1.9f, 0.05f, 1.9f);
    }

    /** Patrzy w dół na cień, potem w górę, a na końcu prosto w kamerę ("ups"). */
    static void aimBody(LivingEntityRenderState st) {
        st.bodyYaw = (float) Math.toDegrees(Math.atan2(ax, -az));
        float down = smooth((time - 0.35f) / 0.25f) * (1f - smooth((time - 1.0f) / 0.2f));
        float up = smooth((time - 1.05f) / 0.25f) * (1f - smooth((time - 1.9f) / 0.12f));
        st.pitch = 50f * down - 70f * up;
        st.relativeHeadYaw = 0f;
    }

    /** Po spojrzeniu w kamerę: bezradne rozłożenie rąk i drżenie nóg. Wołane z BipedFloatMixin. */
    public static void limbs(ModelPart rightArm, ModelPart leftArm, ModelPart rightLeg, ModelPart leftLeg) {
        float u = smooth((time - 1.95f) / 0.15f);
        float shake = 0.1f * (float) Math.sin(time * 45f) * u;
        rightArm.roll += u * 1.1f + shake;
        leftArm.roll -= u * 1.1f - shake;
        rightArm.pitch -= 0.35f * u;
        leftArm.pitch -= 0.35f * u;
        rightLeg.roll += 0.08f * u + shake * 0.5f;
        leftLeg.roll -= 0.08f * u - shake * 0.5f;
    }

    /** Wysokość spodu kowadła nad ziemią. */
    private static float height(float t) {
        if (t < T_HIT) {
            float u = clamp01((t - T_FALL) / (T_HIT - T_FALL));
            return 0.1f + DROP * (1f - (float) Math.pow(u, 2.3));
        }
        float k = t - T_HIT;
        float b = k < 0.34f ? 0.55f * (float) Math.sin(Math.PI * k / 0.34f) : k < 0.5f ? 0.12f * (float) Math.sin(Math.PI * (k - 0.34f) / 0.16f) : 0f;
        return 0.1f + b;
    }

    // ---------------- siatka kowadła (budowana raz) ----------------

    private static final int MAXM = 64;
    private static final float[] MV = new float[MAXM * 12];
    private static final float[] MI = new float[MAXM * 3];
    private static final int[] MCOL = new int[MAXM];
    private static int mn;

    private static final int IRON = 0x50545E, DARK = 0x3A3D45, FACE = 0x8A909C;

    static {
        box(-0.85f, 0.85f, 0f, 0.32f, 0.6f, DARK);                                   // podstawa
        solid(-0.68f, 0.68f, 0.32f, 0.5f, -0.38f, 0.38f, 0.58f, 0.62f, 0.4f, IRON);  // stopa
        solid(-0.38f, 0.38f, 0.58f, 0.34f, -0.34f, 0.34f, 1.0f, 1.0f, 0.34f, IRON);  // talia
        solid(-0.34f, 0.34f, 1.0f, 0.34f, -0.9f, 0.95f, 1.3f, 1.3f, 0.55f, IRON);    // rozszerzenie
        box(-0.95f, 1.0f, 1.3f, 1.82f, 0.58f, IRON);                                  // blat
        box(-0.95f, 1.0f, 1.82f, 1.9f, 0.58f, FACE);                                  // jasna powierzchnia
        solid(1.0f, 1.0f, 1.34f, 0.5f, 1.95f, 1.95f, 1.74f, 1.8f, 0.04f, IRON);      // róg
        box(-1.3f, -0.95f, 1.55f, 1.9f, 0.45f, DARK);                                 // ogon
    }

    private static void box(float x0, float x1, float y0, float y1, float hz, int rgb) {
        solid(x0, x1, y0, hz, x0, x1, y1, y1, hz, rgb);
    }

    /** Bryła o 8 rogach: dolny prostokąt (bx0..bx1, y0) i górny (tx0..tx1, od ty0 z lewej do ty1 z prawej). */
    private static void solid(float bx0, float bx1, float y0, float bz, float tx0, float tx1, float ty0, float ty1, float tz, int rgb) {
        boolean horn = bx0 == bx1;          // róg: przekrój pionowy po lewej i po prawej
        float[][] c;
        if (horn) {
            c = new float[][]{
                    {bx0, y0, -bz}, {bx0, 1.86f, -bz}, {bx0, 1.86f, bz}, {bx0, y0, bz},
                    {tx0, ty0, -tz}, {tx0, ty1, -tz}, {tx0, ty1, tz}, {tx0, ty0, tz}};
        } else {
            c = new float[][]{
                    {bx0, y0, -bz}, {bx1, y0, -bz}, {bx1, y0, bz}, {bx0, y0, bz},
                    {tx0, ty0, -tz}, {tx1, ty1, -tz}, {tx1, ty1, tz}, {tx0, ty0, tz}};
        }
        float[] in = new float[3];
        for (float[] p : c) for (int k = 0; k < 3; k++) in[k] += p[k] / 8f;
        int[][] faces = {{0, 1, 2, 3}, {4, 5, 6, 7}, {0, 1, 5, 4}, {1, 2, 6, 5}, {2, 3, 7, 6}, {3, 0, 4, 7}};
        for (int[] f : faces) {
            for (int k = 0; k < 4; k++) System.arraycopy(c[f[k]], 0, MV, mn * 12 + k * 3, 3);
            System.arraycopy(in, 0, MI, mn * 3, 3);
            MCOL[mn++] = rgb;
        }
    }

    // ---------------- napisy z pikseli ----------------

    private static final String[][] GLYPHS = {
            {"1", ".#.", "##.", ".#.", ".#.", "###"},
            {"6", "###", "#..", "###", "#.#", "###"},
            {"T", "###", ".#.", ".#.", ".#.", ".#."},
            {"B", "##.", "#.#", "##.", "#.#", "##."},
            {"O", "###", "#.#", "#.#", "#.#", "###"},
            {"N", "#..#", "##.#", "#.##", "#..#", "#..#"},
            {"K", "#.#", "#.#", "##.", "#.#", "#.#"},
            {"!", "#", "#", "#", ".", "#"}};

    private static String[] glyph(char ch) {
        for (String[] g : GLYPHS) if (g[0].charAt(0) == ch) return g;
        return GLYPHS[0];
    }

    private static int textWidth(String s) {
        int w = -1;
        for (int i = 0; i < s.length(); i++) w += glyph(s.charAt(i))[1].length() + 1;
        return w;
    }

    /** Napis wyśrodkowany w (f, y) na głębokości z; grow powiększa każdy piksel (obwódka). */
    private static void text(String s, float f, float y, float z, float px, float grow, int col) {
        float x = f - textWidth(s) * px / 2f;
        for (int i = 0; i < s.length(); i++) {
            String[] g = glyph(s.charAt(i));
            for (int row = 0; row < 5; row++) {
                for (int c = 0; c < g[row + 1].length(); c++) {
                    if (g[row + 1].charAt(c) != '#') continue;
                    float x0 = x + c * px - grow, x1 = x + (c + 1) * px + grow;
                    float y1 = y + (2.5f - row) * px + grow, y0 = y + (1.5f - row) * px - grow;
                    quad(col, x0, y0, z, x1, y0, z, x1, y1, z, x0, y1, z);
                }
            }
            x += (g[1].length() + 1) * px;
        }
    }

    // ---------------- render ----------------

    private static VertexConsumer vc;
    private static Matrix4f m;
    private static float ox, oy, oz;

    private static final float[] V = new float[MAXM * 12];
    private static final int[] C = new int[MAXM];
    private static final long[] KEY = new long[MAXM];

    /** Wierzchołek w układzie kowadła. */
    private static void v(float f, float y, float z, int col) {
        vc.vertex(m, ox + sx * f + ax * z, oy + y, oz + sz * f + az * z).color(col);
    }

    private static void quad(int col, float f0, float y0, float z0, float f1, float y1, float z1,
                             float f2, float y2, float z2, float f3, float y3, float z3) {
        v(f0, y0, z0, col);
        v(f1, y1, z1, col);
        v(f2, y2, z2, col);
        v(f3, y3, z3, col);
        v(f3, y3, z3, col);
        v(f2, y2, z2, col);
        v(f1, y1, z1, col);
        v(f0, y0, z0, col);
    }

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
        float fade = 1f - smooth((t - T_FADE) / (T_END - T_FADE));
        if (fade <= 0.01f) return;

        shadow(t, fade);
        if (t >= T_HIT) impact(t - T_HIT, fade);
        if (t >= T_FALL) {
            float h = height(t);
            if (t < T_HIT) speedLines(h, t);
            anvil(h, fade, smooth((t - T_FALL) / 0.12f));
        }
        if (t >= T_HIT + 0.05f) {
            float k = t - T_HIT - 0.05f;
            float pop = smooth(k / 0.18f) * (1f + 0.35f * (float) Math.sin(Math.PI * clamp01(k / 0.36f)));
            float a = fade * (1f - smooth((k - 1.3f) / 0.3f));
            if (a > 0.01f && pop > 0.05f) {
                float px = 0.13f * pop, y = 2.9f + 0.25f * smooth(k / 1.5f);
                text("BONK!", -0.3f, y, -0.72f, px, px * 0.45f, argb(a, 0x3A1500));
                text("BONK!", -0.3f, y, -0.74f, px, 0f, argb(a, 0xFFE23D));
            }
        }
        if (t >= T_HIT + 0.45f) stars(t, fade * smooth((t - T_HIT - 0.45f) / 0.25f));
    }

    private static void anvil(float h, float fade, float in) {
        float alpha = fade * in;
        if (alpha <= 0.01f) return;
        int n = 0;
        float[] w = new float[15];
        for (int q = 0; q < mn; q++) {
            for (int k = 0; k < 5; k++) {
                float[] src = k < 4 ? MV : MI;
                int o = k < 4 ? q * 12 + k * 3 : q * 3;
                float f = src[o], y = src[o + 1], z = src[o + 2];
                w[k * 3] = ox + sx * f + ax * z;
                w[k * 3 + 1] = oy + h + y;
                w[k * 3 + 2] = oz + sz * f + az * z;
            }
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
            if (nx * cx + ny * cy + nz * cz >= 0f) continue;
            float light = nx * (sx * 0.4f - ax * 0.5f) + ny * 0.75f + nz * (sz * 0.4f - az * 0.5f);
            float lit = 0.72f + 0.38f * Math.max(-0.35f, Math.min(1f, light));
            int rgb = MCOL[q];
            int r = Math.min(255, (int) (((rgb >> 16) & 0xFF) * lit)), g = Math.min(255, (int) (((rgb >> 8) & 0xFF) * lit)),
                    b = Math.min(255, (int) ((rgb & 0xFF) * lit));
            C[n] = argb(alpha, (r << 16) | (g << 8) | b);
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
        // "16T" na blacie od strony kamery
        text("16T", 0.02f, h + 1.56f, -0.6f, 0.085f, 0f, argb(alpha, 0xF2F2F2));
    }

    private static void shadow(float t, float fade) {
        float grow = smooth((t - 0.3f) / (T_HIT - 0.3f));
        if (t < 0.3f) return;
        float r = 0.35f + 1.15f * grow * grow;
        int col = argb((0.35f + 0.3f * grow) * fade, 0x000000);
        for (int i = 0; i < 32; i++) {
            double a0 = i * Math.PI / 16, a1 = (i + 1) * Math.PI / 16;
            quad(col, 0, 0.015f, 0, (float) Math.cos(a0) * r, 0.015f, (float) Math.sin(a0) * r * 0.75f,
                    (float) Math.cos(a1) * r, 0.015f, (float) Math.sin(a1) * r * 0.75f, 0, 0.015f, 0);
        }
    }

    /** Kreskówkowe kreski pędu nad spadającym kowadłem. */
    private static void speedLines(float h, float t) {
        float a = smooth((t - T_FALL - 0.1f) / 0.2f);
        if (a <= 0.01f) return;
        for (int i = 0; i < 9; i++) {
            float f = -1.1f + i * 0.28f, z = (i % 3 - 1) * 0.35f;
            float y0 = h + 2.15f + (i % 4) * 0.18f, y1 = y0 + 1.2f + (i % 3) * 0.6f;
            quad(argb(0.8f * a, 0xFFFFFF), f - 0.025f, y0, z, f + 0.025f, y0, z, f + 0.005f, y1, z, f - 0.005f, y1, z);
        }
    }

    /** Fala, pęknięcia w ziemi i kłęby kurzu. */
    private static void impact(float k, float fade) {
        // pęknięcia
        for (int i = 0; i < 9; i++) {
            float a = i * 0.698f + 0.2f, len = (1.0f + (i % 3) * 0.45f) * smooth(k / 0.15f);
            float r = 0.9f, pf = (float) Math.cos(a) * r, pz = (float) Math.sin(a) * r;
            for (int j = 1; j <= 3; j++) {
                float b = a + (j % 2 == 0 ? -0.22f : 0.22f), r2 = r + len * j / 3f;
                float nf = (float) Math.cos(b) * r2, nz = (float) Math.sin(b) * r2;
                float w = 0.07f * (1f - j / 4f);
                float wf = -(float) Math.sin(a) * w, wz = (float) Math.cos(a) * w;
                quad(argb(0.85f * fade, 0x15120E), pf - wf, 0.025f, pz - wz, pf + wf, 0.025f, pz + wz,
                        nf + wf * 0.6f, 0.025f, nz + wz * 0.6f, nf - wf * 0.6f, 0.025f, nz - wz * 0.6f);
                pf = nf;
                pz = nz;
            }
        }
        float u = k / 0.5f;
        if (u < 1f) {
            float rad = 1.2f + 2.6f * (1f - (1f - u) * (1f - u));
            int col = argb(0.75f * (1f - u), 0xFFFFFF);
            for (int i = 0; i < 32; i++) {
                double a0 = i * Math.PI / 16, a1 = (i + 1) * Math.PI / 16;
                float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
                float in = rad - 0.3f * (1f - u);
                quad(col, c0 * in, 0.03f, s0 * in, c0 * rad, 0.03f, s0 * rad, c1 * rad, 0.03f, s1 * rad, c1 * in, 0.03f, s1 * in);
            }
        }
        // okrągłe kłęby kurzu
        float q = k / 0.9f;
        if (q >= 1f) return;
        float out = 1f - (1f - q) * (1f - q);
        for (int i = 0; i < 14; i++) {
            float a = i * 0.4488f;
            float r = 1.0f + out * (1.0f + (i % 3) * 0.35f);
            float f = (float) Math.cos(a) * r, z = (float) Math.sin(a) * r * 0.7f;
            float rad = (0.22f + (i % 4) * 0.06f) * (0.6f + out);
            float y = rad * 0.7f + 0.3f * out * (i % 2);
            int col = argb(0.85f * (1f - q), i % 2 == 0 ? 0xD8CFC0 : 0xB9AE9C);
            for (int j = 0; j < 10; j++) {
                double b0 = j * Math.PI / 5, b1 = (j + 1) * Math.PI / 5;
                quad(col, f, y, z, f + (float) Math.cos(b0) * rad, y + (float) Math.sin(b0) * rad, z,
                        f + (float) Math.cos(b1) * rad, y + (float) Math.sin(b1) * rad, z, f, y, z);
            }
        }
    }

    /** Gwiazdki krążące nad kowadłem. */
    private static void stars(float t, float alpha) {
        if (alpha <= 0.01f) return;
        for (int i = 0; i < 5; i++) {
            float a = t * 3.2f + i * 1.2566f;
            float f = (float) Math.cos(a) * 1.15f, z = (float) Math.sin(a) * 0.6f;
            float y = 2.35f + 0.08f * (float) Math.sin(t * 7f + i);
            star(f, y, z - 0.01f, 0.25f, t * 2f + i, argb(alpha, 0x8A5A00));
            star(f, y, z - 0.02f, 0.18f, t * 2f + i, argb(alpha, 0xFFE23D));
        }
    }

    private static void star(float f, float y, float z, float r, float rot, int col) {
        for (int i = 0; i < 5; i++) {
            float a = rot + i * 1.2566f;
            float l = a - 0.628f, rr = a + 0.628f, in = r * 0.45f;
            quad(col, f, y, z, f + (float) Math.cos(l) * in, y + (float) Math.sin(l) * in, z,
                    f + (float) Math.cos(a) * r, y + (float) Math.sin(a) * r, z,
                    f + (float) Math.cos(rr) * in, y + (float) Math.sin(rr) * in, z);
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
