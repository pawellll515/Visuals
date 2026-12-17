package pl.pvphud.render;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import pl.pvphud.ModConfig;
import pl.pvphud.hud.TargetTracker;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * Kostki krążące wokół gracza, na którego patrzysz (i którego możesz uderzyć). Każda zostawia krótki szlak,
 * który blednie. Kostki nigdy nie odlatują dalej niż 0.5 bloku od hitboxu celu.
 *
 * Orbita: każda kostka ma własną powłokę (stała odległość od hitboxu, inna dla każdej), więc tory się nie przecinają
 * i kostki nie wchodzą w swoje szlaki. Losowe latanie: kierunek zmienia się losowo, a kostki odpychają się od siebie
 * i od cudzych szlaków.
 */
public final class CubeFx {
    private CubeFx() {}

    private static final float MAX_DIST = 0.5f;       // maks. odległość środka kostki od hitboxu
    private static final float MIN_DIST = 0.06f;      // min. odległość (kostka nie wchodzi w model)
    private static final float SAMPLE_DT = 0.025f;    // co ile sekund zapamiętujemy punkt szlaku

    private static final Random RNG = new Random();
    private static final List<Cube> cubes = new ArrayList<>();
    private static int targetId = -1;
    private static int seenCount = -1, seenMode = -1;
    private static long lastNs = 0;
    private static final long T0 = System.nanoTime();

