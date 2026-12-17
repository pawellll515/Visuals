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

    private static final class Cube {
        // wspólne
        double wx, wy, wz;                       // pozycja w świecie (po ostatniej aktualizacji)
        final ArrayDeque<Sample> trail = new ArrayDeque<>();
        float sampleAcc;
        final Vector3f spinAxis = randomUnit();
        float spin;
        final float spinSpeed = 3f + RNG.nextFloat() * 4f;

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
            c.spin += c.spinSpeed * dt;
        }
        if (k.cubesMode == 1) separate(dt, speed, hx, hy);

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

    // ---------------- render ----------------

    private static void draw(MatrixStack ms, VertexConsumerProvider vcp, MinecraftClient mc, ModConfig k,
                             float clock, float trailTime) {
        Camera camera = mc.gameRenderer.getCamera();
        Vec3d cam = camera.getCameraPos();
        VertexConsumer vc = vcp.getBuffer(RenderLayers.debugQuads());
        Matrix4f m = ms.peek().getPositionMatrix();

        int base = k.cubesColor;
        float baseA = (base >>> 24) / 255f;
        int br = (base >> 16) & 0xFF, bg = (base >> 8) & 0xFF, bb = base & 0xFF;
        // jasna "głowa" przy kostce: kolor rozjaśniony w stronę bieli
        int hr = br + (255 - br) * 55 / 100, hg = bg + (255 - bg) * 55 / 100, hb = bb + (255 - bb) * 55 / 100;
        float s0 = Math.max(0.01f, k.cubesSize * 0.01f);

        Vector3f right = new Vector3f(1, 0, 0).rotate(camera.getRotation());
        Vector3f up = new Vector3f(0, 1, 0).rotate(camera.getRotation());

        for (Cube c : cubes) {
            // od najstarszej próbki do głowy
            for (Sample s : c.trail) {
                float f = Math.min(1f, Math.max(0f, (clock - s.t) / trailTime));    // 0 = świeża, 1 = zaraz zniknie
                emit(vc, m, k.cubes3D, cam, s.x, s.y, s.z, s0 * (1f - 0.6f * f), c, s.spin, f,
                        br, bg, bb, hr, hg, hb, baseA, right, up);
            }
            emit(vc, m, k.cubes3D, cam, c.wx, c.wy, c.wz, s0, c, c.spin, 0f,
                    br, bg, bb, hr, hg, hb, baseA, right, up);
        }
    }

    private static void emit(VertexConsumer vc, Matrix4f m, boolean three, Vec3d cam,
                             double wx, double wy, double wz, float s, Cube c, float spin, float f,
                             int br, int bg, int bb, int hr, int hg, int hb, float baseA,
                             Vector3f right, Vector3f up) {
        float a = baseA * (float) Math.pow(1f - f, 1.3);
        if (a <= 0.01f) return;
        int r = (int) (hr + (br - hr) * f), g = (int) (hg + (bg - hg) * f), b = (int) (hb + (bb - hb) * f);
        int col = ((int) (a * 255f) << 24) | (r << 16) | (g << 8) | b;
        float x = (float) (wx - cam.x), y = (float) (wy - cam.y), z = (float) (wz - cam.z);

        if (!three) {
            // płaski kwadrat zwrócony do kamery, obracany w jej płaszczyźnie
            float cs = (float) Math.cos(spin), sn = (float) Math.sin(spin);
            float ux = (right.x * cs + up.x * sn) * s, uy = (right.y * cs + up.y * sn) * s, uz = (right.z * cs + up.z * sn) * s;
            float vx = (-right.x * sn + up.x * cs) * s, vy = (-right.y * sn + up.y * cs) * s, vz = (-right.z * sn + up.z * cs) * s;
            quad(vc, m, col, x - ux - vx, y - uy - vy, z - uz - vz, x + ux - vx, y + uy - vy, z + uz - vz,
                    x + ux + vx, y + uy + vy, z + uz + vz, x - ux + vx, y - uy + vy, z - uz + vz);
            return;
        }

        // sześcian obrócony wokół osi kostki (wzór Rodriguesa)
        float cs = (float) Math.cos(spin), sn = (float) Math.sin(spin);
        float kx = c.spinAxis.x, ky = c.spinAxis.y, kz = c.spinAxis.z;
        float[] px = CORNER_X, py = CORNER_Y, pz = CORNER_Z;
        for (int i = 0; i < 8; i++) {
            float vx = ((i & 1) != 0 ? s : -s), vy = ((i & 2) != 0 ? s : -s), vz = ((i & 4) != 0 ? s : -s);
            float dot = kx * vx + ky * vy + kz * vz;
            float cx = ky * vz - kz * vy, cy = kz * vx - kx * vz, cz = kx * vy - ky * vx;
            px[i] = x + vx * cs + cx * sn + kx * dot * (1 - cs);
            py[i] = y + vy * cs + cy * sn + ky * dot * (1 - cs);
            pz[i] = z + vz * cs + cz * sn + kz * dot * (1 - cs);
        }
        for (int[] q : FACES) {
            quad(vc, m, col, px[q[0]], py[q[0]], pz[q[0]], px[q[1]], py[q[1]], pz[q[1]],
                    px[q[2]], py[q[2]], pz[q[2]], px[q[3]], py[q[3]], pz[q[3]]);
        }
    }

    private static final float[] CORNER_X = new float[8], CORNER_Y = new float[8], CORNER_Z = new float[8];
    private static final int[][] FACES = {
            {0, 1, 3, 2}, {4, 6, 7, 5}, {0, 2, 6, 4}, {1, 5, 7, 3}, {0, 4, 5, 1}, {2, 3, 7, 6}};

    /** Quad rysowany z obu stron (bez tego znika przy włączonym culling). */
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
