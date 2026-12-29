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

import java.util.Arrays;
import java.util.Random;

/**
 * Efekt zabójstwa "Czerwony smok": smok przylatuje, ląduje obok ofiary, zieje w nią ogniem, aż zostaje sam popiół,
 * po czym odlatuje.
 *
 * Układ sceny: f = w prawo z kamery (tam ląduje smok), y = w górę, z = od kamery.
 * Układ smoka: d = do przodu (pysk), y = w górę, w = w bok; początek na ziemi pod tułowiem.
 * Wszystko (smok, ogień, popiół, dym) trafia do jednej listy ścian, sortowanej od najdalszej.
 */
public final class KillDragon {
    private KillDragon() {}

    // ---------------- oś czasu (sekundy) ----------------
    private static final float T_LAND = 2.2f;           // ląduje
    private static final float T_FIRE = 2.9f;           // zaczyna ziać
    private static final float T_FIRE_END = 5.2f;
    private static final float T_CRUMBLE = 4.2f;        // ciało zaczyna się sypać
    private static final float T_GONE = 5.1f;           // zostaje sam popiół
    private static final float T_LEAVE = 5.6f;          // start do odlotu
    private static final float T_OUT = 8.0f;            // smok znika wysoko w oddali
    private static final float T_ASH_OFF = 8.4f;
    static final float T_END = 9.0f;
    static final float T_GONE_BODY = T_GONE;            // do kiedy rysować ciało, gdy serwer usunął gracza

    private static final float STAND = 4.7f;            // odległość tułowia smoka od ofiary

    private static double baseX, baseY, baseZ;
    private static float sx, sz, ax, az;
    private static float time;

    private static final int NF = 700, NA = 240;
    private static final float[] R1 = new float[NF], R2 = new float[NF], R3 = new float[NF];
    private static final float[] AF = new float[NA], AZ = new float[NA], AH = new float[NA], AS = new float[NA], AK = new float[NA];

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

