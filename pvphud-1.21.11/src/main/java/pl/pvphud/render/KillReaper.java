package pl.pvphud.render;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;

import static pl.pvphud.render.KillMesh.*;

/**
 * Efekt zabójstwa "Kosiarz": z mgły wychodzi postać z kosą, robi jedno cięcie, z ofiary wylatuje duch,
 * którego Kosiarz zamyka w latarni i zabiera ze sobą.
 */
public final class KillReaper {
    private KillReaper() {}

    // ---------------- oś czasu (sekundy) ----------------
    private static final float T_COME = 0.5f;           // wyłania się z mgły
    private static final float T_STAND = 2.1f;
    private static final float T_WIND = 2.4f;           // zamach
    private static final float T_SWING = 3.15f;
    private static final float T_CUT = 3.3f;            // ostrze przechodzi przez ofiarę
    private static final float T_SWING_END = 3.45f;
    private static final float T_SOUL = 3.9f;           // duch wylatuje
    private static final float T_CATCH = 5.0f;          // leci do latarni
    private static final float T_CAUGHT = 6.0f;
    private static final float T_LEAVE = 6.4f;
    static final float T_END = 8.6f;
    private static final float T_BODY_FADE = 4.8f;
    static final float T_GONE_BODY = T_BODY_FADE + 1.0f;

    private static final float STAND = 1.85f;           // gdzie staje Kosiarz (w prawo od ofiary)

    private static final KillMesh M = new KillMesh();
    private static float time;

    public static void start(Vec3d feet) {
        if (!M.anchor(feet)) return;
        time = 0f;
        KillCrystals.beginBody(feet, KillCrystals.REAPER);
    }

    // ---------------- ciało ofiary ----------------

    static float bodyAlpha(float t) {
        return 1f - smooth((t - T_BODY_FADE) / 1.0f);
    }

    /** Po cięciu skóra blednie. */
    static float paleShade() {
        return 1f - 0.55f * smooth((time - T_CUT) / 0.8f);
    }

