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
 * "Meteoryty" krążące wokół gracza, na którego patrzysz (i którego możesz uderzyć).
 *
 * Każdy meteoryt to kulista, lekko nierówna skała z rozmytą poświatą. Za nią ciągnie się ciągły szlak (bez przerw,
 * jedna rura łącząca kolejne punkty toru), który stopniowo się zwęża i blednie:
 *   - rdzeń (gorący, jasny, zwęża się do zera),
 *   - otoczka ognia, która opływa skałę i zwęża się za nią,
 *   - trzy cienkie smugi, które zaczynają się z boków skały, skręcają się wokół rdzenia i łączą się z nim za meteorytem,
 *   - iskry odrywające się od szlaku.
 * Środek kostki nigdy nie jest dalej niż 0.5 bloku od hitboxu celu.
 *
 * Orbita: każda skała ma własną powłokę (stała odległość od hitboxu, inna dla każdej), więc tory się nie przecinają.
 * Losowe latanie: kierunek zmienia się losowo, a skały odpychają się od siebie i od cudzych szlaków.
 */
public final class CubeFx {
    private CubeFx() {}

    private static final float MAX_DIST = 0.5f;       // maks. odległość środka od hitboxu
    private static final float MIN_DIST = 0.06f;      // min. odległość (nie wchodzi w model)
    private static final float SAMPLE_DT = 0.02f;     // co ile sekund zapamiętujemy punkt szlaku
    private static final int MAXN = 64;               // maks. liczba pierścieni szlaku
    private static final int SEG = 10, BANDS = 6;     // siatka kuli
    private static final int TUBE = 6;                // boków rury szlaku

    private static final float FADE_IN = 0.35f, FADE_OUT = 0.45f;   // sekundy przyjścia i odejścia aury
    private static final long HIT_HOLD_MS = 1000;                  // tyle aura zostaje po uderzeniu
    private static PlayerEntity shown, hitTarget;
    private static long hitAt, fadeNs;
    private static Object seenWorld;
    private static float fade;                                     // 0 = brak, 1 = w pełni

    private static final Random RNG = new Random();
    private static final List<Cube> cubes = new ArrayList<>();
    private static int targetId = -1;
    private static int seenCount = -1, seenMode = -1;
    private static long lastNs = 0;
    private static final long T0 = System.nanoTime();