        Random r = new Random();
        for (int i = 0; i < NF; i++) {
            R1[i] = r.nextFloat() * 2f - 1f;
            R2[i] = r.nextFloat() * 2f - 1f;
            R3[i] = r.nextFloat();
        }
        for (int i = 0; i < NA; i++) {
            double a = r.nextDouble() * Math.PI * 2;
            float rad = (float) Math.pow(r.nextDouble(), 0.7) * 0.75f;
            AF[i] = (float) Math.cos(a) * rad;
            AZ[i] = (float) Math.sin(a) * rad;
            AH[i] = moundHeight(rad) + 0.012f + r.nextFloat() * 0.03f;
            AS[i] = 0.018f + r.nextFloat() * 0.035f;
            AK[i] = r.nextFloat();
        }
        KillCrystals.beginBody(feet, KillCrystals.DRAGON);
    }

    // ---------------- ciało ofiary (wołane z KillCrystals) ----------------

    static float bodyAlpha(float t) {
        if (t < T_FIRE + 0.35f) return 1f;
        if (t < T_CRUMBLE) return 0.99f;                 // warstwa przezroczysta, żeby dało się przyciemnić (zwęglenie)
        return 0.99f * (1f - smooth((t - T_CRUMBLE) / (T_GONE - T_CRUMBLE)));
    }

    /** Jasność skóry: 1 = normalna, ok. 0.1 = zwęglona. */
    static float charShade() {
        return 1f - 0.9f * smooth((time - T_FIRE - 0.35f) / 1.1f);
    }

    static void transformBody(MatrixStack ms, double x, double y, double z, float t) {
        time = t;
        float f = smooth(t / 0.3f);
        ms.translate((baseX - x) * f, (baseY - y) * f, (baseZ - z) * f);
        if (t > T_FIRE + 0.2f && t < T_GONE) {           // wije się w ogniu
            float a = 0.025f * smooth((t - T_FIRE - 0.2f) / 0.3f) * (1f - smooth((t - T_CRUMBLE) / 0.6f));
            ms.translate(a * Math.sin(t * 47f), 0, a * Math.cos(t * 41f));
        }
        float c = smooth((t - T_CRUMBLE) / (T_GONE - T_CRUMBLE));
        if (c > 0f) ms.scale(1f + 0.15f * c, 1f - 0.65f * c, 1f + 0.15f * c);
    }

    /** Obraca się w stronę smoka i zadziera głowę. */
    static void aimBody(LivingEntityRenderState st) {
        float camYaw = (float) Math.toDegrees(Math.atan2(ax, -az));
        float dragonYaw = (float) Math.toDegrees(Math.atan2(-sx, sz));
        float diff = ((dragonYaw - camYaw) % 360f + 540f) % 360f - 180f;
        st.bodyYaw = camYaw + diff * smooth((time - 0.5f) / 0.8f);
        st.pitch = -28f * smooth((time - 0.6f) / 0.6f) + 40f * smooth((time - T_FIRE - 0.15f) / 0.3f);
        st.relativeHeadYaw = 0f;
    }

    /** Zasłania się rękami przed ogniem. Wołane z BipedFloatMixin po setAngles. */
    public static void limbs(ModelPart rightArm, ModelPart leftArm, ModelPart rightLeg, ModelPart leftLeg) {
        float u = smooth((time - T_FIRE + 0.35f) / 0.35f);
        float shake = 0.12f * (float) Math.sin(time * 38f) * u;
        rightArm.pitch += u * (-2.0f + shake - rightArm.pitch);
        leftArm.pitch += u * (-2.0f - shake - leftArm.pitch);
        rightArm.roll -= 0.3f * u;
        leftArm.roll += 0.3f * u;
        rightLeg.pitch -= 0.25f * u;
        leftLeg.pitch += 0.3f * u;
    }

    // ---------------- poza smoka ----------------

    private static float pf, py, pz;                     // położenie smoka w scenie
    private static float fwdF, fwdZ;                     // kierunek pyska w scenie
    private static float tilt;                           // zadarcie przodu w locie
    private static float air;                            // 1 = leci, 0 = stoi

    private static void pose(float t) {
        if (t < T_LAND) {
            float u = clamp01(t / T_LAND);
            float s = 1f - (1f - u) * (1f - u);
            float q = 1f - s;
            // łuk: z góry, z boku i z tyłu
            pf = STAND + 13f * q;
            pz = 0.3f + 11f * q * q;
            py = 9f * q * q + 1.2f * q;
            float vf = -13f, vz = -22f * q;                                  // kierunek lotu
            float l = (float) Math.sqrt(vf * vf + vz * vz);
            float turn = smooth((u - 0.7f) / 0.3f);
            dir(vf / l * (1f - turn) - turn, vz / l * (1f - turn));
            air = 1f - smooth((u - 0.78f) / 0.22f);
            tilt = 0.45f * smooth((u - 0.55f) / 0.25f) * (1f - smooth((u - 0.85f) / 0.15f));
        } else if (t < T_LEAVE) {
            pf = STAND;
            py = 0f;
            pz = 0.3f;
            dir(-1f, 0f);
            air = 0f;
            tilt = 0f;
        } else {
            float u = clamp01((t - T_LEAVE) / (T_OUT - T_LEAVE));
            float q = u * u;
            pf = STAND + 9f * q * u;
            pz = 0.3f + 12f * q;
            py = 1.2f * smooth(u * 4f) + 13f * q;
            double turn = Math.PI - smooth(u / 0.55f) * (Math.PI - Math.atan2(12, 9));
            fwdF = (float) Math.cos(turn);
            fwdZ = (float) Math.sin(turn);
            air = smooth(u / 0.12f);
            tilt = 0.4f * smooth(u / 0.2f);
        }
    }

    private static void dir(float f, float z) {
        float l = (float) Math.sqrt(f * f + z * z);
        if (l < 1e-4f) {
            f = -1f;
            z = 0f;
            l = 1f;
        }
        fwdF = f / l;
        fwdZ = z / l;
    }

    /** Punkt w układzie smoka -> scena. */
    private static float[] dp(float d, float y, float w) {
        float c = (float) Math.cos(tilt), s = (float) Math.sin(tilt);
        float yy = y - 1.3f;
        float d2 = d * c - yy * s, y2 = d * s + yy * c + 1.3f;
        return new float[]{pf + fwdF * d2 - fwdZ * w, py + y2, pz + fwdZ * d2 + fwdF * w};
    }

    // ---------------- bufor ścian ----------------

    private static final int MAXQ = 3200;
    private static final float[] V = new float[MAXQ * 12];
    private static final int[] C = new int[MAXQ];
    private static final long[] KEY = new long[MAXQ];
    private static int n;
    private static float ox, oy, oz;                     // początek sceny względem kamery

    private static final float[] W = new float[12];

    private static void put(int k, float[] p) {
        W[k * 3] = ox + sx * p[0] + ax * p[2];
        W[k * 3 + 1] = oy + p[1];
        W[k * 3 + 2] = oz + sz * p[0] + az * p[2];
    }

    private static void push(int argb) {
        if (n >= MAXQ) return;
        float cx = (W[0] + W[3] + W[6] + W[9]) / 4, cy = (W[1] + W[4] + W[7] + W[10]) / 4, cz = (W[2] + W[5] + W[8] + W[11]) / 4;
        System.arraycopy(W, 0, V, n * 12, 12);
        C[n] = argb;
        KEY[n] = ((long) Float.floatToIntBits(cx * cx + cy * cy + cz * cz) << 32) | n;
        n++;
    }

    /** Cieniowana ściana. in = punkt wewnątrz bryły (ściany tylne są pomijane); null = błona widoczna z obu stron. */
    private static void face(float[] a, float[] b, float[] c, float[] d, float[] in, int rgb, float alpha) {
        float ux = c[0] - a[0], uy = c[1] - a[1], uz = c[2] - a[2];
        float vx = d[0] - b[0], vy = d[1] - b[1], vz = d[2] - b[2];
        float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
        float nl = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (nl < 1e-9f) return;
        nx /= nl;
        ny /= nl;
        nz /= nl;
        put(0, a);
        put(1, b);
        put(2, c);
        put(3, d);
        // wektor od kamery do ściany, przeliczony na układ sceny
        float cx = (W[0] + W[3] + W[6] + W[9]) / 4, cy = (W[1] + W[4] + W[7] + W[10]) / 4, cz = (W[2] + W[5] + W[8] + W[11]) / 4;
        float view = nx * (cx * sx + cz * sz) + ny * cy + nz * (cx * ax + cz * az);
        if (in != null) {
            float mx = (a[0] + b[0] + c[0] + d[0]) / 4 - in[0], my = (a[1] + b[1] + c[1] + d[1]) / 4 - in[1],
                    mz = (a[2] + b[2] + c[2] + d[2]) / 4 - in[2];
            if (nx * mx + ny * my + nz * mz < 0) {
                nx = -nx;
                ny = -ny;
                nz = -nz;
                view = -view;
            }
            if (view >= 0f) return;
        } else if (view > 0f) {
            nx = -nx;
            ny = -ny;
            nz = -nz;
        }
        float light = nx * 0.35f + ny * 0.75f - nz * 0.55f;
        float lit = 0.66f + 0.42f * Math.max(-0.3f, Math.min(1f, light));
        push(argb(alpha, shade(rgb, lit)));
    }

    /** Kwadrat zwrócony do kamery (ogień, dym, popiół), bez cieniowania. */
    private static void puff(float f, float y, float z, float h, int col, Vector3f r, Vector3f u) {
        if ((col >>> 24) == 0) return;
        float x = ox + sx * f + ax * z, yy = oy + y, zz = oz + sz * f + az * z;
        W[0] = x - (r.x + u.x) * h; W[1] = yy - (r.y + u.y) * h; W[2] = zz - (r.z + u.z) * h;
        W[3] = x + (r.x - u.x) * h; W[4] = yy + (r.y - u.y) * h; W[5] = zz + (r.z - u.z) * h;
        W[6] = x + (r.x + u.x) * h; W[7] = yy + (r.y + u.y) * h; W[8] = zz + (r.z + u.z) * h;
        W[9] = x - (r.x - u.x) * h; W[10] = yy - (r.y - u.y) * h; W[11] = zz - (r.z - u.z) * h;
        push(col);
    }

    private static void flush(VertexConsumer vc, Matrix4f m) {
        Arrays.sort(KEY, 0, n);
        for (int i = n - 1; i >= 0; i--) {
            int q = (int) KEY[i], o = q * 12;
            for (int k = 0; k < 4; k++) vc.vertex(m, V[o + k * 3], V[o + k * 3 + 1], V[o + k * 3 + 2]).color(C[q]);
            for (int k = 3; k >= 0; k--) vc.vertex(m, V[o + k * 3], V[o + k * 3 + 1], V[o + k * 3 + 2]).color(C[q]);
        }
    }

    // ---------------- bryły ----------------

    private static final int RED = 0xC4161C, DEEP = 0x86090F, BELLY = 0xE59A45, MEMBRANE = 0xA51018,
            HORN = 0xEFE3C2, CLAW = 0x2B1A14, MOUTH = 0x4A0508, EYE = 0xFFD21E;

    /** Rura o przekroju ośmiokąta wzdłuż punktów {d, y, w, promień pionowy, promień boczny}. */
    private static void tube(float[][] p, int rgb, int belly, float alpha) {
        final int sides = 8;
        float[][] prev = null;
        float[] prevC = null;
        float psd = 0f, psw = 0f, pud = 0f, puy = 0f, puw = 0f;     // bok i góra poprzedniego przekroju (bez skręcania)
        for (int i = 0; i < p.length; i++) {
            float[] a = p[Math.max(0, i - 1)], b = p[Math.min(p.length - 1, i + 1)];
            float td = b[0] - a[0], ty = b[1] - a[1], tw = b[2] - a[2];
            float tl = (float) Math.sqrt(td * td + ty * ty + tw * tw);
            if (tl < 1e-6f) {
                td = 1f;
                ty = 0f;
                tw = 0f;
                tl = 1f;
            }
            td /= tl;
            ty /= tl;
            tw /= tl;
            // bok = prostopadle do kierunku i pionu; "góra" = bok x kierunek
            float sd = -tw, sw = td;
            float sl = (float) Math.sqrt(sd * sd + sw * sw);
            if (sl < 0.15f) {
                sd = 0f;
                sw = 1f;
                sl = 1f;
            }
            sd /= sl;
            sw /= sl;
            float ud = -sw * ty, uy = sw * td - sd * tw, uw = sd * ty;
            if (i > 0 && sd * psd + sw * psw < 0f) {
                sd = -sd;
                sw = -sw;
            }
            if (i == 0 ? uy < 0f : ud * pud + uy * puy + uw * puw < 0f) {
                ud = -ud;
                uy = -uy;
                uw = -uw;
            }
            psd = sd;
            psw = sw;
            pud = ud;
            puy = uy;
            puw = uw;
            float[][] ring = new float[sides][];
            for (int j = 0; j < sides; j++) {
                double an = (j + 0.5) * Math.PI * 2 / sides;
                float c = (float) Math.cos(an) * p[i][4], s = (float) Math.sin(an) * p[i][3];
                ring[j] = dp(p[i][0] + sd * c + ud * s, p[i][1] + uy * s, p[i][2] + sw * c + uw * s);
            }
            float[] center = dp(p[i][0], p[i][1], p[i][2]);
            if (prev != null) {
                float[] in = {(center[0] + prevC[0]) / 2, (center[1] + prevC[1]) / 2, (center[2] + prevC[2]) / 2};
                for (int j = 0; j < sides; j++) {
                    int k = (j + 1) % sides;
                    boolean low = Math.sin((j + 1) * Math.PI * 2 / sides) < -0.6;
                    int col = low ? belly : ((i + j) % 2 == 0 ? rgb : shade(rgb, 0.9f));   // delikatny wzór łusek
                    face(prev[j], prev[k], ring[k], ring[j], in, col, alpha);
                }
            }
            if (i == 0 || i == p.length - 1) {                                              // zaślepki
                for (int j = 0; j < sides; j += 2) {
                    float[] in = i == 0 ? dp(p[1][0], p[1][1], p[1][2]) : prevC;
                    face(center, ring[j], ring[(j + 1) % sides], ring[(j + 2) % sides], in, rgb, alpha);
                }
            }
            prev = ring;
            prevC = center;
        }
    }

    /** Ostrosłup: podstawa wokół (bd, by, bw), czubek (td, ty, tw). Rogi, kolce, pazury, zęby. */
    private static void cone(float bd, float by, float bw, float r, float td, float ty, float tw, int rgb, float alpha) {
        float[] a = dp(bd + r, by, bw), b = dp(bd, by, bw + r), c = dp(bd - r, by, bw), d = dp(bd, by, bw - r);
        float[] tip = dp(td, ty, tw);
        float[] in = dp(bd * 0.75f + td * 0.25f, by * 0.75f + ty * 0.25f, bw * 0.75f + tw * 0.25f);
        face(a, b, tip, tip, in, rgb, alpha);
        face(b, c, tip, tip, in, rgb, alpha);
        face(c, d, tip, tip, in, rgb, alpha);
        face(d, a, tip, tip, in, rgb, alpha);
    }

    // ---------------- smok ----------------

    private static float mouthD, mouthY;                 // wylot pyska (układ smoka)
    private static float jaw;

    private static void dragon(float t, float alpha) {
        float ready = smooth((t - T_LAND - 0.1f) / 0.45f) * (1f - smooth((t - T_FIRE + 0.15f) / 0.2f));   // zamach
        float breathe = smooth((t - T_FIRE + 0.1f) / 0.2f) * (1f - smooth((t - T_FIRE_END) / 0.35f));
        float roar = smooth((t - T_FIRE_END - 0.05f) / 0.2f) * (1f - smooth((t - T_LEAVE) / 0.3f));
        float idle = (float) Math.sin(t * 2.6f) * 0.04f;

        // głowa: {d, y} oraz pochylenie (dodatnie = w dół)
        float hd = 1.95f - 0.55f * ready + 0.45f * breathe - 0.3f * roar + 0.35f * air;
        float hy = 2.7f + 0.45f * ready - 0.55f * breathe + 0.6f * roar - 0.5f * air + idle;
        float hp = 0.12f - 0.25f * ready + 0.42f * breathe - 0.75f * roar;
        jaw = 0.08f + 0.65f * breathe + 0.6f * roar + 0.2f * ready;
        float shake = breathe * 0.025f * (float) Math.sin(t * 33f);
        hy += shake;

        // tułów
        tube(new float[][]{
                {-1.15f, 1.3f, 0, 0.24f, 0.24f}, {-0.75f, 1.33f, 0, 0.5f, 0.52f}, {-0.15f, 1.33f, 0, 0.5f, 0.5f},
                {0.45f, 1.42f, 0, 0.62f, 0.6f}, {0.95f, 1.62f, 0, 0.42f, 0.42f}}, RED, BELLY, alpha);

        // szyja: krzywa od piersi do tyłu głowy
        float[][] neck = new float[8][];
        float c1d = 1.55f, c1y = 1.85f, c2d = hd - 0.85f, c2y = hy + 0.15f;
        for (int i = 0; i < 8; i++) {
            float u = i / 7f, v = 1f - u;
            float d = v * v * v * 0.8f + 3 * v * v * u * c1d + 3 * v * u * u * c2d + u * u * u * hd;
            float y = v * v * v * 1.6f + 3 * v * v * u * c1y + 3 * v * u * u * c2y + u * u * u * hy;
            float r = 0.38f - 0.19f * u;
            neck[i] = new float[]{d, y, 0, r, r};
        }
        tube(neck, RED, BELLY, alpha);
        for (int i = 1; i < 7; i++) {
            float r = neck[i][3];
            cone(neck[i][0], neck[i][1] + r * 0.85f, 0, 0.09f, neck[i][0] - 0.2f, neck[i][1] + r + 0.24f, 0, HORN, alpha);
        }
        for (int i = 0; i < 4; i++) {
            float d = 0.45f - i * 0.45f, y = i == 0 ? 2.0f : 1.8f;
            cone(d, y, 0, 0.13f, d - 0.3f, y + 0.36f - i * 0.03f, 0, HORN, alpha);
        }

        // ogon
        float[][] tail = new float[10][];
        for (int i = 0; i < 10; i++) {
            float u = i / 9f;
            float d = -1.05f - 2.7f * u;
            float y = 1.3f - (1f - air) * 1.1f * (float) Math.sin(u * 1.9f) + air * 0.18f * u * (float) Math.sin(t * 5f - u * 4f);
            y = Math.max(0.12f, y);
            float w = 0.55f * u * (float) Math.sin(t * 2.3f - u * 3.6f);
            float r = 0.27f * (1f - u) + 0.04f;
            tail[i] = new float[]{d, y, w, r, r};
        }
        tube(tail, RED, BELLY, alpha);
        for (int i = 1; i < 8; i++) {
            float[] q = tail[i];
            cone(q[0], q[1] + q[3] * 0.8f, q[2], 0.07f, q[0] - 0.18f, q[1] + q[3] + 0.2f - i * 0.012f, q[2], HORN, alpha);
        }
        float[] e = tail[9];                              // grot na końcu ogona
        float[] a0 = dp(e[0] + 0.1f, e[1], e[2]), a1 = dp(e[0] - 0.22f, e[1] + 0.28f, e[2]),
                a2 = dp(e[0] - 0.65f, e[1], e[2]), a3 = dp(e[0] - 0.22f, e[1] - 0.16f, e[2]);
        face(a0, a1, a2, a3, null, DEEP, alpha);

        for (int side = -1; side <= 1; side += 2) {
            leg(side, true, alpha);
            leg(side, false, alpha);
            wing(side, t, ready, breathe, roar, alpha);
        }
        head(hd, hy, hp, t, breathe, alpha);
    }

    private static void leg(int side, boolean front, float alpha) {
        float g = 1f - air;
        float hipD = front ? 0.6f : -0.7f, hipY = front ? 1.2f : 1.25f;
        float w = side * (front ? 0.46f : 0.44f);
        // staw i stopa: na ziemi / podkulone w locie
        float kd = hipD + (front ? -0.05f : 0.45f) * g + (front ? 0.15f : -0.2f) * air;
        float ky = (front ? 0.62f : 0.72f) * g + 0.75f * air;
        float fd = hipD + (front ? 0.3f : 0.02f) * g + (front ? -0.25f : -0.75f) * air;
        float fy = 0.12f * g + 0.62f * air;
        float fw = w * 1.3f;
        float thick = front ? 0.19f : 0.29f;
        tube(new float[][]{
                {hipD, hipY, w, thick * 1.25f, thick}, {kd, ky, fw, thick * 0.7f, thick * 0.65f},
                {fd, fy + 0.06f, fw, 0.11f, 0.11f}}, RED, DEEP, alpha);
        tube(new float[][]{{fd - 0.1f, fy, fw, 0.09f, 0.13f}, {fd + 0.25f, fy - 0.02f, fw, 0.08f, 0.17f}}, DEEP, DEEP, alpha);
        for (int i = -1; i <= 1; i++) {
            cone(fd + 0.25f, fy - 0.02f, fw + i * 0.11f, 0.05f, fd + 0.46f, fy - 0.11f, fw + i * 0.14f, CLAW, alpha);
        }
    }

    /** Skrzydło: punkty {do przodu, rozpiętość}; unoszone wokół osi tułowia. */
    private static void wing(int side, float t, float ready, float breathe, float roar, float alpha) {
        float open = Math.max(air, Math.max(0.35f * ready, Math.max(0.6f * breathe, 0.95f * roar)));
        float flap = (float) Math.sin(t * 7.5f);
        float lift = air * (0.15f + 0.75f * flap) + (1f - air) * (0.95f - 0.35f * open + 0.05f * (float) Math.sin(t * 3f));
        float[][] fly = {{0f, 0f}, {0.55f, 1.25f}, {0.9f, 2.5f}, {0.15f, 4.3f}, {-1.1f, 3.5f}, {-1.55f, 2.0f}, {-0.95f, 0f}};
        float[][] fold = {{0f, 0f}, {-0.35f, 0.65f}, {0.45f, 1.15f}, {-2.0f, 1.45f}, {-1.75f, 0.95f}, {-1.35f, 0.6f}, {-0.95f, 0f}};
        float[][] p = new float[7][];
        for (int i = 0; i < 7; i++) {
            float d = fold[i][0] + (fly[i][0] - fold[i][0]) * open;
            float s = fold[i][1] + (fly[i][1] - fold[i][1]) * open;
            float bend = lift + (i >= 3 && i <= 4 ? air * 0.25f * (float) Math.sin(t * 7.5f - 1.1f) : 0f);
            p[i] = new float[]{0.5f + d, 1.8f + s * (float) Math.sin(bend), side * (0.32f + s * (float) Math.cos(bend))};
        }
        float[] sh = p[0], el = p[1], wr = p[2], t1 = p[3], t2 = p[4], t3 = p[5], hip = p[6];
        // błona: ząbkowana krawędź (środek między palcami cofnięty w stronę nadgarstka)
        float[] m12 = scallop(t1, t2, wr), m23 = scallop(t2, t3, wr), m3h = scallop(t3, hip, el);
        membrane(wr, t1, m12, alpha);
        membrane(wr, m12, t2, alpha);
        membrane(wr, t2, m23, alpha);
        membrane(wr, m23, t3, alpha);
        membrane(wr, t3, el, alpha);
        membrane(el, t3, m3h, alpha);
        membrane(el, m3h, hip, alpha);
        membrane(el, hip, sh, alpha);
        bone(sh, el, 0.12f, 0.1f, alpha);
        bone(el, wr, 0.1f, 0.08f, alpha);
        bone(wr, t1, 0.065f, 0.015f, alpha);
        bone(wr, t2, 0.055f, 0.012f, alpha);
        bone(wr, t3, 0.05f, 0.012f, alpha);
        cone(wr[0], wr[1], wr[2], 0.08f, wr[0] + 0.32f, wr[1] + 0.22f, wr[2], HORN, alpha);
    }

    private static float[] scallop(float[] a, float[] b, float[] to) {
        float[] r = new float[3];
        for (int k = 0; k < 3; k++) r[k] = (a[k] + b[k]) * 0.5f * 0.82f + to[k] * 0.18f;
        return r;
    }

    private static void membrane(float[] a, float[] b, float[] c, float alpha) {
        float[] ab = {(a[0] + b[0]) / 2, (a[1] + b[1]) / 2, (a[2] + b[2]) / 2};
        float[] ac = {(a[0] + c[0]) / 2, (a[1] + c[1]) / 2, (a[2] + c[2]) / 2};
        float[] pa = dp(a[0], a[1], a[2]), pb = dp(b[0], b[1], b[2]), pc = dp(c[0], c[1], c[2]);
        float[] pab = dp(ab[0], ab[1], ab[2]), pac = dp(ac[0], ac[1], ac[2]);
        face(pa, pab, pac, pac, null, shade(MEMBRANE, 0.85f), alpha);
        face(pab, pb, pc, pac, null, MEMBRANE, alpha);
    }

    private static void bone(float[] a, float[] b, float ra, float rb, float alpha) {
        float[] mid = {(a[0] + b[0]) / 2, (a[1] + b[1]) / 2, (a[2] + b[2]) / 2};
        float rm = (ra + rb) / 2;
        tube(new float[][]{{a[0], a[1], a[2], ra, ra}, {mid[0], mid[1], mid[2], rm, rm}, {b[0], b[1], b[2], rb, rb}},
                RED, DEEP, alpha);
    }

    private static void head(float hd, float hy, float hp, float t, float breathe, float alpha) {
        float c = (float) Math.cos(hp), s = (float) Math.sin(hp);
        float jc = (float) Math.cos(hp + jaw), js = (float) Math.sin(hp + jaw);
        // czaszka i pysk
        tube(new float[][]{
                h(hd, hy, c, s, -0.15f, 0.02f, 0.17f, 0.19f), h(hd, hy, c, s, 0.15f, 0.07f, 0.28f, 0.3f),
                h(hd, hy, c, s, 0.45f, 0.05f, 0.21f, 0.22f), h(hd, hy, c, s, 0.72f, 0.03f, 0.13f, 0.17f),
                h(hd, hy, c, s, 0.98f, 0.03f, 0.11f, 0.14f)}, RED, MOUTH, alpha);
        // żuchwa
        tube(new float[][]{
                h(hd, hy, jc, js, 0.1f, -0.16f, 0.1f, 0.2f), h(hd, hy, jc, js, 0.5f, -0.17f, 0.08f, 0.16f),
                h(hd, hy, jc, js, 0.88f, -0.15f, 0.055f, 0.1f)}, DEEP, BELLY, alpha);
        for (int side = -1; side <= 1; side += 2) {
            // rogi: dwie pary do tyłu
            float[] b = h(hd, hy, c, s, 0.06f, 0.26f, 0, 0), tip = h(hd, hy, c, s, -0.6f, 0.62f, 0, 0);
            cone(b[0], b[1], side * 0.17f, 0.1f, tip[0], tip[1], side * 0.38f, HORN, alpha);
            b = h(hd, hy, c, s, -0.02f, 0.06f, 0, 0);
            tip = h(hd, hy, c, s, -0.45f, 0.1f, 0, 0);
            cone(b[0], b[1], side * 0.26f, 0.07f, tip[0], tip[1], side * 0.46f, HORN, alpha);
            // brew, oko ze źrenicą, nozdrze
            tube(new float[][]{h(hd, hy, c, s, 0.18f, 0.29f, 0.05f, 0.07f), h(hd, hy, c, s, 0.52f, 0.2f, 0.035f, 0.05f)},
                    DEEP, DEEP, alpha);
            eye(hd, hy, c, s, side * 0.29f, alpha);
            float[] nose = h(hd, hy, c, s, 0.9f, 0.14f, 0, 0), up = h(hd, hy, c, s, 0.86f, 0.22f, 0, 0);
            cone(nose[0], nose[1], side * 0.08f, 0.05f, up[0], up[1], side * 0.1f, CLAW, alpha);
            // zęby
            for (int i = 0; i < 4; i++) {
                float a = 0.55f + i * 0.13f;
                float[] base = h(hd, hy, c, s, a, -0.07f, 0, 0), end = h(hd, hy, c, s, a + 0.01f, -0.19f, 0, 0);
                cone(base[0], base[1], side * 0.12f, 0.028f, end[0], end[1], side * 0.12f, 0xFFF8E8, alpha);
                base = h(hd, hy, jc, js, a - 0.07f, -0.12f, 0, 0);
                end = h(hd, hy, jc, js, a - 0.06f, -0.02f, 0, 0);
                cone(base[0], base[1], side * 0.09f, 0.024f, end[0], end[1], side * 0.09f, 0xFFF8E8, alpha);
            }
        }
        float[] mouth = h(hd, hy, c, s, 0.95f, -0.12f, 0, 0);
        mouthD = mouth[0];
        mouthY = mouth[1];
    }

    private static void eye(float hd, float hy, float c, float s, float w, float alpha) {
        float[][] q = {h(hd, hy, c, s, 0.23f, 0.14f, 0, 0), h(hd, hy, c, s, 0.34f, 0.21f, 0, 0),
                h(hd, hy, c, s, 0.47f, 0.13f, 0, 0), h(hd, hy, c, s, 0.34f, 0.09f, 0, 0),
                h(hd, hy, c, s, 0.33f, 0.19f, 0, 0), h(hd, hy, c, s, 0.37f, 0.15f, 0, 0),
                h(hd, hy, c, s, 0.35f, 0.1f, 0, 0), h(hd, hy, c, s, 0.31f, 0.15f, 0, 0)};
        float[] in = dp(q[0][0] + 0.1f, q[0][1], 0f);
        float w2 = w + Math.signum(w) * 0.012f;
        // oko świeci: bez cieniowania
        flat(dp(q[0][0], q[0][1], w), dp(q[1][0], q[1][1], w), dp(q[2][0], q[2][1], w), dp(q[3][0], q[3][1], w), in, argb(alpha, EYE));
        flat(dp(q[4][0], q[4][1], w2), dp(q[5][0], q[5][1], w2), dp(q[6][0], q[6][1], w2), dp(q[7][0], q[7][1], w2), in, argb(alpha, 0x120500));
    }

    /** Ściana bez cieniowania, widoczna tylko po stronie przeciwnej do punktu "in". */
    private static void flat(float[] a, float[] b, float[] c, float[] d, float[] in, int col) {
        int before = n;
        face(a, b, c, d, in, 0xFFFFFF, 1f);
        if (n > before) C[n - 1] = col;
    }

    /** Punkt przekroju głowy: (wzdłuż, w górę) obrócone o pochylenie głowy. */
    private static float[] h(float hd, float hy, float c, float s, float along, float up, float ry, float rw) {
        return new float[]{hd + along * c + up * s, hy - along * s + up * c, 0f, ry, rw};
    }

    // ---------------- ogień, popiół, dym ----------------

    private static final float LIFE = 0.5f;

    private static void fire(float t, Vector3f r, Vector3f u) {
        if (t < T_FIRE || t > T_FIRE_END + LIFE) return;
        float[] m = dp(mouthD, mouthY, 0f);
        float dur = T_FIRE_END - T_FIRE;
        float charge = smooth((t - T_FIRE) / 0.25f);
        for (int i = 0; i < NF; i++) {
            // każda cząstka krąży w pętli przez cały czas ziania
            float phase = (i / (float) NF) * LIFE * 7f % LIFE;
            float k = t - T_FIRE - phase;
            if (k < 0f) continue;
            float age = k % LIFE;
            if (t - age > T_FIRE_END) continue;
            float q = age / LIFE;
            float reach = 1.15f * (q * (1.7f - 0.7f * q)) * charge;
            float tf = 0f, ty = 0.85f + 0.75f * R2[i] * (0.3f + 0.7f * R3[i]), tz = 0f;    // cel: całe ciało
            float spread = 0.07f + 0.42f * q * q;
            float f = m[0] + (tf - m[0]) * reach + R1[i] * spread * 0.7f;
            float y = m[1] + (ty - m[1]) * Math.min(1f, reach) + R2[i] * spread * 0.6f + 0.55f * q * q * q;
            float z = m[2] + (tz - m[2]) * reach + (R3[i] * 2f - 1f) * spread;
            y = Math.max(0.05f, y);
            int rgb = q < 0.3f ? mix(0xFFFBD0, 0xFFD028, q / 0.3f) : q < 0.65f ? mix(0xFFD028, 0xFF7A00, (q - 0.3f) / 0.35f)
                    : q < 0.85f ? mix(0xFF7A00, 0xD62205, (q - 0.65f) / 0.2f) : mix(0xD62205, 0x3A2A25, (q - 0.85f) / 0.15f);
            float alpha = (q < 0.6f ? 0.8f : 0.8f * (1f - (q - 0.6f) * 2.2f)) * smooth(age / 0.03f);
            puff(f, y, z, 0.04f + 0.13f * q * (0.6f + R3[i]), argb(alpha, rgb), r, u);
        }
        // płomienie liżące ziemię wokół ofiary
        float a = smooth((t - T_FIRE - 0.3f) / 0.3f) * (1f - smooth((t - T_FIRE_END) / 0.5f));
        for (int i = 0; i < 60; i++) {
            float q = (t * (1.4f + R3[i]) + i * 0.618f) % 1f;
            double an = i * 2.399;
            float rad = 0.35f + 0.45f * R3[i];
            puff((float) Math.cos(an) * rad, 0.05f + q * (0.6f + 0.7f * R3[i]), (float) Math.sin(an) * rad,
                    0.09f * (1f - q) + 0.015f, argb(0.85f * a * (1f - q), mix(0xFFD53A, 0xD52A05, q)), r, u);
        }
    }

    private static float moundHeight(float rad) {
        float u = clamp01(1f - rad / 0.75f);
        return 0.24f * u * u * (3f - 2f * u);
    }

    private static void ash(float t, Vector3f r, Vector3f u) {
        float fade = 1f - smooth((t - T_ASH_OFF) / (T_END - T_ASH_OFF));
        float grow = smooth((t - T_CRUMBLE) / (T_GONE - T_CRUMBLE + 0.2f));
        if (grow <= 0.01f || fade <= 0.01f) return;
        // kopczyk
        final int seg = 14, rings = 4;
        float[] in = {0f, -0.3f, 0f};
        for (int k = 0; k < rings; k++) {
            float r0 = 0.66f * k / rings, r1 = 0.66f * (k + 1) / rings;
            for (int i = 0; i < seg; i++) {
                double a0 = i * Math.PI * 2 / seg, a1 = (i + 1) * Math.PI * 2 / seg;
                float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
                float y0 = 0.01f + moundHeight(r0) * grow, y1 = 0.01f + moundHeight(r1) * grow;
                face(new float[]{c0 * r0, y0, s0 * r0}, new float[]{c0 * r1, y1, s0 * r1},
                        new float[]{c1 * r1, y1, s1 * r1}, new float[]{c1 * r0, y0, s1 * r0}, in,
                        (i * 7 + k * 3) % 3 == 0 ? 0x4A4644 : (i + k) % 2 == 0 ? 0x6A6563 : 0x57524F, fade);
            }
        }
        // grudki i żarzące się węgielki
        float cool = 1f - smooth((t - T_GONE) / 2.6f);
        for (int i = 0; i < NA; i++) {
            float born = T_CRUMBLE + AK[i] * (T_GONE - T_CRUMBLE - 0.1f);
            if (t < born) continue;
            float fall = clamp01((t - born) / 0.45f);
            float y = AH[i] + (1f - fall * fall) * (0.3f + 1.2f * ((AK[i] * 7f) % 1f));
            float f = AF[i] * (0.4f + 0.6f * fall), z = AZ[i] * (0.4f + 0.6f * fall);
            int rgb = mix(0x2E2B2A, 0xA7A19D, (AK[i] * 13f) % 1f);
            if (i % 9 == 0) rgb = mix(rgb, 0xFF6A10, cool * (0.6f + 0.4f * (float) Math.sin(t * 9f + i)));
            puff(f, y, z, AS[i], argb(fade, rgb), r, u);
        }
    }

    private static void smoke(float t, Vector3f r, Vector3f u) {
        float a = smooth((t - T_FIRE - 0.8f) / 0.6f) * (1f - smooth((t - T_LEAVE - 0.8f) / 1.4f));
        if (a <= 0.01f) return;
        for (int i = 0; i < 36; i++) {
            float q = (t * 0.45f + i * 0.618f) % 1f;
            float f = R1[i] * (0.25f + 0.5f * q), z = R2[i] * (0.25f + 0.5f * q);
            puff(f, 0.2f + 2.6f * q, z, 0.06f + 0.18f * q, argb(0.3f * a * (1f - q), 0x35302E), r, u);
        }
        // kurz przy lądowaniu i starcie
        dust(t - T_LAND + 0.15f, r, u);
        dust(t - T_LEAVE - 0.1f, r, u);
    }

    private static void dust(float k, Vector3f r, Vector3f u) {
        if (k < 0f || k > 0.9f) return;
        float q = k / 0.9f, out = 1f - (1f - q) * (1f - q);
        for (int i = 0; i < 90; i++) {
            double an = i * 2.399;
            float rad = 0.7f + out * (0.6f + 1.7f * R3[i]);
            puff(STAND + (float) Math.cos(an) * rad, 0.12f + 0.3f * out * R3[i + 40], 0.3f + (float) Math.sin(an) * rad,
                    0.03f + 0.08f * out * R3[i + 90], argb(0.6f * (1f - q), 0xC9BCA6), r, u);
        }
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
        ox = (float) (baseX - cam.x);
        oy = (float) (baseY - cam.y);
        oz = (float) (baseZ - cam.z);
        Vector3f r = new Vector3f(1, 0, 0).rotate(camera.getRotation());
        Vector3f u = new Vector3f(0, 1, 0).rotate(camera.getRotation());
        n = 0;

        ash(t, r, u);
        if (t < T_OUT) {
            pose(t);
            float alpha = smooth(t / 0.25f) * (1f - smooth((t - T_OUT + 0.6f) / 0.6f));
            if (alpha > 0.01f) {
                dragon(t, alpha);
                fire(t, r, u);
            }
        }
        smoke(t, r, u);
        flush(vc, m);
    }

    // ---------------- pomocnicze ----------------

    private static int shade(int rgb, float k) {
        int r = Math.min(255, (int) (((rgb >> 16) & 0xFF) * k)), g = Math.min(255, (int) (((rgb >> 8) & 0xFF) * k)),
                b = Math.min(255, (int) ((rgb & 0xFF) * k));
        return (r << 16) | (g << 8) | b;
    }

    private static int mix(int a, int b, float t) {
        t = clamp01(t);
        int r = (int) (((a >> 16) & 0xFF) * (1 - t) + ((b >> 16) & 0xFF) * t);
        int g = (int) (((a >> 8) & 0xFF) * (1 - t) + ((b >> 8) & 0xFF) * t);
        int bl = (int) ((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
        return (r << 16) | (g << 8) | bl;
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