    private static final class Sample {
        final double x, y, z;
        final float spin;
        final float t;     // sekundy (czas zegara)
        Sample(double x, double y, double z, float spin, float t) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.spin = spin;
            this.t = t;
        }
    }

    private static final class Spark {
        double x, y, z;
        float vx, vy, vz, age, life;
    }

    private static final class Cube {
        // wspólne
        double wx, wy, wz;                       // pozycja w świecie (po ostatniej aktualizacji)
        final ArrayDeque<Sample> trail = new ArrayDeque<>();
        float sampleAcc;
        final Vector3f spinAxis = randomUnit();
        float spin = RNG.nextFloat() * 6.2832f;   // w orbicie skała ma stałą orientację, w locie losowym się obraca
        final float spinSpeed = 2f + RNG.nextFloat() * 3f;
        final float[] noise = makeNoise();        // nierówności "skały"
        final List<Spark> sparks = new ArrayList<>();
        float sparkAcc;

        // orbita
        float shell;                             // odległość powłoki od hitboxu
        double theta;
        float omegaSign;
        float tilt, alpha, alphaRate;

        // losowe latanie
        double rx, ry, rz;                       // pozycja względem środka celu
        final Vector3f vel = randomUnit();
        float turnIn;
    }

    public static void init() {
        WorldRenderEvents.AFTER_ENTITIES.register(CubeFx::render);
    }

    private static Vector3f randomUnit() {
        float x, y, z, l;
        do {
            x = RNG.nextFloat() * 2f - 1f;
            y = RNG.nextFloat() * 2f - 1f;
            z = RNG.nextFloat() * 2f - 1f;
            l = x * x + y * y + z * z;
        } while (l > 1f || l < 0.01f);
        return new Vector3f(x, y, z).normalize();
    }

    private static void render(WorldRenderContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        ModConfig k = ModConfig.I;
        if (!k.hudEnabled || !k.cubesEnabled || mc.player == null || mc.world == null) {
            reset();
            return;
        }
        PlayerEntity looked = TargetTracker.lookedAt(mc);
        if (looked == null || looked.isSpectator()) {
            reset();     // kursor zjechał z gracza: kostki i szlak znikają od razu
            return;
        }
        MatrixStack ms = ctx.matrices();
        VertexConsumerProvider vcp = ctx.consumers();
        if (ms == null || vcp == null) return;

        int count = Math.max(1, Math.min(3, k.cubesCount));
        if (targetId != looked.getId() || seenCount != count || seenMode != k.cubesMode || cubes.size() != count) {
            spawn(count, k.cubesMode);
            targetId = looked.getId();
            seenCount = count;
            seenMode = k.cubesMode;
            lastNs = 0;
        }

        long now = System.nanoTime();
        float dt = lastNs == 0 ? 0f : Math.min(0.05f, (now - lastNs) / 1.0e9f);
        lastNs = now;
        float clock = (now - T0) / 1.0e9f;

        float td = mc.getRenderTickCounter().getTickProgress(false);
        Vec3d feet = looked.getLerpedPos(td);
        double hx = Math.max(0.1, looked.getWidth() * 0.5);
        double hy = Math.max(0.2, looked.getHeight() * 0.5);
        double cx = feet.x, cy = feet.y + hy, cz = feet.z;     // środek hitboxu

        float speed = Math.max(0.1f, k.cubesSpeed);
        float trailTime = Math.max(0.05f, k.cubesTrail);

        for (Cube c : cubes) {
            if (k.cubesMode == 0) stepOrbit(c, dt, speed, hx, hy);
            else stepRandom(c, dt, speed, hx, hy);
            c.wx = cx + c.rx;
            c.wy = cy + c.ry;
            c.wz = cz + c.rz;
            if (k.cubesMode == 1) c.spin += c.spinSpeed * dt;
        }
        if (k.cubesMode == 1) separate(dt, speed, hx, hy);
        float rockR = Math.max(0.01f, k.cubesSize * 0.01f) * 1.15f;
        for (Cube c : cubes) updateSparks(c, dt, k.cubes3D && k.cubesSparks, rockR);

        // próbkowanie szlaku i usuwanie starych punktów
        for (Cube c : cubes) {
            c.sampleAcc += dt;
            if (c.sampleAcc >= SAMPLE_DT) {
                c.sampleAcc = 0f;
                c.trail.addLast(new Sample(c.wx, c.wy, c.wz, c.spin, clock));
            }
            Iterator<Sample> it = c.trail.iterator();
            while (it.hasNext()) {
                if (clock - it.next().t > trailTime) it.remove();
                else break;      // próbki są posortowane od najstarszej
            }
        }

        draw(ms, vcp, mc, k, clock, trailTime);
    }

    private static void reset() {
        if (!cubes.isEmpty()) cubes.clear();
        targetId = -1;
        seenCount = -1;
        seenMode = -1;
        lastNs = 0;
    }

    private static void spawn(int count, int mode) {
        cubes.clear();
        float baseAz = RNG.nextFloat() * 6.2832f;
        for (int i = 0; i < count; i++) {
            Cube c = new Cube();
            c.shell = 0.5f * (i + 0.5f) / count;     // 1: 0.25, 2: 0.125/0.375, 3: 0.083/0.25/0.417
            c.theta = RNG.nextFloat() * 6.2832f;
            c.omegaSign = RNG.nextBoolean() ? 1f : -1f;
            c.tilt = (float) Math.toRadians(25 + RNG.nextFloat() * 55);
            c.alpha = baseAz + i * (6.2832f / count) + (RNG.nextFloat() - 0.5f) * 0.6f;
            c.alphaRate = (RNG.nextBoolean() ? 1f : -1f) * (0.3f + RNG.nextFloat() * 0.5f);
            c.turnIn = 0.2f + RNG.nextFloat() * 0.5f;
            if (mode == 1) {
                // start: rozrzucone po różnych stronach celu
                float az = baseAz + i * (6.2832f / count);
                double ny = (RNG.nextFloat() - 0.5f) * 1.2;
                double r = Math.sqrt(Math.max(0.0, 1 - ny * ny));
                c.rx = Math.cos(az) * r * 0.4;
                c.ry = ny * 1.0;
                c.rz = Math.sin(az) * r * 0.4;
            }
            cubes.add(c);
        }
    }

    // ---------------- ruch ----------------

    /** Punkt na powłoce w odległości d od hitboxu, w kierunku n od środka (powłoki dla różnych d się nie przecinają). */
    private static void shellPoint(double nx, double ny, double nz, double d, double hx, double hy, double[] out) {
        double qx = Math.max(-hx, Math.min(hx, nx * hx * 2));
        double qy = Math.max(-hy, Math.min(hy, ny * hy * 2));
        double qz = Math.max(-hx, Math.min(hx, nz * hx * 2));
        out[0] = qx + d * nx;
        out[1] = qy + d * ny;
        out[2] = qz + d * nz;
    }

    private static final double[] TMP = new double[3];

    private static void stepOrbit(Cube c, float dt, float speed, double hx, double hy) {
        c.theta += c.omegaSign * 5.0 * speed * dt;
        c.alpha += c.alphaRate * 0.35f * dt;      // orbita powoli się obraca, więc wysokości i tory się zmieniają
        double mx = Math.sin(c.tilt) * Math.cos(c.alpha);
        double my = Math.cos(c.tilt);
        double mz = Math.sin(c.tilt) * Math.sin(c.alpha);
        double ax = -Math.sin(c.alpha), az = Math.cos(c.alpha);          // a ⟂ m, pozioma
        double bx = my * az, by = mz * ax - mx * az, bz = -my * ax;      // b = m × a
        double ct = Math.cos(c.theta), st = Math.sin(c.theta);
        double nx = ct * ax + st * bx, ny = st * by, nz = ct * az + st * bz;
        shellPoint(nx, ny, nz, c.shell, hx, hy, TMP);
        c.rx = TMP[0];
        c.ry = TMP[1];
        c.rz = TMP[2];
    }

    /** Odległość od hitboxu (z poprawką, gdy punkt jest w środku). Zwraca normalną na zewnątrz w nrm. */
    private static double distToBox(double x, double y, double z, double hx, double hy, double[] nrm) {
        double qx = Math.max(-hx, Math.min(hx, x));
        double qy = Math.max(-hy, Math.min(hy, y));
        double qz = Math.max(-hx, Math.min(hx, z));
        double dx = x - qx, dy = y - qy, dz = z - qz;
        double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        QP[0] = qx;
        QP[1] = qy;
        QP[2] = qz;
        if (d > 1e-6) {
            nrm[0] = dx / d;
            nrm[1] = dy / d;
            nrm[2] = dz / d;
            return d;
        }
        // w środku hitboxu: wypchnij przez najbliższą ścianę
        double px = hx - Math.abs(x), py = hy - Math.abs(y), pz = hx - Math.abs(z);
        nrm[0] = nrm[1] = nrm[2] = 0;
        if (px <= py && px <= pz) {
            nrm[0] = x >= 0 ? 1 : -1;
            QP[0] = nrm[0] * hx;
        } else if (py <= pz) {
            nrm[1] = y >= 0 ? 1 : -1;
            QP[1] = nrm[1] * hy;
        } else {
            nrm[2] = z >= 0 ? 1 : -1;
            QP[2] = nrm[2] * hx;
        }
        return 0;
    }

    private static final double[] NRM = new double[3];
    private static final double[] QP = new double[3];   // najbliższy punkt na powierzchni hitboxu

    private static void stepRandom(Cube c, float dt, float speed, double hx, double hy) {
        double d = distToBox(c.rx, c.ry, c.rz, hx, hy, NRM);
        double nx = NRM[0], ny = NRM[1], nz = NRM[2];

        c.turnIn -= dt;
        if (c.turnIn <= 0f) {
            c.turnIn = 0.35f + RNG.nextFloat() * 0.6f;
            Vector3f t = randomUnit();
            // kierunek głównie wzdłuż powierzchni celu, żeby kostka krążyła, a nie podskakiwała w miejscu
            float dot = (float) (t.x * nx + t.y * ny + t.z * nz);
            t.sub((float) (nx * dot * 0.8), (float) (ny * dot * 0.8), (float) (nz * dot * 0.8)).normalize();
            c.vel.lerp(t, 0.7f).normalize();
        }
        // miękkie utrzymywanie w powłoce: przyciąga do ok. 0.25 bloku od hitboxu
        double pull = (d - 0.25) * 6.0 * dt;
        c.vel.sub((float) (nx * pull), (float) (ny * pull), (float) (nz * pull));
        if (c.vel.lengthSquared() < 1e-6f) c.vel.set(randomUnit());
        c.vel.normalize();

        double v = 2.5 * speed * dt;
        c.rx += c.vel.x * v;
        c.ry += c.vel.y * v;
        c.rz += c.vel.z * v;
        clampToShell(c, hx, hy);
    }

    private static void clampToShell(Cube c, double hx, double hy) {
        double d = distToBox(c.rx, c.ry, c.rz, hx, hy, NRM);
        double nx = NRM[0], ny = NRM[1], nz = NRM[2];
        if (d > MAX_DIST || d < MIN_DIST) {
            double target = d > MAX_DIST ? MAX_DIST : MIN_DIST;
            double qx = QP[0], qy = QP[1], qz = QP[2];
            c.rx = qx + nx * target;
            c.ry = qy + ny * target;
            c.rz = qz + nz * target;
            // odbicie prędkości od granicy
            float dot = (float) (c.vel.x * nx + c.vel.y * ny + c.vel.z * nz);
            if ((d > MAX_DIST && dot > 0) || (d < MIN_DIST && dot < 0)) {
                c.vel.sub((float) (nx * dot * 2), (float) (ny * dot * 2), (float) (nz * dot * 2)).normalize();
            }
        }
    }

    /** Losowe latanie: kostki odpychają się od siebie i od cudzych szlaków (nie "gonią się"). */
    private static void separate(float dt, float speed, double hx, double hy) {
        float minSep = 0.28f;
        float trailAvoid = 0.16f;
        for (Cube a : cubes) {
            for (Cube b : cubes) {
                if (a == b) continue;
                double dx = a.wx - b.wx, dy = a.wy - b.wy, dz = a.wz - b.wz;
                double d2 = dx * dx + dy * dy + dz * dz;
                if (d2 < minSep * minSep && d2 > 1e-8) {
                    double d = Math.sqrt(d2);
                    float push = (float) ((minSep - d) / minSep);
                    a.vel.add((float) (dx / d * push * 1.6), (float) (dy / d * push * 1.6), (float) (dz / d * push * 1.6)).normalize();
                }
                for (Sample s : b.trail) {
                    double sx = a.wx - s.x, sy = a.wy - s.y, sz = a.wz - s.z;
                    double e2 = sx * sx + sy * sy + sz * sz;
                    if (e2 < trailAvoid * trailAvoid && e2 > 1e-8) {
                        double e = Math.sqrt(e2);
                        float push = (float) ((trailAvoid - e) / trailAvoid);
                        a.vel.add((float) (sx / e * push * 1.2), (float) (sy / e * push * 1.2), (float) (sz / e * push * 1.2)).normalize();
                    }
                }
            }
        }
    }

    // ---------------- iskry ----------------

    private static void updateSparks(Cube c, float dt, boolean emit, float r) {
        if (emit) {
            c.sparkAcc += dt * 55f;
            while (c.sparkAcc >= 1f && c.sparks.size() < 40) {
                c.sparkAcc -= 1f;
                Spark sp = new Spark();
                Vector3f o = randomUnit();
                sp.x = c.wx + o.x * r * 0.7;
                sp.y = c.wy + o.y * r * 0.7;
                sp.z = c.wz + o.z * r * 0.7;
                Vector3f vv = randomUnit();
                sp.vx = vv.x * 0.35f;
                sp.vy = vv.y * 0.35f + 0.1f;
                sp.vz = vv.z * 0.35f;
                sp.life = 0.25f + RNG.nextFloat() * 0.3f;
                c.sparks.add(sp);
            }
            if (c.sparkAcc > 2f) c.sparkAcc = 0f;
        }
        for (int i = c.sparks.size() - 1; i >= 0; i--) {
            Spark sp = c.sparks.get(i);
            sp.age += dt;
            if (sp.age >= sp.life) {
                c.sparks.remove(i);
                continue;
            }
            sp.x += sp.vx * dt;
            sp.y += sp.vy * dt;
            sp.z += sp.vz * dt;
            sp.vy += 0.5f * dt;     // żar lekko unosi się w górę
        }
    }

    // ---------------- siatka "skały" (icosfera z nierównościami) ----------------

    private static final int NV;
    private static final float[] BV;      // wierzchołki jednostkowe x,y,z
    private static final int[] BF;        // trójkąty (3 indeksy)

    static {
        float t = (1f + (float) Math.sqrt(5.0)) / 2f;
        float[][] v0 = {{-1, t, 0}, {1, t, 0}, {-1, -t, 0}, {1, -t, 0}, {0, -1, t}, {0, 1, t},
                {0, -1, -t}, {0, 1, -t}, {t, 0, -1}, {t, 0, 1}, {-t, 0, -1}, {-t, 0, 1}};
        int[][] f0 = {{0, 11, 5}, {0, 5, 1}, {0, 1, 7}, {0, 7, 10}, {0, 10, 11}, {1, 5, 9}, {5, 11, 4}, {11, 10, 2},
                {10, 7, 6}, {7, 1, 8}, {3, 9, 4}, {3, 4, 2}, {3, 2, 6}, {3, 6, 8}, {3, 8, 9}, {4, 9, 5},
                {2, 4, 11}, {6, 2, 10}, {8, 6, 7}, {9, 8, 1}};
        List<float[]> verts = new ArrayList<>();
        for (float[] v : v0) verts.add(norm3(v[0], v[1], v[2]));
        List<int[]> faces = new ArrayList<>();
        Map<Long, Integer> mid = new HashMap<>();
        for (int[] f : f0) {
            int a = mid(verts, mid, f[0], f[1]), b = mid(verts, mid, f[1], f[2]), c = mid(verts, mid, f[2], f[0]);
            faces.add(new int[]{f[0], a, c});
            faces.add(new int[]{f[1], b, a});
            faces.add(new int[]{f[2], c, b});
            faces.add(new int[]{a, b, c});
        }
        NV = verts.size();
        BV = new float[NV * 3];
        for (int i = 0; i < NV; i++) {
            BV[i * 3] = verts.get(i)[0];
            BV[i * 3 + 1] = verts.get(i)[1];
            BV[i * 3 + 2] = verts.get(i)[2];
        }
        BF = new int[faces.size() * 3];
        for (int i = 0; i < faces.size(); i++) {
            BF[i * 3] = faces.get(i)[0];
            BF[i * 3 + 1] = faces.get(i)[1];
            BF[i * 3 + 2] = faces.get(i)[2];
        }
    }

    private static float[] norm3(float x, float y, float z) {
        float l = (float) Math.sqrt(x * x + y * y + z * z);
        return new float[]{x / l, y / l, z / l};
    }

    private static int mid(List<float[]> verts, Map<Long, Integer> cache, int a, int b) {
        long key = ((long) Math.min(a, b) << 32) | Math.max(a, b);
        Integer ex = cache.get(key);
        if (ex != null) return ex;
        float[] p = verts.get(a), q = verts.get(b);
        verts.add(norm3(p[0] + q[0], p[1] + q[1], p[2] + q[2]));
        cache.put(key, verts.size() - 1);
        return verts.size() - 1;
    }

    private static float[] makeNoise() {
        float[] n = new float[NV];
        for (int i = 0; i < NV; i++) n[i] = 0.84f + RNG.nextFloat() * 0.3f;
        return n;
    }

    // ---------------- render ----------------

    private static final int MAXP = 96;
    private static final float[] PX = new float[MAXP], PY = new float[MAXP], PZ = new float[MAXP], PF = new float[MAXP];
    private static final float[] DX = new float[MAXP], DY = new float[MAXP], DZ = new float[MAXP];
    private static final float[] CX = new float[MAXP], CY = new float[MAXP], CZ = new float[MAXP];
    private static final float[] WX = new float[MAXP], WY = new float[MAXP], WZ = new float[MAXP];
    private static final int[] CC = new int[MAXP];
    private static final float[] RVX = new float[256], RVY = new float[256], RVZ = new float[256];
    private static final Vector3f CAM_R = new Vector3f(), CAM_U = new Vector3f();
    private static final float LX = 0.35f, LY = 0.85f, LZ = 0.40f;   // kierunek "światła" do cieniowania skały

    private static void draw(MatrixStack ms, VertexConsumerProvider vcp, MinecraftClient mc, ModConfig k,
                             float clock, float trailTime) {
        Camera camera = mc.gameRenderer.getCamera();
        Vec3d cam = camera.getCameraPos();
        VertexConsumer vc = vcp.getBuffer(RenderLayers.debugQuads());
        Matrix4f m = ms.peek().getPositionMatrix();

        int base = k.cubesColor & 0xFFFFFF;
        float baseA = (k.cubesColor >>> 24) / 255f;
        int light = mix(base, 0xFFFFFF, 0.55f);          // "rozgrzana" jasna część przy kostce
        float s0 = Math.max(0.01f, k.cubesSize * 0.01f);
        float rock = s0 * 1.15f;

        CAM_R.set(1, 0, 0).rotate(camera.getRotation());
        CAM_U.set(0, 1, 0).rotate(camera.getRotation());

        int idx = 0;
        for (Cube c : cubes) {
            idx++;
            float flick = 0.93f + 0.07f * (float) Math.sin(clock * 27f + idx * 2.1f);

            // punkty szlaku (od najstarszego do głowy), względem kamery
            int n = 0;
            for (Sample sm : c.trail) {
                if (n >= MAXP - 1) break;
                PX[n] = (float) (sm.x - cam.x);
                PY[n] = (float) (sm.y - cam.y);
                PZ[n] = (float) (sm.z - cam.z);
                PF[n] = Math.min(1f, Math.max(0f, (clock - sm.t) / trailTime));
                n++;
            }
            float hx = (float) (c.wx - cam.x), hy = (float) (c.wy - cam.y), hz = (float) (c.wz - cam.z);
            PX[n] = hx;
            PY[n] = hy;
            PZ[n] = hz;
            PF[n] = 0f;
            n++;

            if (n >= 2) {
                // kierunki ruchu w punktach szlaku
                float lx = CAM_R.x, ly = CAM_R.y, lz = CAM_R.z;
                for (int i = 0; i < n; i++) {
                    int a = Math.max(0, i - 1), b = Math.min(n - 1, i + 1);
                    float dx = PX[b] - PX[a], dy = PY[b] - PY[a], dz = PZ[b] - PZ[a];
                    float l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                    if (l > 1e-5f) {
                        lx = dx / l;
                        ly = dy / l;
                        lz = dz / l;
                    }
                    DX[i] = lx;
                    DY[i] = ly;
                    DZ[i] = lz;
                }
                // 1) szeroka, delikatna poświata wokół całego szlaku
                strip(vc, m, n, clock, rock * 1.7f, 1.2f, 0.28f, 1.3f, 0f, -1, 0f, light, base, baseA);
                if (k.cubes3D) {
                    // 2) cienkie pasma, które na początku okrążają kostkę, a za nią zbiegają się w jeden szlak
                    for (int sIdx = 0; sIdx < 3; sIdx++) {
                        strip(vc, m, n, clock, rock * 0.2f, 0.7f, 0.6f, 1.1f, rock * 1.5f, sIdx,
                                sIdx * 2.0944f, light, base, baseA);
                    }
                }
                // 3) jasny rdzeń szlaku
                strip(vc, m, n, clock, rock * 0.55f, 0.9f, 0.9f, 1.1f, 0f, -1, 0f, light, base, baseA);
            }

            // iskry
            if (k.cubes3D && k.cubesSparks) {
                for (Spark sp : c.sparks) {
                    float t = sp.age / sp.life;
                    float sz = rock * 0.3f * (1f - t) + 0.002f;
                    int col = argb(baseA * (1f - t), mix(light, base, t));
                    float x = (float) (sp.x - cam.x), y = (float) (sp.y - cam.y), z = (float) (sp.z - cam.z);
                    float rx = CAM_R.x * sz, ry = CAM_R.y * sz, rz = CAM_R.z * sz;
                    float ux = CAM_U.x * sz, uy = CAM_U.y * sz, uz = CAM_U.z * sz;
                    quad(vc, m, col, col, col, col,
                            x - rx - ux, y - ry - uy, z - rz - uz, x + rx - ux, y + ry - uy, z + rz - uz,
                            x + rx + ux, y + ry + uy, z + rz + uz, x - rx + ux, y - ry + uy, z - rz + uz);
                }
            }

            // głowa
            if (k.cubes3D) {
                rock(vc, m, c, hx, hy, hz, rock, mix(base, 0xFFFFFF, 0.35f), baseA, flick);
            } else {
                disc(vc, m, hx, hy, hz, rock * 1.2f, argb(baseA, light), argb(baseA * 0.9f, base));
            }
            // poświata za głową (lekko dalej od kamery, żeby nie przecinała skały)
            float hl = (float) Math.sqrt(hx * hx + hy * hy + hz * hz);
            if (hl > 1e-4f) {
                float sh = rock * 1.2f / hl;
                float gx = hx + hx * sh, gy = hy + hy * sh, gz = hz + hz * sh;
                disc(vc, m, gx, gy, gz, rock * 2.6f * flick, argb(baseA * 0.35f, light), argb(0f, base));
                disc(vc, m, gx, gy, gz, rock * 1.7f * flick, argb(baseA * 0.35f, light), argb(0f, base));
            }
        }
    }

    // ---- kolory ----

    private static int mix(int c0, int c1, float t) {
        int r = (int) (((c0 >> 16) & 0xFF) * (1f - t) + ((c1 >> 16) & 0xFF) * t);
        int g = (int) (((c0 >> 8) & 0xFF) * (1f - t) + ((c1 >> 8) & 0xFF) * t);
        int b = (int) ((c0 & 0xFF) * (1f - t) + (c1 & 0xFF) * t);
        return (r << 16) | (g << 8) | b;
    }

    private static int argb(float a, int rgb) {
        int ai = (int) (Math.max(0f, Math.min(1f, a)) * 255f);
        return (ai << 24) | (rgb & 0xFFFFFF);
    }

    /** Jasny przy kostce, potem kolor bazowy, na końcu ciemniejszy żar. */
    private static int tint(int light, int base, float f) {
        int dark = (((base >> 16) & 0xFF) / 2 << 16) | (((base >> 8) & 0xFF) / 2 << 8) | ((base & 0xFF) / 2);
        return f < 0.5f ? mix(light, base, f * 2f) : mix(base, dark, (f - 0.5f) * 2f);
    }

    private static float smooth(float t) {
        return t * t * (3f - 2f * t);
    }

    // ---- wstęga szlaku (zawsze zwrócona do kamery, ciągła, bez przerw, zwężająca się) ----

    private static void strip(VertexConsumer v, Matrix4f m, int n, float clock,
                              float w0, float wPow, float aMul, float aPow, float radius0, int strand, float phase,
                              int light, int base, float baseA) {
        for (int i = 0; i < n; i++) {
            float f = PF[i];
            float inv = Math.max(0f, 1f - f);
            float w = w0 * (float) Math.pow(inv, wPow);
            float a = baseA * aMul * (float) Math.pow(inv, aPow);
            float cx = PX[i], cy = PY[i], cz = PZ[i];
            float dx = DX[i], dy = DY[i], dz = DZ[i];
            if (strand >= 0) {
                float rr = radius0 * (1f - smooth(Math.min(1f, f / 0.85f)));   // do ~85% długości zbiega się do osi
                float ang = phase + f * 4f + clock * 7f;
                float rx = 0f, ry = 1f, rz = 0f;
                if (Math.abs(dy) > 0.95f) {
                    rx = 1f;
                    ry = 0f;
                }
                float e1x = dy * rz - dz * ry, e1y = dz * rx - dx * rz, e1z = dx * ry - dy * rx;
                float e1l = (float) Math.sqrt(e1x * e1x + e1y * e1y + e1z * e1z);
                if (e1l > 1e-5f) {
                    e1x /= e1l;
                    e1y /= e1l;
                    e1z /= e1l;
                }
                float e2x = dy * e1z - dz * e1y, e2y = dz * e1x - dx * e1z, e2z = dx * e1y - dy * e1x;
                float cs = (float) Math.cos(ang) * rr, sn = (float) Math.sin(ang) * rr;
                cx += e1x * cs + e2x * sn;
                cy += e1y * cs + e2y * sn;
                cz += e1z * cs + e2z * sn;
            }
            // wektor szerokości: prostopadły do kierunku ruchu i do kierunku patrzenia
            float vx = PX[i], vy = PY[i], vz = PZ[i];
            float wx = dy * vz - dz * vy, wy = dz * vx - dx * vz, wz = dx * vy - dy * vx;
            float wl = (float) Math.sqrt(wx * wx + wy * wy + wz * wz);
            if (wl > 1e-5f) {
                wx /= wl;
                wy /= wl;
                wz /= wl;
            } else {
                wx = CAM_R.x;
                wy = CAM_R.y;
                wz = CAM_R.z;
            }
            CX[i] = cx;
            CY[i] = cy;
            CZ[i] = cz;
            WX[i] = wx * w;
            WY[i] = wy * w;
            WZ[i] = wz * w;
            CC[i] = argb(a, tint(light, base, f));
        }
        for (int i = 0; i < n - 1; i++) {
            int j = i + 1;
            if ((CC[i] >>> 24) == 0 && (CC[j] >>> 24) == 0) continue;
            quad(v, m, CC[i], CC[i], CC[j], CC[j],
                    CX[i] - WX[i], CY[i] - WY[i], CZ[i] - WZ[i],
                    CX[i] + WX[i], CY[i] + WY[i], CZ[i] + WZ[i],
                    CX[j] + WX[j], CY[j] + WY[j], CZ[j] + WZ[j],
                    CX[j] - WX[j], CY[j] - WY[j], CZ[j] - WZ[j]);
        }
    }

    // ---- głowa: nierówna, kulista "skała" z cieniowaniem ----

    private static void rock(VertexConsumer v, Matrix4f m, Cube c, float x, float y, float z, float r,
                             int rgb, float alpha, float flick) {
        float cs = (float) Math.cos(c.spin), sn = (float) Math.sin(c.spin);
        float kx = c.spinAxis.x, ky = c.spinAxis.y, kz = c.spinAxis.z;
        for (int i = 0; i < NV; i++) {
            float rad = r * c.noise[i];
            float vx = BV[i * 3] * rad, vy = BV[i * 3 + 1] * rad, vz = BV[i * 3 + 2] * rad;
            float dot = kx * vx + ky * vy + kz * vz;
            float cx = ky * vz - kz * vy, cy = kz * vx - kx * vz, cz = kx * vy - ky * vx;
            RVX[i] = vx * cs + cx * sn + kx * dot * (1 - cs);
            RVY[i] = vy * cs + cy * sn + ky * dot * (1 - cs);
            RVZ[i] = vz * cs + cz * sn + kz * dot * (1 - cs);
        }
        int rr = (rgb >> 16) & 0xFF, gg = (rgb >> 8) & 0xFF, bb = rgb & 0xFF;
        for (int f = 0; f < BF.length; f += 3) {
            int a = BF[f], b = BF[f + 1], d = BF[f + 2];
            float e1x = RVX[b] - RVX[a], e1y = RVY[b] - RVY[a], e1z = RVZ[b] - RVZ[a];
            float e2x = RVX[d] - RVX[a], e2y = RVY[d] - RVY[a], e2z = RVZ[d] - RVZ[a];
            float nx = e1y * e2z - e1z * e2y, ny = e1z * e2x - e1x * e2z, nz = e1x * e2y - e1y * e2x;
            float gx = RVX[a] + RVX[b] + RVX[d], gy = RVY[a] + RVY[b] + RVY[d], gz = RVZ[a] + RVZ[b] + RVZ[d];
            if (nx * gx + ny * gy + nz * gz < 0f) {
                nx = -nx;
                ny = -ny;
                nz = -nz;
            }
            float nl = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            float lit = nl > 1e-8f ? Math.max(0f, (nx * LX + ny * LY + nz * LZ) / nl) : 0f;
            float shade = (0.5f + 0.5f * lit) * flick;
            int col = argb(alpha, (Math.min(255, (int) (rr * shade)) << 16)
                    | (Math.min(255, (int) (gg * shade)) << 8) | Math.min(255, (int) (bb * shade)));
            quad(v, m, col, col, col, col,
                    x + RVX[a], y + RVY[a], z + RVZ[a], x + RVX[b], y + RVY[b], z + RVZ[b],
                    x + RVX[d], y + RVY[d], z + RVZ[d], x + RVX[d], y + RVY[d], z + RVZ[d]);
        }
    }

    /** Koło zwrócone do kamery: środek i brzeg mogą mieć różny kolor/alfę (miękka poświata). */
    private static void disc(VertexConsumer v, Matrix4f m, float x, float y, float z, float r, int centerCol, int rimCol) {
        float[] px = new float[13], py = new float[13], pz = new float[13];
        for (int i = 0; i < 12; i++) {
            float a = i * 0.5236f;
            float cs = (float) Math.cos(a) * r, sn = (float) Math.sin(a) * r;
            px[i] = x + CAM_R.x * cs + CAM_U.x * sn;
            py[i] = y + CAM_R.y * cs + CAM_U.y * sn;
            pz[i] = z + CAM_R.z * cs + CAM_U.z * sn;
        }
        px[12] = px[0];
        py[12] = py[0];
        pz[12] = pz[0];
        for (int i = 0; i < 12; i += 2) {
            quad(v, m, centerCol, rimCol, rimCol, rimCol,
                    x, y, z, px[i], py[i], pz[i], px[i + 1], py[i + 1], pz[i + 1], px[i + 2], py[i + 2], pz[i + 2]);
        }
    }

    /** Quad rysowany z obu stron (bez tego znika przy włączonym culling); każdy wierzchołek ma własny kolor. */
    private static void quad(VertexConsumer v, Matrix4f m, int ca, int cb, int cc, int cd,
                             float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz) {
        v.vertex(m, ax, ay, az).color(ca);
        v.vertex(m, bx, by, bz).color(cb);
        v.vertex(m, cx, cy, cz).color(cc);
        v.vertex(m, dx, dy, dz).color(cd);
        v.vertex(m, dx, dy, dz).color(cd);
        v.vertex(m, cx, cy, cz).color(cc);
        v.vertex(m, bx, by, bz).color(cb);
        v.vertex(m, ax, ay, az).color(ca);
    }
}
