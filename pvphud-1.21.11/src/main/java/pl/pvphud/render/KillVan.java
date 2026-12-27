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
import org.joml.Quaternionf;

import java.util.Arrays;

/**
 * Efekt zabójstwa "Biały van": van podjeżdża tyłem do zabitego, otwiera drzwi, ręka z ciemności łapie go i wciąga do
 * środka, drzwi się zatrzaskują i van odjeżdża.
 *
 * Układ vana: u = od tylnej ściany w stronę maski (poziomo, od ofiary), y = w górę od ziemi, z = w bok.
 * Ciało (czysty model, "duch", zanikanie) obsługuje KillCrystals.
 */
public final class KillVan {
    private KillVan() {}

    // ---------------- oś czasu (sekundy) ----------------
    private static final float T_STOP = 1.6f;       // van się zatrzymuje
    private static final float T_OPEN = 2.1f;       // drzwi otwarte
    private static final float T_REACH = 2.9f;      // ręka sięgnęła ofiary
    private static final float T_PULL = 3.2f;       // zacisnęła się, zaczyna ciągnąć
    private static final float T_IN = 3.9f;         // ofiara w środku
    private static final float T_SHUT = 4.45f;      // drzwi zamknięte
    private static final float T_GO = 4.8f;         // odjazd
    static final float T_END = 6.6f;

    private static final float DIST = 1.7f;         // od ofiary do tyłu vana