    private static final class Sample {
        final double x, y, z;
        final float t;     // sekundy (czas zegara)
        Sample(double x, double y, double z, float t) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.t = t;
        }
    }

    private static final class Ember {
        double x, y, z;
        float vx, vy, vz, life, max, size;
    }

    private static final class Cube {
        // wspólne
        double wx, wy, wz;                       // pozycja w świecie
        final ArrayDeque<Sample> trail = new ArrayDeque<>();
        float sampleAcc;
        final float seed = RNG.nextFloat() * 100f;
        final float[] jit = new float[(BANDS + 1) * SEG];      // nierówność skały
        final Vector3f lastT = new Vector3f(1, 0, 0);          // ostatni kierunek ruchu
        final Vector3f u = new Vector3f(0, 1, 0);              // ramka szlaku (ciągłość między klatkami)
        final List<Ember> embers = new ArrayList<>();
        float emberAcc;

        // orbita
        float shell;
        double theta;
        float omegaSign;
        float tilt, alpha, alphaRate;

        // losowe latanie
        double rx, ry, rz;                       // pozycja względem środka celu
        final Vector3f vel = randomUnit();
        float turnIn;

        Cube() {
            for (int i = 0; i < jit.length; i++) jit[i] = 0.93f + 0.14f * RNG.nextFloat();
        }
    }

    public static void init() {
        WorldRenderEvents.AFTER_ENTITIES.register(CubeFx::render);
    }

    /** Uderzenie gracza: aura zostaje na nim jeszcze przez chwilę, nawet bez patrzenia. */
    public static void noteHit(PlayerEntity p) {
        hitTarget = p;
        hitAt = System.currentTimeMillis();
    }

    private static void hide() {
        reset();
        shown = null;
        hitTarget = null;
        fade = 0f;
        fadeNs = 0;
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
            hide();
            return;
        }
        if (shown != null && seenWorld != mc.world) hide();     // zmiana świata
        seenWorld = mc.world;
        if (hitTarget != null && (hitTarget.isRemoved()
                || System.currentTimeMillis() - hitAt > HIT_HOLD_MS)) hitTarget = null;

        PlayerEntity want = TargetTracker.lookedAt(mc);
        if (want == null) want = hitTarget;
        if (want != null && (want.isSpectator() || want.isRemoved())) want = null;

        long frame = System.nanoTime();
        float step = fadeNs == 0 ? 0f : Math.min(0.05f, (frame - fadeNs) / 1.0e9f);
        fadeNs = frame;
        if (want != null) {
            if (shown == null || shown.getId() != want.getId()) fade = 0f;
            shown = want;
            fade = Math.min(1f, fade + step / FADE_IN);
        } else {
            fade = Math.max(0f, fade - step / FADE_OUT);
            if (fade <= 0f) shown = null;
        }
        if (shown == null) {
            reset();
            return;
        }
        PlayerEntity looked = shown;
        float ease = fade * fade * (3f - 2f * fade);
        float spread = 1f + 0.8f * (1f - ease);          // przylatuje z daleka i odlatuje na zewnątrz
        float grow = 0.4f + 0.6f * ease;
        if (k.cubesStyle != 0) {                    // pozostałe style rysuje CubeStyles
            reset();
            CubeStyles.render(ctx, looked, ease, spread, grow);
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
        float R = Math.max(0.01f, k.cubesSize * 0.01f) * grow;

        for (Cube c : cubes) {
            if (k.cubesMode == 0) stepOrbit(c, dt, speed, hx, hy);
            else stepRandom(c, dt, speed, hx, hy);
            c.wx = cx + c.rx * spread;
            c.wy = cy + c.ry * spread;
            c.wz = cz + c.rz * spread;
        }
        if (k.cubesMode == 1) separate();

        boolean embers = k.cubesSparks && k.cubes3D;
        for (Cube c : cubes) {
            // próbkowanie szlaku i usuwanie starych punktów
            c.sampleAcc += dt;
            if (c.sampleAcc >= SAMPLE_DT) {
                c.sampleAcc = 0f;
                c.trail.addLast(new Sample(c.wx, c.wy, c.wz, clock));
            }
            Iterator<Sample> it = c.trail.iterator();
            while (it.hasNext()) {
                if (clock - it.next().t > trailTime) it.remove();
                else break;      // próbki są posortowane od najstarszej
            }
            updateEmbers(c, dt, speed, R, embers);
        }

        draw(ms, vcp, mc, k, clock, trailTime, R, ease);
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

    private static final double[] NRM = new double[3];
    private static final double[] QP = new double[3];   // najbliższy punkt na powierzchni hitboxu

    /** Odległość od hitboxu (0, gdy punkt jest w środku). Normalna na zewnątrz w nrm, najbliższy punkt w QP. */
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

    private static void stepRandom(Cube c, float dt, float speed, double hx, double hy) {
        double d = distToBox(c.rx, c.ry, c.rz, hx, hy, NRM);
        double nx = NRM[0], ny = NRM[1], nz = NRM[2];

        c.turnIn -= dt;
        if (c.turnIn <= 0f) {
            c.turnIn = 0.35f + RNG.nextFloat() * 0.6f;
            Vector3f t = randomUnit();
            // kierunek głównie wzdłuż powierzchni celu, żeby krążyła, a nie podskakiwała w miejscu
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
            float dot = (float) (c.vel.x * nx + c.vel.y * ny + c.vel.z * nz);
            if ((d > MAX_DIST && dot > 0) || (d < MIN_DIST && dot < 0)) {
                c.vel.sub((float) (nx * dot * 2), (float) (ny * dot * 2), (float) (nz * dot * 2)).normalize();
            }
        }
    }

    /** Losowe latanie: skały odpychają się od siebie i od cudzych szlaków (nie "gonią się"). */
    private static void separate() {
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

    private static void updateEmbers(Cube c, float dt, float speed, float R, boolean enabled) {
        if (!enabled) {
            if (!c.embers.isEmpty()) c.embers.clear();
            return;
        }
        c.emberAcc += dt * 45f * Math.min(2f, speed);
        while (c.emberAcc >= 1f) {
            c.emberAcc -= 1f;
            if (c.embers.size() >= 28) continue;
            Ember e = new Ember();
            float back = RNG.nextFloat() * 0.12f;
            e.x = c.wx - c.lastT.x * back + (RNG.nextFloat() - 0.5f) * R * 1.2f;
            e.y = c.wy - c.lastT.y * back + (RNG.nextFloat() - 0.5f) * R * 1.2f;
            e.z = c.wz - c.lastT.z * back + (RNG.nextFloat() - 0.5f) * R * 1.2f;
            Vector3f r = randomUnit();
            float drift = 0.3f * RNG.nextFloat();
            e.vx = -c.lastT.x * drift + r.x * 0.35f;
            e.vy = -c.lastT.y * drift + r.y * 0.35f + 0.1f;
            e.vz = -c.lastT.z * drift + r.z * 0.35f;
            e.max = e.life = 0.25f + RNG.nextFloat() * 0.35f;
            e.size = 0.004f + RNG.nextFloat() * 0.007f;
            c.embers.add(e);
        }
        float damp = Math.max(0f, 1f - 2.5f * dt);
        for (int i = c.embers.size() - 1; i >= 0; i--) {
            Ember e = c.embers.get(i);
            e.life -= dt;
            if (e.life <= 0f) {
                c.embers.remove(i);
                continue;
            }
            e.x += e.vx * dt;
            e.y += e.vy * dt;
            e.z += e.vz * dt;
            e.vx *= damp;
            e.vy *= damp;
            e.vz *= damp;
        }
    }

    // ---------------- render ----------------

    // paleta bieżącej klatki (rgb bez alfy)
    private static int PAL_BASE, PAL_HOT, PAL_L1, PAL_L2, PAL_DARK;
    private static float BASE_A;

    // scratch: pierścienie szlaku (indeks 0 = głowa, dalej od najświeższej do najstarszej próbki)
    private static final float[] PX = new float[MAXN], PY = new float[MAXN], PZ = new float[MAXN], F = new float[MAXN];
    private static final float[] TX = new float[MAXN], TY = new float[MAXN], TZ = new float[MAXN];
    private static final float[] UX = new float[MAXN], UY = new float[MAXN], UZ = new float[MAXN];
    private static final float[] VX = new float[MAXN], VY = new float[MAXN], VZ = new float[MAXN];
    // scratch: wstęgi
    private static final float[] RX = new float[MAXN], RY = new float[MAXN], RZ = new float[MAXN];
    private static final float[] RW = new float[MAXN];
    private static final int[] RC = new int[MAXN];
    // scratch: pierścień rury
    private static final float[] AX = new float[TUBE], AY = new float[TUBE], AZ = new float[TUBE];
    private static final float[] BX = new float[TUBE], BY = new float[TUBE], BZ = new float[TUBE];
    private static final float[] COS = new float[TUBE], SIN = new float[TUBE];
    // kula
    private static final float[] SPX = new float[(BANDS + 1) * SEG], SPY = new float[(BANDS + 1) * SEG], SPZ = new float[(BANDS + 1) * SEG];
    private static final float[] HX = new float[(BANDS + 1) * SEG], HY = new float[(BANDS + 1) * SEG], HZ = new float[(BANDS + 1) * SEG];
    private static final int[] HC = new int[(BANDS + 1) * SEG];

    static {
        for (int j = 0; j < TUBE; j++) {
            COS[j] = (float) Math.cos(j * 2 * Math.PI / TUBE);
            SIN[j] = (float) Math.sin(j * 2 * Math.PI / TUBE);
        }
        for (int b = 0; b <= BANDS; b++) {
            double lat = Math.PI * b / BANDS;
            for (int s = 0; s < SEG; s++) {
                double lon = 2 * Math.PI * s / SEG;
                SPX[b * SEG + s] = (float) (Math.sin(lat) * Math.cos(lon));
                SPY[b * SEG + s] = (float) Math.cos(lat);
                SPZ[b * SEG + s] = (float) (Math.sin(lat) * Math.sin(lon));
            }
        }
    }

    private static int mix(int c1, int c2, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int r = (int) (((c1 >> 16) & 0xFF) * (1 - t) + ((c2 >> 16) & 0xFF) * t);
        int g = (int) (((c1 >> 8) & 0xFF) * (1 - t) + ((c2 >> 8) & 0xFF) * t);
        int b = (int) ((c1 & 0xFF) * (1 - t) + (c2 & 0xFF) * t);
        return (r << 16) | (g << 8) | b;
    }

    private static int argb(float a, int rgb) {
        int ia = (int) (Math.max(0f, Math.min(1f, a)) * 255f);
        return (ia << 24) | (rgb & 0xFFFFFF);
    }

    private static void draw(MatrixStack ms, VertexConsumerProvider vcp, MinecraftClient mc, ModConfig k,
                             float clock, float trailTime, float R, float visible) {
        Camera camera = mc.gameRenderer.getCamera();
        Vec3d cam = camera.getCameraPos();
        VertexConsumer vc = vcp.getBuffer(RenderLayers.debugQuads());
        Matrix4f m = ms.peek().getPositionMatrix();

        int base = k.cubesColor & 0xFFFFFF;
        BASE_A = (k.cubesColor >>> 24) / 255f * visible;
        PAL_BASE = base;
        PAL_HOT = mix(base, 0xFFFFFF, 0.75f);
        PAL_L1 = mix(base, 0xFFFFFF, 0.45f);
        PAL_L2 = mix(base, 0xFFFFFF, 0.22f);
        PAL_DARK = mix(base, 0x000000, 0.45f);

        Vector3f right = new Vector3f(1, 0, 0).rotate(camera.getRotation());
        Vector3f up = new Vector3f(0, 1, 0).rotate(camera.getRotation());

        for (Cube c : cubes) {
            int n = buildRings(c, clock, trailTime, cam);
            float hx = (float) (c.wx - cam.x), hy = (float) (c.wy - cam.y), hz = (float) (c.wz - cam.z);
            if (k.cubes3D) {
                sphere(vc, m, hx, hy, hz, R, c.jit, TX[0], TY[0], TZ[0], PAL_BASE, 0.3f, BASE_A, true);   // skała
                tube(vc, m, n, 0, R, clock, c);                                                          // rdzeń
                strands(vc, m, n, R, clock, c);                                                          // smugi
                embers(vc, m, c, cam, clock, right, up);                                                 // iskry
                tube(vc, m, n, 1, R, clock, c);                                                          // otoczka ognia
                if (k.cubesSparks) {
                    sphere(vc, m, hx, hy, hz, R * 2.0f, null, 0, 0, 0, PAL_BASE, 0f, BASE_A * 0.10f, false); // poświata
                }
            } else {
                lightTrail(vc, m, n, R);
                float h = R * 1.25f;
                int col = argb(BASE_A, PAL_L2);
                quad(vc, m, col, hx - right.x * h, hy - right.y * h, hz - right.z * h,
                        hx - up.x * h, hy - up.y * h, hz - up.z * h,
                        hx + right.x * h, hy + right.y * h, hz + right.z * h,
                        hx + up.x * h, hy + up.y * h, hz + up.z * h);
            }
        }
    }

    /** Wypełnia scratch: pozycje, tangenty i ramki (parallel transport) pierścieni szlaku. Zwraca liczbę pierścieni. */
    private static int buildRings(Cube c, float clock, float trailTime, Vec3d cam) {
        int n = 1;
        PX[0] = (float) (c.wx - cam.x);
        PY[0] = (float) (c.wy - cam.y);
        PZ[0] = (float) (c.wz - cam.z);
        F[0] = 0f;
        Iterator<Sample> it = c.trail.descendingIterator();
        while (it.hasNext() && n < MAXN) {
            Sample s = it.next();
            PX[n] = (float) (s.x - cam.x);
            PY[n] = (float) (s.y - cam.y);
            PZ[n] = (float) (s.z - cam.z);
            F[n] = Math.max(0f, Math.min(1f, (clock - s.t) / trailTime));
            n++;
        }
        for (int i = 0; i < n; i++) {
            int a = Math.max(i - 1, 0), b = Math.min(i + 1, n - 1);
            float dx = PX[a] - PX[b], dy = PY[a] - PY[b], dz = PZ[a] - PZ[b];
            float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (len > 1e-5f) {
                TX[i] = dx / len;
                TY[i] = dy / len;
                TZ[i] = dz / len;
            } else if (i > 0) {
                TX[i] = TX[i - 1];
                TY[i] = TY[i - 1];
                TZ[i] = TZ[i - 1];
            } else {
                TX[i] = c.lastT.x;
                TY[i] = c.lastT.y;
                TZ[i] = c.lastT.z;
            }
        }
        float ux = c.u.x, uy = c.u.y, uz = c.u.z;
        for (int i = 0; i < n; i++) {
            float d = ux * TX[i] + uy * TY[i] + uz * TZ[i];
            ux -= TX[i] * d;
            uy -= TY[i] * d;
            uz -= TZ[i] * d;
            float l = (float) Math.sqrt(ux * ux + uy * uy + uz * uz);
            if (l < 1e-4f) {
                // zdegenerowana ramka: weź dowolny wektor prostopadły do T (T × oś)
                if (Math.abs(TY[i]) < 0.9f) {
                    ux = -TZ[i];
                    uy = 0f;
                    uz = TX[i];
                } else {
                    ux = 0f;
                    uy = TZ[i];
                    uz = -TY[i];
                }
                l = (float) Math.sqrt(ux * ux + uy * uy + uz * uz);
                if (l < 1e-6f) {
                    ux = 0f;
                    uy = 1f;
                    uz = 0f;
                    l = 1f;
                }
            }
            ux /= l;
            uy /= l;
            uz /= l;
            UX[i] = ux;
            UY[i] = uy;
            UZ[i] = uz;
            VX[i] = TY[i] * uz - TZ[i] * uy;
            VY[i] = TZ[i] * ux - TX[i] * uz;
            VZ[i] = TX[i] * uy - TY[i] * ux;
        }
        c.u.set(UX[0], UY[0], UZ[0]);
        c.lastT.set(TX[0], TY[0], TZ[0]);
        return n;
    }

    // ---- profile szlaku ----

    private static float tubeRadius(int kind, float f, float R, float flick) {
        float inv = Math.max(0f, 1f - f);
        if (kind == 0) return R * 0.95f * (float) Math.pow(inv, 0.85);   // rdzeń zwęża się do zera
        // otoczka: opływa skałę (1.15R), rozszerza się za nią (1.5R), potem się zwęża i łączy z rdzeniem
        float w = f < 0.2f ? (1.15f + 1.75f * f) : 1.5f * (float) Math.pow(Math.max(0f, 1f - (f - 0.2f) / 0.8f), 1.2);
        return R * w * flick;
    }

    private static int tubeColor(int kind, float f) {
        float inv = Math.max(0f, 1f - f);
        if (kind == 0) {
            int rgb = f < 0.55f ? mix(PAL_HOT, PAL_BASE, f / 0.55f) : mix(PAL_BASE, PAL_DARK, (f - 0.55f) / 0.45f);
            return argb(BASE_A * 0.9f * (float) Math.pow(inv, 0.9), rgb);
        }
        return argb(BASE_A * 0.30f * (float) Math.pow(inv, 1.1), mix(PAL_L2, PAL_BASE, f));
    }

    private static void ringPts(int i, float r, float[] ox, float[] oy, float[] oz) {
        for (int j = 0; j < TUBE; j++) {
            float cs = COS[j] * r, sn = SIN[j] * r;
            ox[j] = PX[i] + UX[i] * cs + VX[i] * sn;
            oy[j] = PY[i] + UY[i] * cs + VY[i] * sn;
            oz[j] = PZ[i] + UZ[i] * cs + VZ[i] * sn;
        }
    }

    /** Ciągła rura przez wszystkie pierścienie (bez przerw), zwężająca się ku końcowi. */
    private static void tube(VertexConsumer vc, Matrix4f m, int n, int kind, float R, float clock, Cube c) {
        if (n < 2) return;
        float[] ax = AX, ay = AY, az = AZ, bx = BX, by = BY, bz = BZ;
        float flick = 1f + 0.07f * (float) Math.sin(clock * 37f + c.seed);
        float rA = tubeRadius(kind, F[0], R, flick);
        int cA = tubeColor(kind, F[0]);
        ringPts(0, rA, ax, ay, az);
        for (int i = 1; i < n; i++) {
            float fl = 1f + 0.07f * (float) Math.sin(clock * 37f + c.seed + i * 1.7f);
            float rB = tubeRadius(kind, F[i], R, fl);
            int cB = tubeColor(kind, F[i]);
            ringPts(i, rB, bx, by, bz);
            if ((cA >>> 24) > 1 || (cB >>> 24) > 1) {
                for (int j = 0; j < TUBE; j++) {
                    int j2 = (j + 1) % TUBE;
                    quadC(vc, m,
                            ax[j], ay[j], az[j], cA, ax[j2], ay[j2], az[j2], cA,
                            bx[j2], by[j2], bz[j2], cB, bx[j], by[j], bz[j], cB);
                }
            }
            float[] t;
            t = ax; ax = bx; bx = t;
            t = ay; ay = by; by = t;
            t = az; az = bz; bz = t;
            rA = rB;
            cA = cB;
        }
    }

    /**
     * Trzy cienkie smugi: zaczynają się po bokach skały, skręcają się wokół rdzenia i zbiegają do niego za meteorytem.
     */
    private static void strands(VertexConsumer vc, Matrix4f m, int n, float R, float clock, Cube c) {
        for (int s = 0; s < 3; s++) {
            float phase = s * 2.0944f + clock * 7f + c.seed;
            int cnt = 0;
            for (int i = 0; i < n && cnt < MAXN; i++) {
                float f = F[i];
                if (f >= 0.65f) break;
                float rho = R * 1.3f * (1f - f / 0.6f);
                if (rho < 0f) rho = 0f;
                float ang = phase + f * 6f;
                float cs = (float) Math.cos(ang) * rho, sn = (float) Math.sin(ang) * rho;
                RX[cnt] = PX[i] + UX[i] * cs + VX[i] * sn;
                RY[cnt] = PY[i] + UY[i] * cs + VY[i] * sn;
                RZ[cnt] = PZ[i] + UZ[i] * cs + VZ[i] * sn;
                RW[cnt] = R * 0.24f * (1f - f);
                float fade = 1f - f / 0.65f;
                RC[cnt] = argb(BASE_A * 0.9f * (float) Math.pow(fade, 0.6), mix(PAL_L1, PAL_BASE, f / 0.65f));
                // zapamiętaj indeks pierścienia, żeby policzyć stronę wstęgi względem kamery
                cnt++;
            }
            ribbon(vc, m, cnt);
        }
    }

    /** Lekki wariant: płaska wstęga zwrócona do kamery. */
    private static void lightTrail(VertexConsumer vc, Matrix4f m, int n, float R) {
        int cnt = 0;
        for (int i = 0; i < n && cnt < MAXN; i++) {
            float f = F[i];
            RX[cnt] = PX[i];
            RY[cnt] = PY[i];
            RZ[cnt] = PZ[i];
            RW[cnt] = R * 0.95f * (float) Math.pow(Math.max(0f, 1f - f), 0.85);
            int rgb = f < 0.55f ? mix(PAL_HOT, PAL_BASE, f / 0.55f) : mix(PAL_BASE, PAL_DARK, (f - 0.55f) / 0.45f);
            RC[cnt] = argb(BASE_A * 0.9f * (float) Math.pow(Math.max(0f, 1f - f), 0.9), rgb);
            cnt++;
        }
        ribbon(vc, m, cnt);
    }

    /** Wstęga przez punkty RX/RY/RZ (kamera w (0,0,0)), szerokość RW, kolor RC; strona liczona względem kamery. */
    private static void ribbon(VertexConsumer vc, Matrix4f m, int cnt) {
        if (cnt < 2) return;
        float px = 0, py = 0, pz = 0, qx = 0, qy = 0, qz = 0;   // poprzedni lewy / prawy brzeg
        for (int i = 0; i < cnt; i++) {
            int a = Math.max(i - 1, 0), b = Math.min(i + 1, cnt - 1);
            float tx = RX[a] - RX[b], ty = RY[a] - RY[b], tz = RZ[a] - RZ[b];
            // strona = T × kierunek do kamery (kamera jest w początku układu)
            float sx = ty * RZ[i] - tz * RY[i], sy = tz * RX[i] - tx * RZ[i], sz = tx * RY[i] - ty * RX[i];
            float sl = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
            if (sl > 1e-6f) {
                sx = sx / sl * RW[i];
                sy = sy / sl * RW[i];
                sz = sz / sl * RW[i];
            } else {
                sx = sy = sz = 0f;
            }
            float lx = RX[i] - sx, ly = RY[i] - sy, lz = RZ[i] - sz;
            float rx = RX[i] + sx, ry = RY[i] + sy, rz = RZ[i] + sz;
            if (i > 0 && ((RC[i] >>> 24) > 1 || (RC[i - 1] >>> 24) > 1)) {
                quadC(vc, m, px, py, pz, RC[i - 1], qx, qy, qz, RC[i - 1], rx, ry, rz, RC[i], lx, ly, lz, RC[i]);
            }
            px = lx;
            py = ly;
            pz = lz;
            qx = rx;
            qy = ry;
            qz = rz;
        }
    }

    /** Kula (lekko nierówna skała, z prostym cieniowaniem) albo gładka poświata. */
    private static void sphere(VertexConsumer vc, Matrix4f m, float cx, float cy, float cz, float R, float[] jit,
                               float tx, float ty, float tz, int rgb, float stretch, float alpha, boolean shade) {
        if (alpha <= 0.004f) return;
        // kierunek światła (z góry, trochę z przodu) – daje bryłę, zamiast płaskiej plamy
        final float lx = 0.35f, ly = 0.85f, lz = 0.4f;
        for (int b = 0; b <= BANDS; b++) {
            for (int s = 0; s < SEG; s++) {
                int idx = b * SEG + s;
                float nx = SPX[idx], ny = SPY[idx], nz = SPZ[idx];
                float r = R;
                if (jit != null && b > 0 && b < BANDS) r *= jit[idx];
                float dotT = nx * tx + ny * ty + nz * tz;
                HX[idx] = cx + nx * r + tx * dotT * r * stretch;     // lekko wydłużona wzdłuż ruchu
                HY[idx] = cy + ny * r + ty * dotT * r * stretch;
                HZ[idx] = cz + nz * r + tz * dotT * r * stretch;
                int col = rgb;
                if (shade) {
                    float l = nx * lx + ny * ly + nz * lz;
                    float sh = 0.72f + 0.28f * Math.max(-1f, Math.min(1f, l));
                    // przód skały (kierunek ruchu) jest bardziej rozgrzany
                    int lit = mix(rgb, PAL_L2, Math.max(0f, dotT) * 0.6f);
                    col = mix(0x000000, lit, sh);
                }
                HC[idx] = argb(alpha, col);
            }
        }
        for (int b = 0; b < BANDS; b++) {
            for (int s = 0; s < SEG; s++) {
                int s2 = (s + 1) % SEG;
                int i0 = b * SEG + s, i1 = b * SEG + s2, i2 = (b + 1) * SEG + s2, i3 = (b + 1) * SEG + s;
                quadC(vc, m, HX[i0], HY[i0], HZ[i0], HC[i0], HX[i1], HY[i1], HZ[i1], HC[i1],
                        HX[i2], HY[i2], HZ[i2], HC[i2], HX[i3], HY[i3], HZ[i3], HC[i3]);
            }
        }
    }

    private static void embers(VertexConsumer vc, Matrix4f m, Cube c, Vec3d cam, float clock, Vector3f right, Vector3f up) {
        for (Ember e : c.embers) {
            float k = Math.max(0f, e.life / e.max);       // 1 = świeża, 0 = gaśnie
            float h = e.size * (0.4f + 0.6f * k);
            float x = (float) (e.x - cam.x), y = (float) (e.y - cam.y), z = (float) (e.z - cam.z);
            int col = argb(BASE_A * 0.95f * k, mix(PAL_BASE, PAL_HOT, k));
            quad(vc, m, col, x - right.x * h - up.x * h, y - right.y * h - up.y * h, z - right.z * h - up.z * h,
                    x + right.x * h - up.x * h, y + right.y * h - up.y * h, z + right.z * h - up.z * h,
                    x + right.x * h + up.x * h, y + right.y * h + up.y * h, z + right.z * h + up.z * h,
                    x - right.x * h + up.x * h, y - right.y * h + up.y * h, z - right.z * h + up.z * h);
        }
    }

    // ---- quady (zawsze z obu stron, bo nie mamy pewności co do cullingu) ----

    private static void quad(VertexConsumer v, Matrix4f m, int c,
                             float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz) {
        quadC(v, m, ax, ay, az, c, bx, by, bz, c, cx, cy, cz, c, dx, dy, dz, c);
    }

    private static void quadC(VertexConsumer v, Matrix4f m,
                              float ax, float ay, float az, int ca, float bx, float by, float bz, int cb,
                              float cx, float cy, float cz, int cc, float dx, float dy, float dz, int cd) {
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