    static void transformBody(MatrixStack ms, double x, double y, double z, float t) {
        time = t;
        float f = smooth(t / 0.3f);
        ms.translate((M.baseX - x) * f, (M.baseY - y) * f, (M.baseZ - z) * f);
        float shake = 0.018f * smooth((t - 1.4f) / 0.6f) * (1f - smooth((t - T_CUT) / 0.1f));
        ms.translate(shake * Math.sin(t * 52f), 0.0, shake * Math.cos(t * 47f));
        // po chwili bezruchu osuwa się na plecy (od Kosiarza)
        float fall = clamp01((t - T_CUT - 0.45f) / 0.7f);
        if (fall > 0f) {
            float deg = 88f * fall * fall;
            ms.translate(0.0, 0.12 * fall, 0.0);
            // oś = kierunek "od kamery", więc ciało kładzie się w lewo na ekranie
            float want = -deg;
            ms.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-M.yawTo(1f, 0f)));
            ms.multiply(RotationAxis.POSITIVE_X.rotationDegrees(want));
            ms.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(M.yawTo(1f, 0f)));
        }
    }

    /** Obraca się do Kosiarza. */
    static void aimBody(LivingEntityRenderState st) {
        float cam = M.yawTo(0f, -1f), to = M.yawTo(1f, 0f);
        float diff = ((to - cam) % 360f + 540f) % 360f - 180f;
        st.bodyYaw = cam + diff * smooth((time - 0.9f) / 0.5f);
        st.pitch = -18f * smooth((time - 1.4f) / 0.5f) * (1f - smooth((time - T_CUT) / 0.2f));
        st.relativeHeadYaw = 0f;
    }

    /** Zasłania się rękami, po cięciu opadają bezwładnie. */
    public static void limbs(ModelPart rightArm, ModelPart leftArm, ModelPart rightLeg, ModelPart leftLeg) {
        float u = smooth((time - 1.5f) / 0.5f) * (1f - smooth((time - T_CUT) / 0.25f));
        float shake = 0.1f * (float) Math.sin(time * 36f) * u;
        rightArm.pitch += u * (-1.7f + shake - rightArm.pitch);
        leftArm.pitch += u * (-1.7f - shake - leftArm.pitch);
        float limp = smooth((time - T_CUT - 0.5f) / 0.6f);
        rightArm.roll += 0.5f * limp;
        leftArm.roll -= 0.5f * limp;
        rightLeg.roll += 0.12f * limp;
        leftLeg.roll -= 0.12f * limp;
    }

    // ---------------- Kosiarz ----------------

    private static float rf, ry, rz;                    // położenie Kosiarza
    private static float fx, fz;                        // kierunek, w którym patrzy (w scenie)

    /** Punkt w układzie Kosiarza (d = do przodu, y = w górę, w = w bok) -> scena. */
    private static float[] rp(float d, float y, float w) {
        return new float[]{rf + fx * d - fz * w, ry + y, rz + fz * d + fx * w};
    }

    private static void pose(float t) {
        float come = smooth((t - T_COME) / (T_STAND - T_COME));
        rf = STAND + 2.8f * (1f - come);
        rz = 0.9f * (1f - come);
        ry = -2.6f * (1f - smooth((t - T_COME) / 0.9f)) + 0.12f + 0.07f * (float) Math.sin(t * 2.4f);
        float ang = (float) Math.PI;                    // patrzy na ofiarę
        if (t > T_LEAVE) {
            float u = smooth((t - T_LEAVE) / 0.6f);
            ang -= (float) Math.PI * u;                  // odwraca się przez przód (do kamery) i odchodzi
            float go = clamp01((t - T_LEAVE - 0.4f) / (T_END - T_LEAVE - 0.4f));
            rf += 5f * go * go;
            rz += 1.5f * go * go;
        }
        fx = (float) Math.cos(ang);
        fz = -Math.abs((float) Math.sin(ang));
    }

    /** Fazy kosy: kierunek drzewca u i ostrza v w układzie Kosiarza {d, y, w}, oraz punkt chwytu. */
    private static float[][] scythe(float t) {
        float[] idleU = {0.02f, 1f, 0.1f}, idleV = {1f, -0.15f, 0f}, idleG = {0.42f, 1.45f, 0.42f};
        float[] backG = {0.1f, 1.45f, 0.45f}, hitG = {0.45f, 1.15f, 0.1f};
        float[] u, v, g;
        if (t < T_SWING) {
            float k = smooth((t - T_WIND) / (T_SWING - T_WIND - 0.15f));
            u = lerp(idleU, swingDir(2.35f), k);
            v = lerp(idleV, swingBlade(2.35f), k);
            g = lerp(idleG, backG, k);
        } else if (t < T_LEAVE - 0.5f) {
            float k = clamp01((t - T_SWING) / (T_SWING_END - T_SWING));
            float th = 2.35f - 4.0f * k * k * (3f - 2f * k);
            u = swingDir(th);
            v = swingBlade(th);
            g = lerp(backG, hitG, smooth(k * 2f));
            float back = smooth((t - 4.0f) / 0.7f);              // wraca do pozycji spoczynkowej
            u = lerp(u, idleU, back);
            v = lerp(v, idleV, back);
            g = lerp(g, idleG, back);
        } else {
            u = idleU;
            v = idleV;
            g = idleG;
        }
        norm(u);
        float dot = u[0] * v[0] + u[1] * v[1] + u[2] * v[2];
        for (int i = 0; i < 3; i++) v[i] -= u[i] * dot;
        norm(v);
        return new float[][]{u, v, g};
    }

    private static float[] swingDir(float th) {          // drzewce prawie poziomo, kąt th od przodu
        return new float[]{(float) Math.cos(th), 0.08f, (float) Math.sin(th)};
    }

    private static float[] swingBlade(float th) {        // ostrze prostopadle, w stronę ruchu
        return new float[]{(float) Math.sin(th), -0.1f, -(float) Math.cos(th)};
    }

    private static float[] lerp(float[] a, float[] b, float k) {
        return new float[]{a[0] + (b[0] - a[0]) * k, a[1] + (b[1] - a[1]) * k, a[2] + (b[2] - a[2]) * k};
    }

    private static void norm(float[] a) {
        float l = (float) Math.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]);
        if (l < 1e-5f) {
            a[0] = 1f;
            l = 1f;
        }
        for (int i = 0; i < 3; i++) a[i] /= l;
    }

    private static final float SHAFT = 1.55f, BLADE = 1.25f;

    /** Punkt ostrza: s = 0..1 wzdłuż ostrza; inner przesuwa w stronę wewnętrznej krawędzi. */
    private static float[] blade(float[][] k, float s, float inner) {
        float[] u = k[0], v = k[1], g = k[2];
        float along = SHAFT - 0.42f * s * s - inner, out = BLADE * s;
        return rp(g[0] + u[0] * along + v[0] * out, g[1] + u[1] * along + v[1] * out, g[2] + u[2] * along + v[2] * out);
    }

    private static final int ROBE = 0x17151C, ROBE2 = 0x221E2A, BONE = 0xE6DFC8, WOOD = 0x5A3A22, STEEL = 0xC9D2DC, EYE = 0xFF2A1A;

    private static float[] lanternPos = {0f, 0f, 0f};

    private static void reaper(float t, float alpha) {
        // szata: pierścienie od poszarpanego dołu do ramion
        final int seg = 14;
        float[][] rings = {{0.25f, 0.62f}, {0.75f, 0.45f}, {1.25f, 0.3f}, {1.65f, 0.34f}, {1.95f, 0.43f}, {2.12f, 0.2f}};
        for (int k = 0; k < rings.length - 1; k++) {
            float[] in = rp(0, (rings[k][0] + rings[k + 1][0]) / 2, 0);
            for (int i = 0; i < seg; i++) {
                float[][] q = new float[4][];
                for (int j = 0; j < 4; j++) {
                    int ring = j < 2 ? k : k + 1;
                    int idx = (j == 0 || j == 3) ? i : i + 1;
                    double an = idx * Math.PI * 2 / seg;
                    float r = rings[ring][1], y = rings[ring][0];
                    if (ring == 0) {                      // poszarpany, falujący brzeg
                        y += (idx % 2 == 0 ? -0.22f : 0.1f) + 0.05f * (float) Math.sin(t * 5f + (idx % seg) * 1.7f);
                        r += 0.05f * (float) Math.sin(t * 3f + (idx % seg));
                    }
                    q[j] = rp((float) Math.cos(an) * r * 0.85f, y, (float) Math.sin(an) * r);
                }
                M.face(q[0], q[1], q[2], q[3], in, i % 2 == 0 ? ROBE : ROBE2, alpha, false);
            }
        }
        // ciemne wnętrze kaptura, czaszka i kaptur otwarty z przodu
        float hy = 2.33f;
        float baseFx = fx, baseFz = fz;                   // głowa lekko zwrócona do kamery, żeby było widać czaszkę
        double turn = fx <= 0f ? 0.75 : -0.75;
        fx = (float) (baseFx * Math.cos(turn) - baseFz * Math.sin(turn));
        fz = (float) (baseFz * Math.cos(turn) + baseFx * Math.sin(turn));
        tube(new float[][]{{-0.02f, hy - 0.2f, 0, 0.1f}, {0.06f, hy - 0.08f, 0, 0.18f}, {0.05f, hy + 0.08f, 0, 0.2f},
                {0.02f, hy + 0.2f, 0, 0.12f}}, 10, BONE, alpha);
        float[] in = rp(0, hy, 0);
        for (int i = 0; i < 6; i++) {
            double b0 = -Math.PI / 2 + i * Math.PI / 6, b1 = b0 + Math.PI / 6;
            for (int j = 0; j < 10; j++) {
                double a0 = 0.95 + j * (Math.PI * 2 - 1.9) / 10, a1 = 0.95 + (j + 1) * (Math.PI * 2 - 1.9) / 10;
                M.face(hood(hy, a0, b0), hood(hy, a1, b0), hood(hy, a1, b1), hood(hy, a0, b1), null, j % 2 == 0 ? ROBE2 : ROBE, alpha, false);
            }
        }
        M.face(rp(-0.3f, hy + 0.3f, -0.08f), rp(-0.62f, hy + 0.12f, 0), rp(-0.3f, hy + 0.3f, 0.08f), rp(-0.2f, hy + 0.4f, 0), in, ROBE, alpha, false);
        for (int s = -1; s <= 1; s += 2) {
            float[] e = rp(0.23f, hy + 0.03f, s * 0.075f);
            M.orb(e[0], e[1], e[2], 0.05f, 0x0A0505, alpha);
            float[] e2 = rp(0.26f, hy + 0.03f, s * 0.075f);
            M.orb(e2[0], e2[1], e2[2], 0.028f, EYE, alpha);
            M.orb(e2[0], e2[1], e2[2], 0.07f, EYE, 0.35f * alpha);
        }
        for (int i = -2; i <= 2; i++) {                    // zęby
            float[] a = rp(0.235f, hy - 0.12f, i * 0.035f);
            M.puff(a[0], a[1], a[2], 0.012f, 0xFFF9E6, alpha);
        }
        fx = baseFx;
        fz = baseFz;

        // kosa
        float[][] k = scythe(t);
        float[] u = k[0], g = k[2];
        float[] bot = rp(g[0] - u[0] * 1.15f, g[1] - u[1] * 1.15f, g[2] - u[2] * 1.15f);
        float[] top = rp(g[0] + u[0] * SHAFT, g[1] + u[1] * SHAFT, g[2] + u[2] * SHAFT);
        float[] mid = mid(bot, top);
        M.tube(new float[][]{{bot[0], bot[1], bot[2], 0.045f}, {mid[0], mid[1], mid[2], 0.045f}, {top[0], top[1], top[2], 0.04f}},
                6, WOOD, alpha, false);
        for (int i = 0; i < 8; i++) {
            float s0 = i / 8f, s1 = (i + 1) / 8f;
            float w0 = 0.34f * (1f - s0), w1 = 0.34f * (1f - s1);
            M.face(blade(k, s0, 0f), blade(k, s1, 0f), blade(k, s1, w1 * 0.6f), blade(k, s0, w0 * 0.6f), null, STEEL, alpha, false);
            M.face(blade(k, s0, w0 * 0.6f), blade(k, s1, w1 * 0.6f), blade(k, s1, w1), blade(k, s0, w0), null, 0xF4FAFF, alpha, true);
        }

        // ręce: prawa trzyma drzewce, lewa sięga po ducha i trzyma latarnię
        float[] hand = rp(g[0], g[1], g[2]);
        arm(rp(0.0f, 1.88f, 0.34f), hand, alpha);
        float reach = smooth((t - T_SOUL - 0.3f) / 0.6f);
        float[] lh = {0.3f + 0.45f * reach, 1.15f + 0.45f * reach, -0.5f + 0.1f * reach};
        float swingBoth = smooth((t - T_WIND) / 0.4f) * (1f - smooth((t - 4.0f) / 0.4f));
        float[] lefth = rp(lh[0], lh[1], lh[2]);
        if (swingBoth > 0f) {
            float[] two = rp(g[0] - u[0] * 0.45f, g[1] - u[1] * 0.45f, g[2] - u[2] * 0.45f);
            lefth = lerp(lefth, two, swingBoth);
        }
        arm(rp(0.0f, 1.88f, -0.34f), lefth, alpha);
        lantern(t, lefth, alpha * (1f - swingBoth));

        // smuga cięcia
        if (t > T_SWING && t < T_SWING_END + 0.35f) {
            float fade = 1f - smooth((t - T_SWING_END) / 0.35f);
            float from = Math.max(T_SWING, t - 0.14f), to = Math.min(t, T_SWING_END);
            for (int i = 0; i < 12 && to > from; i++) {
                float[][] a = scythe(from + (to - from) * i / 12f), b = scythe(from + (to - from) * (i + 1) / 12f);
                M.face(blade(a, 1f, 0f), blade(b, 1f, 0f), blade(b, 0.25f, 0.15f), blade(a, 0.25f, 0.15f), null, 0xE8F6FF,
                        0.75f * fade * (i + 1) / 12f, true);
            }
        }
    }

    private static float[] hood(float hy, double a, double b) {
        float c = (float) Math.cos(b);
        return rp((float) Math.cos(a) * 0.36f * c - 0.02f, hy + 0.02f + (float) Math.sin(b) * 0.37f, (float) Math.sin(a) * 0.32f * c);
    }

    /** Rura w układzie Kosiarza. */
    private static void tube(float[][] pts, int sides, int rgb, float alpha) {
        float[][] s = new float[pts.length][];
        for (int i = 0; i < pts.length; i++) {
            float[] q = rp(pts[i][0], pts[i][1], pts[i][2]);
            s[i] = new float[]{q[0], q[1], q[2], pts[i][3]};
        }
        M.tube(s, sides, rgb, alpha, false);
    }

    private static void arm(float[] shoulder, float[] hand, float alpha) {
        float[] elbow = mid(shoulder, hand);
        elbow[1] -= 0.2f;
        float[] wrist = lerp(elbow, hand, 0.8f);
        M.tube(new float[][]{{shoulder[0], shoulder[1], shoulder[2], 0.13f}, {elbow[0], elbow[1], elbow[2], 0.11f},
                {wrist[0], wrist[1], wrist[2], 0.15f}}, 8, ROBE2, alpha, false);
        M.tube(new float[][]{{wrist[0], wrist[1], wrist[2], 0.035f}, {hand[0], hand[1], hand[2], 0.06f}}, 6, BONE, alpha, false);
    }

    private static void lantern(float t, float[] hand, float alpha) {
        lanternPos = p(hand[0], hand[1] - 0.32f, hand[2]);
        if (alpha <= 0.02f) return;
        float x = lanternPos[0], y = lanternPos[1], z = lanternPos[2];
        float full = smooth((t - T_CAUGHT + 0.2f) / 0.2f);
        M.tube(new float[][]{{x, hand[1], z, 0.012f}, {x, y + 0.16f, z, 0.012f}}, 4, 0x3A3A40, alpha, false);
        M.tube(new float[][]{{x, y + 0.11f, z, 0.13f}, {x, y + 0.19f, z, 0.03f}}, 6, 0x33333A, alpha, false);
        M.tube(new float[][]{{x, y - 0.17f, z, 0.12f}, {x, y - 0.12f, z, 0.12f}}, 6, 0x33333A, alpha, false);
        M.tube(new float[][]{{x, y - 0.12f, z, 0.1f}, {x, y + 0.11f, z, 0.1f}}, 6, 0x8FE8FF, (0.18f + 0.25f * full) * alpha, true);
        float flick = 1f + 0.15f * (float) Math.sin(t * 23f);
        M.orb(x, y - 0.02f, z - 0.02f, (0.045f + 0.05f * full) * flick, 0xD8FBFF, alpha);
        M.orb(x, y - 0.02f, z - 0.02f, (0.14f + 0.22f * full) * flick, 0x5FD8FF, (0.18f + 0.2f * full) * alpha);
    }

    // ---------------- duch ----------------

    private static void soul(float t) {
        if (t < T_SOUL || t >= T_CAUGHT) return;
        float out = smooth((t - T_SOUL) / 0.9f);
        float go = smooth((t - T_CATCH) / (T_CAUGHT - T_CATCH));
        // z leżącego ciała (po lewej) w górę, potem spiralą do latarni
        float f = -0.7f, y = 0.35f + 1.5f * out + 0.08f * (float) Math.sin(t * 5f), z = 0f;
        f += 0.12f * (float) Math.sin(t * 7f) * (1f - go);
        float swirl = (float) Math.sin(Math.PI * go);
        f += (lanternPos[0] - f) * go + swirl * 0.35f * (float) Math.cos(go * 9f);
        y += (lanternPos[1] - y) * go + swirl * 0.5f;
        z += (lanternPos[2] - z) * go + swirl * 0.35f * (float) Math.sin(go * 9f);
        float s = 1f - 0.9f * smooth((go - 0.45f) / 0.55f);
        float a = 0.62f * smooth((t - T_SOUL) / 0.35f);
        int col = 0xA8EEFF;
        M.orb(f, y + 0.25f * s, z, 0.75f * s, 0x6FD8FF, 0.12f * a);
        M.tube(new float[][]{{f, y + 0.4f * s, z, 0.14f * s}, {f, y + 0.55f * s, z, 0.23f * s}, {f, y + 0.74f * s, z, 0.2f * s},
                {f, y + 0.84f * s, z, 0.04f * s}}, 10, col, a, true);
        // tułów przechodzący w falujący ogon
        float[][] body = new float[7][];
        float[] rad = {0.13f, 0.24f, 0.2f, 0.14f, 0.09f, 0.05f, 0.005f};
        for (int i = 0; i < 7; i++) {
            float w = i / 6f;
            body[i] = new float[]{f + s * 0.22f * w * (float) Math.sin(t * 6f - w * 5f) - s * 0.5f * w * w * (go > 0 && go < 1 ? 1f : 0f),
                    y + s * (0.4f - 1.0f * w), z, rad[i] * s};
        }
        M.tube(body, 8, col, a * 0.85f, true);
        for (int side = -1; side <= 1; side += 2) {                       // rozpaczliwie wyciągnięte ręce
            float wave = (float) Math.sin(t * 9f + side);
            M.tube(new float[][]{{f + side * 0.18f * s, y + 0.25f * s, z, 0.07f * s},
                    {f + side * 0.42f * s - 0.2f * go * s, y + (0.3f + 0.1f * wave) * s, z - 0.05f, 0.055f * s},
                    {f + side * 0.55f * s - 0.45f * go * s, y + (0.55f + 0.15f * wave) * s, z - 0.08f, 0.03f * s}}, 6, col, a * 0.85f, true);
            M.orb(f + side * 0.08f * s, y + 0.64f * s, z - 0.25f * s, 0.045f * s, 0x103048, a);
        }
        M.orb(f, y + 0.52f * s, z - 0.25f * s, 0.05f * s, 0x103048, a);    // otwarte usta
        for (int i = 0; i < 16; i++) {
            float q = (t * 1.3f + i * 0.618f) % 1f;
            M.puff(f + 0.35f * s * (float) Math.sin(i * 2.4f), y + s * (0.3f - q), z + 0.2f * s * (float) Math.cos(i * 1.7f),
                    0.025f * s * (1f - q), 0xE8FDFF, a * (1f - q));
        }
    }

    // ---------------- mgła i render ----------------

    private static void fog(float t) {
        float a = smooth(t / 0.7f) * (1f - smooth((t - (T_END - 1.0f)) / 1.0f));
        if (a <= 0.01f) return;
        float come = smooth((t - T_COME) / (T_STAND - T_COME));
        float cf = STAND + 2.8f * (1f - come);
        if (t > T_LEAVE) cf = rf;
        for (int i = 0; i < 70; i++) {
            float ph = (i * 0.618f) % 1f, ph2 = (i * 0.381f) % 1f;
            double an = i * 2.399 + t * (i % 2 == 0 ? 0.35 : -0.25);
            float rad = 0.25f + 1.7f * ph;
            boolean atReaper = i % 3 != 0;
            float f = (atReaper ? cf : 0f) + (float) Math.cos(an) * rad;
            float z = (atReaper ? rz : 0f) + (float) Math.sin(an) * rad * 0.7f;
            M.orb(f, 0.08f + 0.28f * ph2 + 0.05f * (float) Math.sin(t * 2f + i), z, 0.25f + 0.3f * ph2,
                    i % 4 == 0 ? 0x4A4458 : 0x2C2836, 0.14f * a);
        }
    }

    static void render(WorldRenderContext ctx, float t) {
        MatrixStack ms = ctx.matrices();
        VertexConsumerProvider vcp = ctx.consumers();
        if (ms == null || vcp == null) return;
        M.begin();
        pose(t);
        fog(t);
        float alpha = smooth((t - T_COME) / 0.6f) * (1f - smooth((t - (T_END - 1.1f)) / 1.0f));
        if (alpha > 0.01f) reaper(t, alpha);
        soul(t);
        M.flush(vcp.getBuffer(RenderLayers.debugQuads()), ms.peek().getPositionMatrix());
    }
}