    private static double baseX, baseY, baseZ;      // pod ofiarą, na ziemi
    private static float ex, ez, wx, wz;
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
        double dx = cam.x - feet.x, dz = cam.z - feet.z;
        double dl = Math.sqrt(dx * dx + dz * dz);
        if (dl < 1e-3) {
            dx = 0;
            dz = 1;
        } else {
            dx /= dl;
            dz /= dl;
        }
        // van stoi z boku i trochę w głębi, żeby było widać otwierany tył; gdy tam ściana - druga strona
        double[] a = {-dz * 0.8 - dx * 0.6, dx * 0.8 - dz * 0.6};
        double[] b = {dz * 0.8 - dx * 0.6, -dx * 0.8 - dz * 0.6};
        double[] pick = !free(mc, a) && free(mc, b) ? b : a;
        ex = (float) pick[0];
        ez = (float) pick[1];
        wx = ez;
        wz = -ex;
        time = 0f;
        yawState = null;
        KillCrystals.beginBody(feet, KillCrystals.VAN);
    }

    private static boolean free(MinecraftClient mc, double[] d) {
        Vec3d a = new Vec3d(baseX, baseY + 1.2, baseZ);
        return mc.world.raycast(new RaycastContext(a, a.add(d[0] * 6.5, 0, d[1] * 6.5),
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player))
                .getType() == HitResult.Type.MISS;
    }

    // ---------------- ciało ofiary ----------------

    static float bodyAlpha(float t) {
        return 1f - smooth((t - (T_IN - 0.15f)) / 0.2f);
    }

    private static float pull(float t) {
        float u = clamp((t - T_PULL) / (T_IN - T_PULL));
        return u * u;                                         // szarpnięcie z przyspieszeniem
    }

    static void transformBody(MatrixStack ms, double x, double y, double z, float t) {
        time = t;
        float f = smooth(t / 0.3f);
        ms.translate((baseX - x) * f, (baseY - y) * f, (baseZ - z) * f);
        float p = pull(t);
        if (p <= 0f) return;
        float move = p * (DIST + 1.1f);
        ms.translate(ex * move, 0.55f * smooth(p * 2.5f), ez * move);
        // tułów ciągnięty do przodu, nogi zostają z tyłu
        ms.translate(0.0, 1.1, 0.0);
        ms.multiply(new Quaternionf().rotationAxis((float) Math.toRadians(55f * smooth(p * 2f)), wx, 0f, wz));
        ms.translate(0.0, -1.1, 0.0);
    }

    /** Ofiara odwraca się w stronę vana. */
    static void aimBody(LivingEntityRenderState st) {
        if (yawState != st) {
            yawState = st;
            yaw0 = st.bodyYaw;
        }
        float want = (float) Math.toDegrees(Math.atan2(-ex, ez));
        float diff = ((want - yaw0) % 360f + 540f) % 360f - 180f;
        st.bodyYaw = yaw0 + diff * smooth((time - 0.6f) / 0.7f);
        st.pitch = 0f;
        st.relativeHeadYaw = 0f;
    }

    /** Machanie rękami i nogami przy wciąganiu. Wołane z BipedFloatMixin po setAngles. */
    public static void limbs(ModelPart rightArm, ModelPart leftArm, ModelPart rightLeg, ModelPart leftLeg) {
        float u = smooth((time - T_REACH) / 0.3f);
        float s = (float) Math.sin(time * 28f);
        rightArm.pitch += u * (-2.2f + 0.6f * s - rightArm.pitch);
        leftArm.pitch += u * (-2.2f - 0.6f * s - leftArm.pitch);
        rightArm.roll += 0.4f * u;
        leftArm.roll -= 0.4f * u;
        rightLeg.pitch += u * 0.8f * s;
        leftLeg.pitch -= u * 0.8f * s;
    }

    // ---------------- render ----------------

    private static final int MAXF = 2600;
    private static final float[] V = new float[MAXF * 12];
    private static final int[] C = new int[MAXF];
    private static final long[] KEY = new long[MAXF];
    private static int fn;
    private static float ox, oy, oz;                // punkt u=0 względem kamery
    private static float alpha;

    static void render(WorldRenderContext ctx, float t) {
        MatrixStack ms = ctx.matrices();
        VertexConsumerProvider vcp = ctx.consumers();
        if (ms == null || vcp == null) return;
        Vec3d cam = MinecraftClient.getInstance().gameRenderer.getCamera().getCameraPos();
        VertexConsumer vc = vcp.getBuffer(RenderLayers.debugQuads());
        Matrix4f m = ms.peek().getPositionMatrix();

        // przyjazd (hamowanie) i odjazd (przyspieszanie)
        float in = clamp(t / T_STOP);
        float away = Math.max(0f, t - T_GO);
        float off = 14f * (1f - in) * (1f - in) * (1f - in) + 5f * away * away;
        float u0 = DIST + off;
        float k = t - T_STOP;
        float dip = k > 0f ? 0.07f * (float) (Math.exp(-6f * k) * Math.sin(14f * k)) : 0f;   // ugięcie po hamowaniu
        alpha = smooth(t / 0.3f) * (1f - smooth((t - (T_END - 0.6f)) / 0.6f));
        if (alpha <= 0.01f) return;
        ox = (float) (baseX - cam.x) + ex * u0;
        oy = (float) (baseY - cam.y);
        oz = (float) (baseZ - cam.z) + ez * u0;
        float open = smooth((t - T_STOP) / (T_OPEN - T_STOP)) * (1f - clamp((t - (T_SHUT - 0.25f)) / 0.25f));

        fn = 0;
        van(-dip, off);
        doors(open, -dip);
        if (t > T_OPEN - 0.1f && t < T_SHUT - 0.2f) hand(t);

        Arrays.sort(KEY, 0, fn);
        for (int i = fn - 1; i >= 0; i--) {
            int f = (int) KEY[i], o = f * 12;
            quad(vc, m, C[f], o);
        }
    }

    private static void van(float y, float travelled) {
        final int white = 0xEDEFF2, gray = 0x555A63, glass = 0x1D2B45;
        // paka bez tylnej ściany
        box(0f, 0.5f + y, -1f, 2.7f, 2.1f, 2f, white, 1);
        // rama tylnego otworu i czarne wnętrze
        box(0f, 0.5f + y, -1f, 0.06f, 0.12f, 2f, white, 0);
        box(0f, 2.45f + y, -1f, 0.06f, 0.15f, 2f, white, 0);
        box(0f, 0.62f + y, -1f, 0.06f, 1.83f, 0.1f, white, 0);
        box(0f, 0.62f + y, 0.9f, 0.06f, 1.83f, 0.1f, white, 0);
        box(0.08f, 0.62f + y, -0.9f, 0.01f, 1.83f, 1.8f, 0x030305, 0);
        // kabina i maska
        box(2.7f, 0.5f + y, -0.98f, 1.0f, 1.7f, 1.96f, white, 0);
        box(3.7f, 0.5f + y, -0.98f, 0.55f, 0.85f, 1.96f, white, 0);
        // szyby
        box(2.95f, 1.4f + y, -1.0f, 0.65f, 0.62f, 0.02f, glass, 0);
        box(2.95f, 1.4f + y, 0.98f, 0.65f, 0.62f, 0.02f, glass, 0);
        box(3.7f, 1.4f + y, -0.86f, 0.02f, 0.65f, 1.72f, glass, 0);
        // zderzaki, światła
        box(-0.08f, 0.4f + y, -1.02f, 0.14f, 0.2f, 2.04f, gray, 0);
        box(4.22f, 0.4f + y, -1.02f, 0.14f, 0.25f, 2.04f, gray, 0);
        for (float z : new float[]{-0.99f, 0.91f}) box(-0.02f, 0.75f + y, z, 0.03f, 0.4f, 0.08f, 0xD81E28, 0);
        for (float z : new float[]{-0.85f, 0.55f}) box(4.24f, 0.95f + y, z, 0.03f, 0.22f, 0.3f, 0xFFF3A0, 0);
        // koła: dwa skrzyżowane sześciany dają ośmiokąt, znacznik na feldze się kręci
        float spin = -travelled / 0.4f;
        for (float u : new float[]{0.65f, 3.55f}) {
            for (float z : new float[]{-1.1f, 0.86f}) {
                wheel(u, 0.4f, z, 0.4f, 0.24f, 0f, 0x15161A);
                wheel(u, 0.4f, z, 0.4f, 0.24f, 0.785f, 0x15161A);
                wheel(u, 0.4f, z < 0 ? z - 0.02f : z + 0.24f, 0.19f, 0.02f, spin, 0xB9BEC8);
            }
        }
    }

    private static void wheel(float u, float y, float z, float r, float thick, float ang, int rgb) {
        float h = r * 0.92f;
        float c = (float) Math.cos(ang) * h, s = (float) Math.sin(ang) * h;
        solid(u - c + s, y - s - c, z, 2 * c, 2 * s, 0, -2 * s, 2 * c, 0, 0, 0, thick, rgb, 0);
    }

    private static void doors(float open, float y) {
        double a = open * Math.toRadians(105);
        float du = (float) -Math.sin(a) * 0.9f, dz = (float) Math.cos(a) * 0.9f;
        for (int s = -1; s <= 1; s += 2) {
            float hz = s * 0.9f;
            float vu = du, vz = -s * dz;                       // od zawiasu do krawędzi drzwi
            float tu = -vz * s / 0.9f * 0.07f, tz = vu * s / 0.9f * 0.07f;   // grubość
            solid(-0.02f, 0.62f + y, hz, vu, 0, vz, 0, 1.83f, 0, tu, 0, tz, 0xE4E7EC, 0);
            // klamka
            solid(-0.02f + vu * 0.78f + tu, 1.4f + y, hz + vz * 0.78f + tz,
                    vu * 0.14f, 0, vz * 0.14f, 0, 0.07f, 0, tu * 0.5f, 0, tz * 0.5f, 0x3A3E47, 0);
        }
    }

    /** Ręka z ciemności: przedramię, dłoń i palce zaciskające się na tułowiu. */
    private static void hand(float t) {
        float reach = smooth((t - T_OPEN) / (T_REACH - T_OPEN));
        float grab = smooth((t - T_REACH) / (T_PULL - T_REACH));
        float p = pull(t);
        // u dłoni względem tyłu vana: start w środku, ofiara w -DIST
        float u = 0.7f + (-DIST + 0.3f - 0.7f) * reach;
        if (p > 0f) u = (-DIST + 0.3f) + p * (DIST + 0.9f);
        float y = 1.15f + 0.5f * smooth(p * 2.5f) + (p > 0f ? 0f : 0.05f * (float) Math.sin(t * 9f));
        final int arm = 0x1A1420, skin = 0x4A3B55, nail = 0x8C7A99;
        float len = Math.max(0.1f, 1.2f - u);
        box(u + 0.2f, y - 0.13f, -0.14f, len, 0.26f, 0.28f, arm, 0);
        box(u - 0.02f, y - 0.2f, -0.24f, 0.26f, 0.4f, 0.48f, skin, 0);
        float spread = 0.62f - 0.27f * grab;
        for (int i = 0; i < 3; i++) {
            float fy = y - 0.19f + i * 0.15f;
            for (int s = -1; s <= 1; s += 2) {
                // dwa człony palca: od dłoni na bok i dalej wokół ciała
                solid(u, fy, s * 0.2f, -0.3f, 0, s * (spread - 0.2f), 0, 0.09f, 0, 0.1f, 0, 0, skin, 0);
                solid(u - 0.3f, fy, s * spread, -0.26f, 0, -s * 0.18f * grab, 0, 0.09f, 0, 0, 0, s * 0.09f, nail, 0);
            }
        }
    }

    // ---------------- geometria ----------------

    private static void box(float u, float y, float z, float du, float dy, float dz, int rgb, int skip) {
        solid(u, y, z, du, 0, 0, 0, dy, 0, 0, 0, dz, rgb, skip);
    }

    /** Równoległościan w układzie vana (róg + 3 krawędzie). skip=1: bez ściany od strony u=róg (tył paki). */
    private static void solid(float u, float y, float z, float au, float ay, float az, float bu, float by, float bz,
                              float cu, float cy, float cz, int rgb, int skip) {
        float[] o = {ox + ex * u + wx * z, oy + y, oz + ez * u + wz * z};
        float[][] e = {world(au, ay, az), world(bu, by, bz), world(cu, cy, cz)};
        for (int axis = 0; axis < 3; axis++) {
            float[] c = e[axis], a = e[(axis + 1) % 3], b = e[(axis + 2) % 3];
            float nx = a[1] * b[2] - a[2] * b[1], ny = a[2] * b[0] - a[0] * b[2], nz = a[0] * b[1] - a[1] * b[0];
            float nl = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (nl < 1e-6f) continue;
            nx /= nl;
            ny /= nl;
            nz /= nl;
            if (nx * c[0] + ny * c[1] + nz * c[2] < 0) {
                nx = -nx;
                ny = -ny;
                nz = -nz;
            }
            for (int far = 0; far < 2; far++) {
                if (skip == 1 && axis == 0 && far == 0) continue;
                float s = far == 1 ? 1f : -1f;
                float fx = o[0] + c[0] * far, fy = o[1] + c[1] * far, fz = o[2] + c[2] * far;
                float cx = fx + (a[0] + b[0]) / 2, cyy = fy + (a[1] + b[1]) / 2, czz = fz + (a[2] + b[2]) / 2;
                if (s * (nx * cx + ny * cyy + nz * czz) >= 0f) continue;            // odwrócona od kamery
                float lit = 0.72f + 0.3f * Math.max(-0.4f, s * (nx * 0.35f + ny * 0.85f + nz * 0.4f));
                int col = argb(alpha, shade(rgb, Math.min(1f, lit)));
                int na = pieces(a), nb = pieces(b);
                for (int i = 0; i < na; i++) {
                    for (int j = 0; j < nb; j++) {
                        if (fn >= MAXF) return;
                        int q = fn * 12;
                        float mx = 0, my = 0, mz = 0;
                        for (int k = 0; k < 4; k++) {
                            float p = (i + (k == 1 || k == 2 ? 1 : 0)) / (float) na;
                            float r = (j + (k >= 2 ? 1 : 0)) / (float) nb;
                            for (int d = 0; d < 3; d++) V[q + k * 3 + d] = (d == 0 ? fx : d == 1 ? fy : fz) + a[d] * p + b[d] * r;
                            mx += V[q + k * 3] / 4;
                            my += V[q + k * 3 + 1] / 4;
                            mz += V[q + k * 3 + 2] / 4;
                        }
                        C[fn] = col;
                        KEY[fn] = ((long) Float.floatToIntBits(mx * mx + my * my + mz * mz) << 32) | fn;
                        fn++;
                    }
                }
            }
        }
    }

    private static float[] world(float u, float y, float z) {
        return new float[]{ex * u + wx * z, y, ez * u + wz * z};
    }

    private static int pieces(float[] e) {
        return Math.max(1, (int) Math.ceil(Math.sqrt(e[0] * e[0] + e[1] * e[1] + e[2] * e[2]) / 0.3));
    }

    private static int shade(int rgb, float l) {
        return ((int) (((rgb >> 16) & 0xFF) * l) << 16) | ((int) (((rgb >> 8) & 0xFF) * l) << 8) | (int) ((rgb & 0xFF) * l);
    }

    private static float clamp(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    private static float smooth(float u) {
        u = clamp(u);
        return u * u * (3f - 2f * u);
    }

    private static int argb(float a, int rgb) {
        return ((int) (clamp(a) * 255f) << 24) | (rgb & 0xFFFFFF);
    }

    /** Quad z obu stron. */
    private static void quad(VertexConsumer v, Matrix4f m, int c, int o) {
        for (int k = 0; k < 4; k++) v.vertex(m, V[o + k * 3], V[o + k * 3 + 1], V[o + k * 3 + 2]).color(c);
        for (int k = 3; k >= 0; k--) v.vertex(m, V[o + k * 3], V[o + k * 3 + 1], V[o + k * 3 + 2]).color(c);
    }
}
