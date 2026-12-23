package pl.pvphud.render;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.Camera;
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
import org.joml.Vector3f;

import java.util.Random;

/**
 * Efekt zabójstwa "Boży promień": z nieba uderza w zabitego żółty snop światła, ofiara unosi głowę i rozsypuje się
 * w pył. Gdy promień zgaśnie, kupka pyłu leży jeszcze 2 sekundy i znika.
 *
 * Ciało (czysty model, "duch", zanikanie) obsługuje KillCrystals; tu jest promień, pył i poza.
 */
public final class KillRay {
    private KillRay() {}

    // ---------------- oś czasu (sekundy) ----------------
    private static final float T_HIT = 0.25f;                 // promień dociera do ziemi
    private static final float T_DUST = 0.85f;                // ofiara zaczyna się rozsypywać (od głowy w dół)
    private static final float DUST_TIME = 0.45f;
    private static final float T_BEAM_OFF = 2.0f;             // promień zaczyna gasnąć
    private static final float BEAM_FADE = 0.45f;
    private static final float T_PILE_OFF = T_BEAM_OFF + BEAM_FADE + 2.0f;
    static final float T_END = T_PILE_OFF + 0.6f;

    private static final float RADIUS = 0.55f;                // hitbox 0.6 szerokości + ok. 0.5 bloku
    private static final float SKY = 40f;
    private static final int SEG = 20;

    private static double baseX, baseY, baseZ;                // pod ofiarą, na ziemi
    private static float time;

    private static final int N = 420;
    private static final float[] X = new float[N], Y = new float[N], Z = new float[N];
    private static final float[] VX = new float[N], VY = new float[N], VZ = new float[N];
    private static final float[] BORN = new float[N], SIZE = new float[N], REST = new float[N];
    private static final int[] COL = new int[N];

    public static void start(Vec3d feet) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (feet == null || mc.world == null || mc.player == null) return;
        double gy = feet.y;
        BlockHitResult down = mc.world.raycast(new RaycastContext(feet.add(0, 0.5, 0), feet.add(0, -12, 0),
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player));
        if (down.getType() != HitResult.Type.MISS) gy = down.getPos().y;
        baseX = feet.x;
        baseY = gy;
        baseZ = feet.z;
        time = 0f;

