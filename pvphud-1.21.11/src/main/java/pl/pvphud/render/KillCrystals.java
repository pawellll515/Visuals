package pl.pvphud.render;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Random;

/**
 * Efekt zabójstwa: 6 kryształów 3D przylatuje z nieba, ustawia się w półkole nad zabitym graczem i strzela w niego
 * laserami. Po chwili kryształy odlatują w niebo, coraz szybciej (bez teleportacji).
 *
 * Etap 1: kryształy, lasery, przylot i odlot. Uniesienie ciała i jego rozpływanie dojdą w następnych etapach.
 */
public final class KillCrystals {
    private KillCrystals() {}

    private static final int N = 6;
    // niebieski, zielony, żółty, pomarańczowy, czerwony, fioletowy
    private static final int[] COLORS = {0x3D8BFF, 0x3DDC6B, 0xFFE23D, 0xFF9A2E, 0xFF3D3D, 0xA855FF};

    // oś czasu (sekundy)
    private static final float STAGGER = 0.09f;       // opóźnienie między kolejnymi kryształami
    private static final float ARRIVE = 1.0f;         // przelot z nieba (hamowanie przy lądowaniu)
    private static final float LASER_DELAY = 0.15f;   // po przylocie zaczyna strzelać
    // lasery strzelają po kolei: żółty, niebieski, czerwony, zielony, fioletowy, pomarańczowy (indeksy w COLORS)
    private static final int[] FIRE_ORDER = {2, 0, 4, 1, 5, 3};
    private static final float[] FIRE_DUR = {0.75f, 0.5f, 0.75f, 0.75f, 0.75f, 0.75f};
    private static final float LASER_TIME = 4.25f;    // suma czasów strzelania
    private static final float LASER_FADE = 0.4f;    // jak długo laser gaśnie po końcu swojego slotu
    private static final float HOLD_AFTER = 1.0f;     // po laserach kryształy jeszcze chwilę wiszą
    private static final float DEPART = 1.2f;         // odlot z przyspieszeniem

    private static final float T_LASER_START = (N - 1) * STAGGER + ARRIVE + LASER_DELAY;   // wszystkie już wiszą
    private static final float T_LASER_END = T_LASER_START + LASER_TIME + LASER_FADE;
    private static final float[] FIRE_OFF = new float[N];      // początek strzału kryształu i (względem T_LASER_START)
    private static final float[] FIRE_LEN = new float[N];

    static {
        float acc = 0f;
        for (int k = 0; k < N; k++) {
            FIRE_OFF[FIRE_ORDER[k]] = acc;
            FIRE_LEN[FIRE_ORDER[k]] = FIRE_DUR[k];
            acc += FIRE_DUR[k];
        }
    }
    private static final float T_DEPART = T_LASER_END + HOLD_AFTER;
    private static final float T_TOTAL = T_DEPART + (N - 1) * STAGGER + DEPART;

    private static final float SKY = 34f;             // z jakiej wysokości przylatują
    private static final float ARC_RADIUS = 3.2f;
    private static final float ARC_BASE = 1.8f;       // wysokość środka łuku nad stopami
    private static final float ARC_HEIGHT = 2.4f;     // szczyt łuku = ARC_BASE + ARC_HEIGHT (ok. 4 bloki nad ziemią)

    private static final Random RNG = new Random();

    private static boolean registered;
    private static boolean active;
    private static long startNs;
    private static double ox, oy, oz;                         // pozycja stóp zabitego
    private static final double[] HX = new double[N], HY = new double[N], HZ = new double[N];   // pozycje zawisu
    private static final float[] SX = new float[N], SZ = new float[N];                           // boczne przesunięcie startu
    private static final float[] PH = new float[N];                                              // faza (kołysanie, lasery)

    // bieżące pozycje kryształów (świat) w tej klatce
    private static final double[] CX = new double[N], CY = new double[N], CZ = new double[N];
    private static final boolean[] VIS = new boolean[N];

    /** Uruchamia efekt na pozycji zabitego gracza (stopy). Null = nic. */
    public static void start(Vec3d feet) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (feet == null || mc.world == null) return;
        if (!registered) {
            registered = true;
            WorldRenderEvents.AFTER_ENTITIES.register(KillCrystals::render);
        }
        ox = feet.x;
        oy = feet.y;
        oz = feet.z;