        Random r = new Random();
        for (int i = 0; i < N; i++) {
            float h = r.nextFloat() * 1.85f;                                  // wysokość na ciele
            double a = r.nextDouble() * Math.PI * 2;
            float rad = (float) Math.sqrt(r.nextDouble()) * 0.3f;
            X[i] = (float) Math.cos(a) * rad;
            Y[i] = h;
            Z[i] = (float) Math.sin(a) * rad;
            float push = 0.25f + r.nextFloat() * 0.6f;
            VX[i] = (float) Math.cos(a) * push;
            VZ[i] = (float) Math.sin(a) * push;
            VY[i] = r.nextFloat() * 0.5f;
            BORN[i] = T_DUST + (1f - h / 1.85f) * DUST_TIME;
            SIZE[i] = 0.022f + r.nextFloat() * 0.028f;
            // wysokość spoczynku: wyżej w środku, żeby powstała kupka
            REST[i] = 0.012f + r.nextFloat() * r.nextFloat() * 0.22f * Math.max(0f, 1f - rad / 0.3f);
            float k = r.nextFloat();
            COL[i] = k < 0.12f ? 0xFFD766 : mix(0x4A443C, 0xB9AE9A, r.nextFloat());
        }
        KillCrystals.beginBody(feet, KillCrystals.RAY);
    }

    // ---------------- ciało (wołane z KillCrystals) ----------------

    static float bodyAlpha(float t) {
        return 1f - smooth((t - T_DUST) / DUST_TIME);
    }

    static void transformBody(MatrixStack ms, double x, double y, double z, float t) {
        time = t;
        float u = smooth(t / T_HIT);
        ms.translate((baseX - x) * u, (baseY - y) * u, (baseZ - z) * u);
    }

    /** Ofiara zadziera głowę w stronę światła. */
    static void aimBody(LivingEntityRenderState st) {
        st.pitch = -65f * smooth((time - T_HIT) / 0.3f);
        st.relativeHeadYaw = 0f;
    }

    /** Ręce lekko rozłożone. Wołane z BipedFloatMixin po setAngles. */
    public static void limbs(ModelPart rightArm, ModelPart leftArm) {
        float u = smooth((time - T_HIT) / 0.4f);
        rightArm.roll += 0.55f * u;
        leftArm.roll -= 0.55f * u;
    }

    // ---------------- render ----------------

    static void render(WorldRenderContext ctx, float t) {
        MatrixStack ms = ctx.matrices();
        VertexConsumerProvider vcp = ctx.consumers();
        if (ms == null || vcp == null) return;
        Camera camera = MinecraftClient.getInstance().gameRenderer.getCamera();
        Vec3d cam = camera.getCameraPos();
        VertexConsumer vc = vcp.getBuffer(RenderLayers.debugQuads());
        Matrix4f m = ms.peek().getPositionMatrix();
        float ox = (float) (baseX - cam.x), oy = (float) (baseY - cam.y), oz = (float) (baseZ - cam.z);

        dust(vc, m, camera, ox, oy, oz, t);

        float a = smooth(t / 0.12f) * (1f - smooth((t - T_BEAM_OFF) / BEAM_FADE));
        if (a <= 0.01f) return;
        float fall = smooth(t / T_HIT);                                        // czoło promienia zjeżdża z nieba
        float bottom = oy + SKY * (1f - fall);
        float flash = t < T_HIT ? 0f : (float) Math.exp(-(t - T_HIT) * 7f);    // rozbłysk przy uderzeniu
        float pulse = 1f + 0.04f * (float) Math.sin(t * 17f);
        float w = RADIUS * pulse * (1f + 0.45f * flash) * (0.55f + 0.45f * a);

        // warstwy od środka: biały rdzeń, złoto, miękka poświata
        tube(vc, m, ox, bottom, oz, oy + SKY, w * 0.45f, argb(0.34f * a, 0xFFFBE6), t, 0f);
        tube(vc, m, ox, bottom, oz, oy + SKY, w * 0.75f, argb(0.20f * a, 0xFFE680), t, 0f);
        tube(vc, m, ox, bottom, oz, oy + SKY, w, argb(0.14f * a, 0xFFD23A), t, 0.6f);
        tube(vc, m, ox, bottom, oz, oy + SKY, w * 1.45f, argb(0.05f * a, 0xFFC21A), t, -0.4f);

        // wąskie smugi światła krążące po brzegu
        for (int i = 0; i < 7; i++) {
            double ang = i * Math.PI * 2 / 7 + t * (i % 2 == 0 ? 0.9 : -0.7);
            float rr = w * (1.05f + 0.25f * (float) Math.sin(t * 3f + i * 2f));
            float sx = ox + (float) Math.cos(ang) * rr, sz = oz + (float) Math.sin(ang) * rr;
            float hw = 0.025f;
            float tx = (float) -Math.sin(ang) * hw, tz = (float) Math.cos(ang) * hw;
            float al = a * (0.25f + 0.2f * (float) Math.sin(t * 6f + i));
            quad(vc, m, argb(al, 0xFFF2B0), sx - tx, bottom, sz - tz, sx + tx, bottom, sz + tz,
                    sx + tx, oy + SKY, sz + tz, sx - tx, oy + SKY, sz - tz);
        }
        if (t < T_HIT) return;

        // świetlisty krąg na ziemi i fala po uderzeniu
        ring(vc, m, ox, oy + 0.02f, oz, 0f, w * 1.5f, argb(0.30f * a, 0xFFE066));
        ring(vc, m, ox, oy + 0.025f, oz, w * 1.6f, w * 1.75f, argb(0.65f * a, 0xFFF0A0));
        float k = (t - T_HIT) / 0.5f;
        if (k < 1f) {
            float rad = w + 2.4f * (1f - (1f - k) * (1f - k));
            ring(vc, m, ox, oy + 0.03f, oz, rad - 0.2f, rad, argb(0.7f * (1f - k), 0xFFFFFF));
        }

        // drobinki światła unoszące się w promieniu
        Vector3f rv = new Vector3f(1, 0, 0).rotate(camera.getRotation());
        Vector3f up = new Vector3f(0, 1, 0).rotate(camera.getRotation());
        for (int i = 0; i < 40; i++) {
            float ph = (i * 0.618f) % 1f;
            float hh = (ph * 5f + t * (0.8f + ph)) % 5f;
            double ang = ((i * 0.7549f) % 1f) * 6.2832f + t * 1.3;
            float rr = w * (0.2f + 0.8f * ((i * 0.381f) % 1f));
            billboard(vc, m, ox + (float) Math.cos(ang) * rr, oy + hh, oz + (float) Math.sin(ang) * rr, 0.025f,
                    argb(a * (1f - hh / 5f), 0xFFFFE0), rv, up);
        }
    }

    /** Pył: spada z ciała i zostaje na ziemi. Pozycja liczona z czasu, więc nie zależy od FPS. */
    private static void dust(VertexConsumer vc, Matrix4f m, Camera camera, float ox, float oy, float oz, float t) {
        float fade = 1f - smooth((t - T_PILE_OFF) / (T_END - T_PILE_OFF));
        if (fade <= 0.01f) return;
        Vector3f r = new Vector3f(1, 0, 0).rotate(camera.getRotation());
        Vector3f u = new Vector3f(0, 1, 0).rotate(camera.getRotation());
        final float g = 7f;
        for (int i = 0; i < N; i++) {
            float k = t - BORN[i];
            if (k < 0f) continue;
            float tl = (VY[i] + (float) Math.sqrt(VY[i] * VY[i] + 2f * g * Math.max(0f, Y[i] - REST[i]))) / g;   // czas lądowania
            float q = Math.min(k, tl);
            float x = ox + X[i] + VX[i] * q, z = oz + Z[i] + VZ[i] * q;
            float h = SIZE[i];
            if (k < tl) {
                billboard(vc, m, x, oy + Y[i] + VY[i] * q - 0.5f * g * q * q, z, h, argb(fade, COL[i]), r, u);
            } else {
                float y = oy + REST[i];
                quad(vc, m, argb(fade, COL[i]), x - h, y, z - h, x + h, y, z - h, x + h, y, z + h, x - h, y, z + h);
            }
        }
    }

    // ---------------- geometria ----------------

    /** Pionowa rura światła; w górę coraz bardziej przezroczysta. twist != 0 daje falujące pasy jasności. */
    private static void tube(VertexConsumer vc, Matrix4f m, float cx, float y0, float cz, float y1, float rad,
                             int col, float t, float twist) {
        if (y1 - y0 < 0.01f) return;
        int rgb = col & 0xFFFFFF;
        float base = (col >>> 24) / 255f;
        float mid = Math.min(y1, y0 + 9f);
        for (int i = 0; i < SEG; i++) {
            double a0 = i * Math.PI * 2 / SEG, a1 = (i + 1) * Math.PI * 2 / SEG;
            float x0 = cx + (float) Math.cos(a0) * rad, z0 = cz + (float) Math.sin(a0) * rad;
            float x1 = cx + (float) Math.cos(a1) * rad, z1 = cz + (float) Math.sin(a1) * rad;
            float al = base * (twist == 0f ? 1f : 1f + 0.55f * (float) Math.sin(a0 * 5 + t * 6f * twist));
            quad(vc, m, argb(al, rgb), x0, y0, z0, x1, y0, z1, x1, mid, z1, x0, mid, z0);
            if (y1 > mid) quad(vc, m, argb(al * 0.55f, rgb), x0, mid, z0, x1, mid, z1, x1, y1, z1, x0, y1, z0);
        }
    }

    private static void ring(VertexConsumer vc, Matrix4f m, float cx, float y, float cz, float in, float out, int col) {
        for (int i = 0; i < SEG; i++) {
            double a0 = i * Math.PI * 2 / SEG, a1 = (i + 1) * Math.PI * 2 / SEG;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            quad(vc, m, col, cx + c0 * in, y, cz + s0 * in, cx + c0 * out, y, cz + s0 * out,
                    cx + c1 * out, y, cz + s1 * out, cx + c1 * in, y, cz + s1 * in);
        }
    }

    private static void billboard(VertexConsumer vc, Matrix4f m, float x, float y, float z, float h, int col,
                                  Vector3f r, Vector3f u) {
        quad(vc, m, col,
                x - (r.x + u.x) * h, y - (r.y + u.y) * h, z - (r.z + u.z) * h,
                x + (r.x - u.x) * h, y + (r.y - u.y) * h, z + (r.z - u.z) * h,
                x + (r.x + u.x) * h, y + (r.y + u.y) * h, z + (r.z + u.z) * h,
                x - (r.x - u.x) * h, y - (r.y - u.y) * h, z - (r.z - u.z) * h);
    }

    private static float smooth(float u) {
        u = Math.max(0f, Math.min(1f, u));
        return u * u * (3f - 2f * u);
    }

    private static int mix(int c1, int c2, float t) {
        int r = (int) (((c1 >> 16) & 0xFF) * (1 - t) + ((c2 >> 16) & 0xFF) * t);
        int g = (int) (((c1 >> 8) & 0xFF) * (1 - t) + ((c2 >> 8) & 0xFF) * t);
        int b = (int) ((c1 & 0xFF) * (1 - t) + (c2 & 0xFF) * t);
        return (r << 16) | (g << 8) | b;
    }

    private static int argb(float a, int rgb) {
        return ((int) (Math.max(0f, Math.min(1f, a)) * 255f) << 24) | (rgb & 0xFFFFFF);
    }

    /** Quad z obu stron. */
    private static void quad(VertexConsumer v, Matrix4f m, int c,
                             float x0, float y0, float z0, float x1, float y1, float z1,
                             float x2, float y2, float z2, float x3, float y3, float z3) {
        v.vertex(m, x0, y0, z0).color(c);
        v.vertex(m, x1, y1, z1).color(c);
        v.vertex(m, x2, y2, z2).color(c);
        v.vertex(m, x3, y3, z3).color(c);
        v.vertex(m, x3, y3, z3).color(c);
        v.vertex(m, x2, y2, z2).color(c);
        v.vertex(m, x1, y1, z1).color(c);
        v.vertex(m, x0, y0, z0).color(c);
    }
}