        // półkole w pionowej płaszczyźnie zwróconej do kamery
        double dx = 0, dz = 1;
        if (mc.gameRenderer != null && mc.gameRenderer.getCamera() != null) {
            Vec3d cp = mc.gameRenderer.getCamera().getCameraPos();
            dx = cp.x - ox;
            dz = cp.z - oz;
        }
        double dl = Math.sqrt(dx * dx + dz * dz);
        if (dl < 1e-3) {
            dx = 0;
            dz = 1;
        } else {
            dx /= dl;
            dz /= dl;
        }
        double rx = -dz, rz = dx;                 // poziomy wektor w prawo od kamery
        for (int i = 0; i < N; i++) {
            double th = Math.toRadians(25 + 130.0 * i / (N - 1));
            double x = Math.cos(th) * ARC_RADIUS;
            double y = ARC_BASE + Math.sin(th) * ARC_HEIGHT;
            HX[i] = ox + rx * x + dx * 0.3;
            HY[i] = oy + y;
            HZ[i] = oz + rz * x + dz * 0.3;
            double a = RNG.nextDouble() * Math.PI * 2;
            SX[i] = (float) Math.cos(a) * 5f;
            SZ[i] = (float) Math.sin(a) * 5f;
            PH[i] = RNG.nextFloat() * 6.2832f;
        }
        startNs = System.nanoTime();
        active = true;
    }

    // ---------------- ciało zabitego (wołane z mixina renderera gracza) ----------------

    private static final float LIFT = 0.5f;           // o ile unosi się ciało
    private static boolean bodyPushed;

    /**
     * Unosi umierającego gracza o 0.5 bloku i nadaje mu luźną pozycję "bez grawitacji". Zwraca true, gdy to ten gracz
     * (wtedy mixin zeruje też przechył śmierci). Po rysowaniu trzeba wywołać endBody.
     */
    public static boolean applyBody(float deathTime, double x, double y, double z, MatrixStack ms) {
        bodyPushed = false;
        if (!active || deathTime <= 0f) return false;
        double dx = x - ox, dz = z - oz, dy = y - oy;
        if (dx * dx + dz * dz > 9.0 || Math.abs(dy) > 2.0) return false;     // to nie ten gracz
        float t = (System.nanoTime() - startNs) / 1.0e9f;
        float u = smooth(t / 0.5f);                                          // płynne wznoszenie
        float bob = 0.04f * (float) Math.sin(t * 1.8f) * u;
        ms.push();
        bodyPushed = true;
        ms.translate(0.0, LIFT * u + bob, 0.0);
        // ciało zostaje w pionie; tylko ledwo zauważalne kołysanie wokół środka tułowia
        ms.translate(0.0, 0.9, 0.0);
        ms.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(u * 1.5f * (float) Math.sin(t * 0.7f + 1f)));
        ms.multiply(RotationAxis.POSITIVE_X.rotationDegrees(u * 1.5f * (float) Math.sin(t * 0.9f)));
        ms.translate(0.0, -0.9, 0.0);
        return true;
    }

    public static void endBody(MatrixStack ms) {
        if (bodyPushed) {
            bodyPushed = false;
            ms.pop();
        }
    }

    // ---------------- ruch ----------------

    private static float smooth(float u) {
        u = clamp01(u);
        return u * u * (3f - 2f * u);
    }

    private static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    /** Pozycja kryształu i w chwili t; zwraca false, gdy go jeszcze/już nie ma. */
    private static boolean place(int i, float t) {
        float tIn = i * STAGGER;
        if (t < tIn) return false;
        float tOut = T_DEPART + i * STAGGER;
        double sx = HX[i] + SX[i], sy = HY[i] + SKY, sz = HZ[i] + SZ[i];
        if (t < tOut) {
            float u = clamp01((t - tIn) / ARRIVE);
            float s = 1f - (1f - u) * (1f - u) * (1f - u);              // zwalnia przy lądowaniu
            float bob = 0.08f * (float) Math.sin(t * 2.2f + PH[i]) * s;
            CX[i] = sx + (HX[i] - sx) * s;
            CY[i] = sy + (HY[i] - sy) * s + bob;
            CZ[i] = sz + (HZ[i] - sz) * s;
            return true;
        }
        float v = (t - tOut) / DEPART;
        if (v >= 1f) return false;
        float q = v * v * 1.25f;                                         // coraz szybciej, bez skoku
        CX[i] = HX[i] + (sx - HX[i]) * q;
        CY[i] = HY[i] + (sy - HY[i]) * q;
        CZ[i] = HZ[i] + (sz - HZ[i]) * q;
        return true;
    }

    // ---------------- render ----------------

    private static void render(WorldRenderContext ctx) {
        if (!active) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null) {
            active = false;
            return;
        }
        float t = (System.nanoTime() - startNs) / 1.0e9f;
        if (t > T_TOTAL) {
            active = false;
            return;
        }
        MatrixStack ms = ctx.matrices();
        VertexConsumerProvider vcp = ctx.consumers();
        if (ms == null || vcp == null) return;

        Camera camera = mc.gameRenderer.getCamera();
        Vec3d cam = camera.getCameraPos();
        VertexConsumer vc = vcp.getBuffer(RenderLayers.debugQuads());
        Matrix4f m = ms.peek().getPositionMatrix();
        Vector3f right = new Vector3f(1, 0, 0).rotate(camera.getRotation());
        Vector3f up = new Vector3f(0, 1, 0).rotate(camera.getRotation());

        for (int i = 0; i < N; i++) VIS[i] = place(i, t);

        // 1) kryształy
        for (int i = 0; i < N; i++) {
            if (!VIS[i]) continue;
            float x = (float) (CX[i] - cam.x), y = (float) (CY[i] - cam.y), z = (float) (CZ[i] - cam.z);
            float ang = t * 1.6f + PH[i];
            crystal(vc, m, x, y, z, ang, 0.55f, 0.38f, 0.58f, 0.46f, mix(COLORS[i], 0xFFFFFF, 0.55f), 1f);   // jasny rdzeń
            crystal(vc, m, x, y, z, ang, 1f, 0.38f, 0.58f, 0.46f, COLORS[i], 0.80f);                         // ściany
        }

        // 2) lasery
        for (int i = 0; i < N; i++) {
            if (!VIS[i]) continue;
            float s0 = T_LASER_START + FIRE_OFF[i], s1 = s0 + FIRE_LEN[i];
            if (t < s0 || t > s1 + LASER_FADE) continue;
            float fin = clamp01((t - s0) / 0.12f);
            float fout = 1f - clamp01((t - s1) / LASER_FADE);
            float a = smooth(fin) * smooth(fout);
            if (a <= 0.01f) continue;
            // punkt trafienia przesuwa się wzdłuż ciała
            float frac = 0.5f + 0.5f * (float) Math.sin(t * 9f + PH[i] * 3f);
            double bx = ox + 0.08 * Math.sin(t * 23f + PH[i]);
            double by = oy + 0.15 + frac * 1.45;
            double bz = oz + 0.08 * Math.cos(t * 19f + PH[i]);
            float ax = (float) (CX[i] - cam.x), ay = (float) (CY[i] - 0.46 - cam.y), az = (float) (CZ[i] - cam.z);
            float ex = (float) (bx - cam.x), ey = (float) (by - cam.y), ez = (float) (bz - cam.z);
            float pulse = 0.85f + 0.15f * (float) Math.sin(t * 40f + PH[i]);
            float wk = 0.45f + 0.55f * a;      // wiązka przy gaśnięciu też się zwęża
            beam(vc, m, ax, ay, az, ex, ey, ez, 0.12f * pulse * wk, argb(0.30f * a, COLORS[i]), 1f);
            beam(vc, m, ax, ay, az, ex, ey, ez, 0.035f * pulse * wk, argb(0.95f * a, mix(COLORS[i], 0xFFFFFF, 0.8f)), 0.999f);
            // iskra w miejscu trafienia
            float h = 0.12f * pulse;
            billboard(vc, m, ex, ey, ez, h * 2f, argb(0.25f * a, COLORS[i]), right, up);
            billboard(vc, m, ex, ey, ez, h, argb(0.7f * a, mix(COLORS[i], 0xFFFFFF, 0.7f)), right, up);
        }
    }

    // ---------------- geometria ----------------

    private static int mix(int c1, int c2, float t) {
        t = clamp01(t);
        int r = (int) (((c1 >> 16) & 0xFF) * (1 - t) + ((c2 >> 16) & 0xFF) * t);
        int g = (int) (((c1 >> 8) & 0xFF) * (1 - t) + ((c2 >> 8) & 0xFF) * t);
        int b = (int) ((c1 & 0xFF) * (1 - t) + (c2 & 0xFF) * t);
        return (r << 16) | (g << 8) | b;
    }

    private static int argb(float a, int rgb) {
        return ((int) (clamp01(a) * 255f) << 24) | (rgb & 0xFFFFFF);
    }

    /** Kryształ: podwójna piramida o sześciokątnym przekroju, z prostym cieniowaniem ścian. */
    private static void crystal(VertexConsumer vc, Matrix4f m, float cx, float cy, float cz, float ang,
                                float scale, float s, float ht, float hb, int rgb, float alpha) {
        float r = s * scale, top = ht * scale, bot = hb * scale;
        final float lx = 0.4f, ly = 0.8f, lz = 0.45f;
        float[] ex = new float[7], ez = new float[7];
        for (int j = 0; j <= 6; j++) {
            double a = ang + j * Math.PI / 3.0;
            ex[j] = cx + (float) Math.cos(a) * r;
            ez[j] = cz + (float) Math.sin(a) * r;
        }
        for (int j = 0; j < 6; j++) {
            double am = ang + (j + 0.5) * Math.PI / 3.0;
            float cs = (float) Math.cos(am), sn = (float) Math.sin(am);
            // górna ściana
            float nl = (float) Math.sqrt(top * top + r * r);
            float dTop = (cs * top * lx + r * ly + sn * top * lz) / nl / 1.1f;
            int cTop = faceColor(rgb, dTop);
            tri(vc, m, argb(alpha, cTop), cx, cy + top, cz, ex[j], cy, ez[j], ex[j + 1], cy, ez[j + 1]);
            // dolna ściana
            float nb = (float) Math.sqrt(bot * bot + r * r);
            float dBot = (cs * bot * lx - r * ly + sn * bot * lz) / nb / 1.1f;
            int cBot = faceColor(rgb, dBot);
            tri(vc, m, argb(alpha, cBot), cx, cy - bot, cz, ex[j + 1], cy, ez[j + 1], ex[j], cy, ez[j]);
        }
    }

    private static int faceColor(int rgb, float d) {
        float lit = clamp01(0.5f + 0.6f * d);
        int c = mix(0x000000, rgb, lit);
        if (d > 0.7f) c = mix(c, 0xFFFFFF, (d - 0.7f) * 0.9f);
        return c;
    }

    /** Wiązka: pas zwrócony do kamery między dwoma punktami (współrzędne względem kamery). */
    private static void beam(VertexConsumer vc, Matrix4f m, float ax, float ay, float az,
                             float bx, float by, float bz, float width, int col, float pull) {
        float dx = bx - ax, dy = by - ay, dz = bz - az;
        float mx = (ax + bx) * 0.5f, my = (ay + by) * 0.5f, mz = (az + bz) * 0.5f;
        float sx = dy * mz - dz * my, sy = dz * mx - dx * mz, sz = dx * my - dy * mx;
        float sl = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
        if (sl < 1e-6f) return;
        sx = sx / sl * width;
        sy = sy / sl * width;
        sz = sz / sl * width;
        quad(vc, m, col, (ax - sx) * pull, (ay - sy) * pull, (az - sz) * pull,
                (ax + sx) * pull, (ay + sy) * pull, (az + sz) * pull,
                (bx + sx) * pull, (by + sy) * pull, (bz + sz) * pull,
                (bx - sx) * pull, (by - sy) * pull, (bz - sz) * pull);
    }

    private static void billboard(VertexConsumer vc, Matrix4f m, float x, float y, float z, float h, int col,
                                  Vector3f right, Vector3f up) {
        quad(vc, m, col,
                x - right.x * h - up.x * h, y - right.y * h - up.y * h, z - right.z * h - up.z * h,
                x + right.x * h - up.x * h, y + right.y * h - up.y * h, z + right.z * h - up.z * h,
                x + right.x * h + up.x * h, y + right.y * h + up.y * h, z + right.z * h + up.z * h,
                x - right.x * h + up.x * h, y - right.y * h + up.y * h, z - right.z * h + up.z * h);
    }

    private static void tri(VertexConsumer v, Matrix4f m, int c,
                            float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz) {
        quad(v, m, c, ax, ay, az, bx, by, bz, cx, cy, cz, ax, ay, az);
    }

    /** Quad rysowany z obu stron (nie mamy pewności co do cullingu). */
    private static void quad(VertexConsumer v, Matrix4f m, int c,
                             float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz) {
        v.vertex(m, ax, ay, az).color(c);
        v.vertex(m, bx, by, bz).color(c);
        v.vertex(m, cx, cy, cz).color(c);
        v.vertex(m, dx, dy, dz).color(c);
        v.vertex(m, dx, dy, dz).color(c);
        v.vertex(m, cx, cy, cz).color(c);
        v.vertex(m, bx, by, bz).color(c);
        v.vertex(m, ax, ay, az).color(c);
    }
}
