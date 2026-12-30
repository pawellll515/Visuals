package pl.pvphud.render;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;
import pl.pvphud.ModConfig;

import static pl.pvphud.render.KillMesh.*;

/**
 * Style "kostek" wokół celu (poza meteorytem, który jest w CubeFx). Ruch każdego stylu zależy tylko od czasu,
 * więc szlaki liczymy wprost z przeszłych pozycji (bez przerw, niezależnie od FPS).
 * Układ: (0, 0, 0) = stopy celu, osie jak w świecie.
 */
public final class CubeStyles {
    private CubeStyles() {}

    /** Id stylu = indeks w tej tablicy (zapisywany w konfiguracji jako cubesStyle). */
    public static final String[] IDS = {"meteor", "orbit", "magic", "ice", "lightning", "shuriken", "butterfly", "spirit"};
    public static final String[] NAMES = {"Meteoryt", "Orbita", "Magiczna kula", "Kryształy lodu",
            "Piorun kulisty", "Shurikeny", "Motyle", "Duszki"};

    private static final KillMesh M = new KillMesh();
    private static final long T0 = System.nanoTime();

    private static int count, color, light, dark;
    private static float alpha, size, trail, speed, hw, height;
    private static boolean sparks;
    private static float camX, camY, camZ;              // kamera w układzie celu

    static void render(WorldRenderContext ctx, PlayerEntity target, float visible, float spread, float grow) {
        MatrixStack ms = ctx.matrices();
        VertexConsumerProvider vcp = ctx.consumers();
        if (ms == null || vcp == null) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        Vec3d feet = target.getLerpedPos(mc.getRenderTickCounter().getTickProgress(false));
        draw(feet, target.getWidth() * 0.5f, target.getHeight(), ModConfig.I.cubesStyle, (System.nanoTime() - T0) / 1.0e9f,
                visible, spread, grow);
        M.flush(vcp.getBuffer(RenderLayers.debugQuads()), ms.peek().getPositionMatrix());
    }

    private static void draw(Vec3d feet, float halfWidth, float bodyHeight, int style, float clock,
                             float visible, float spread, float grow) {
        ModConfig k = ModConfig.I;
        M.baseX = feet.x;
        M.baseY = feet.y;
        M.baseZ = feet.z;
        M.sx = spread;
        M.sz = 0f;
        M.ax = 0f;
        M.az = spread;
        M.begin();
        Vec3d cam = MinecraftClient.getInstance().gameRenderer.getCamera().getCameraPos();
        camX = (float) (cam.x - feet.x) / spread;
        camY = (float) (cam.y - feet.y);
        camZ = (float) (cam.z - feet.z) / spread;

        count = Math.max(1, Math.min(3, k.cubesCount));
        color = k.cubesColor & 0xFFFFFF;
        light = mix(color, 0xFFFFFF, 0.65f);
        dark = mix(color, 0x000000, 0.45f);
        alpha = (k.cubesColor >>> 24) / 255f * visible;
        size = Math.max(0.01f, k.cubesSize * 0.01f) * grow;
        trail = Math.max(0.05f, k.cubesTrail);
        speed = Math.max(0.1f, k.cubesSpeed);
        sparks = k.cubesSparks;
        hw = Math.max(0.1f, halfWidth);
        height = Math.max(0.4f, bodyHeight);

        switch (style) {
            case 1 -> orbit(clock);
            case 2 -> magic(clock);
            case 3 -> ice(clock);
            case 4 -> lightning(clock);
            case 5 -> shurikens(clock);
            case 6 -> butterflies(clock);
            default -> spirits(clock);
        }
    }

    // ---------------- ruch wspólny ----------------

    /** Środek pasa wysokości obiektu i: pasy się nie nakładają, więc obiekty się nie zderzają. */
    private static float band(int i) {
        return height * (i + 0.5f) / count;
    }

    /**
     * Swobodne latanie (nie orbita): zmienne tempo, zawracanie, falowanie odległości i wysokości. Zawsze poza modelem
     * i nie dalej niż ok. 0.5 bloku od hitboxu.
     */
    private static float[] wander(int i, float t) {
        float s = i * 2.4f;
        float ang = i * 6.2832f / count + 1.1f * t + 1.7f * (float) Math.sin(0.93f * t + s) + 0.8f * (float) Math.sin(2.1f * t + s * 3f);
        float rad = hw + 0.27f + 0.13f * (float) Math.sin(1.7f * t + s * 2f);
        float amp = height / count * 0.36f;
        float y = band(i) + amp * (float) Math.sin(2.3f * t + s) * (float) Math.cos(0.7f * t + s * 0.5f);
        return new float[]{(float) Math.cos(ang) * rad, y, (float) Math.sin(ang) * rad};
    }

    // ---------------- 1: orbita ----------------

    private static float[] circle(int i, float ang) {
        float y = count == 1 ? height * 0.55f : height * (0.18f + 0.66f * i / (count - 1));
        float r = hw + 0.36f;
        float tilt = (i % 2 == 0 ? 0.28f : -0.28f);
        float axis = i * 2.1f;                              // każdy tor przechylony w inną stronę
        return new float[]{(float) Math.cos(ang) * r, y + (float) (Math.sin(ang - axis) * r * tilt), (float) Math.sin(ang) * r};
    }

    private static void orbit(float clock) {
        for (int i = 0; i < count; i++) {
            float dir = i % 2 == 0 ? 1f : -1f;
            float head = dir * clock * speed * (2.6f + 0.35f * i) + i * 2.2f;
            // idealny, pełny okrąg toru
            final int seg = 72;
            float[][] ring = new float[seg + 1][];
            for (int j = 0; j <= seg; j++) ring[j] = circle(i, j * 6.2832f / seg);
            for (int j = 0; j < seg; j++) segment(ring[j], ring[j + 1], 0.0065f, 0.0065f, light, 0.55f * alpha, 0.55f * alpha);
            // jaśniejszy fragment toru za kamieniem
            float len = Math.min(5.5f, trail * 7f);
            float[][] tail = new float[24][];
            for (int j = 0; j < 24; j++) tail[j] = circle(i, head - dir * len * j / 23f);
            ribbon(tail, size * 0.75f, light, color, 0.85f * alpha);
            float[] p = circle(i, head);
            rock(p, size * 1.45f, clock * 3f + i, mix(color, 0x6E6A66, 0.55f));
            if (sparks) M.orb(p[0], p[1], p[2], size * 3f, color, 0.16f * alpha);
        }
    }

    // ---------------- 2: magiczna kula ----------------

    private static void magic(float clock) {
        for (int i = 0; i < count; i++) {
            float t = clock * speed + i * 11f;
            float[] p = wander(i, t);
            float[][] path = new float[28][];
            for (int j = 0; j < 28; j++) path[j] = wander(i, t - trail * 1.3f * j / 27f);
            ribbon(path, size * 1.2f, light, color, 0.7f * alpha);
            float pulse = 1f + 0.14f * (float) Math.sin(clock * 9f + i);
            M.orb(p[0], p[1], p[2], size * 3.6f * pulse, color, 0.13f * alpha);
            M.orb(p[0], p[1], p[2], size * 2.0f * pulse, color, 0.4f * alpha);
            M.orb(p[0], p[1], p[2], size * 1.05f, light, 0.95f * alpha);
            M.orb(p[0], p[1], p[2], size * 0.55f, 0xFFFFFF, alpha);
            // runy krążące wokół kuli i sypiące się gwiazdki
            for (int j = 0; j < 3; j++) {
                double a = clock * 6f + j * 2.094;
                M.puff(p[0] + (float) Math.cos(a) * size * 2.4f, p[1] + (float) Math.sin(a * 0.7 + j) * size * 1.6f,
                        p[2] + (float) Math.sin(a) * size * 2.4f, size * 0.22f, 0xFFFFFF, 0.9f * alpha);
            }
            if (!sparks) continue;
            for (int j = 0; j < 14; j++) {
                float age = (clock * 1.8f + j * 0.618f) % 1f;
                float[] q = wander(i, t - age * 0.6f);
                star(q[0] + size * 2f * (float) Math.sin(j * 2.3f), q[1] - 0.18f * age, q[2] + size * 2f * (float) Math.cos(j * 1.9f),
                        size * 0.8f * (1f - age), light, alpha * (1f - age));
            }
        }
    }

    // ---------------- 3: kryształy lodu ----------------

    private static float[] iceAt(int i, float t) {
        float ang = i * 6.2832f / count + t * 0.9f + 0.5f * (float) Math.sin(t * 0.8f + i);
        float rad = hw + 0.3f + 0.08f * (float) Math.sin(t * 1.4f + i * 2f);
        return new float[]{(float) Math.cos(ang) * rad, band(i) + height / count * 0.22f * (float) Math.sin(t * 1.9f + i * 2f),
                (float) Math.sin(ang) * rad};
    }

    private static void ice(float clock) {
        int base = mix(color, 0xDFF8FF, 0.45f);
        for (int i = 0; i < count; i++) {
            float t = clock * speed + i * 7f;
            float[] p = iceAt(i, t);
            float spin = clock * 1.8f + i * 2f;
            shard(p, size * 1.15f, size * 3.3f, spin, base, 0.9f * alpha);
            for (int j = 0; j < 4; j++) {                    // mniejsze odłamki wokół
                double a = spin * 1.7 + j * 1.5708;
                float[] q = {p[0] + (float) Math.cos(a) * size * 2f, p[1] + size * 0.8f * (float) Math.sin(a * 2), p[2] + (float) Math.sin(a) * size * 2f};
                shard(q, size * 0.28f, size * 0.85f, (float) a, light, 0.85f * alpha);
            }
            M.orb(p[0], p[1], p[2], size * 3.2f, base, 0.14f * alpha);
            // mroźna mgiełka i opadające płatki śniegu
            for (int j = 1; j <= 10; j++) {
                float[] q = iceAt(i, t - trail * j / 10f);
                M.orb(q[0], q[1], q[2], size * (1.2f + j * 0.12f), base, 0.16f * alpha * (1f - j / 11f));
            }
            if (!sparks) continue;
            for (int j = 0; j < 12; j++) {
                float age = (clock * 0.9f + j * 0.618f) % 1f;
                float[] q = iceAt(i, t - age * 0.9f);
                flake(q[0] + 0.07f * (float) Math.sin(j * 3.1f + age * 4f), q[1] - 0.45f * age, q[2] + 0.07f * (float) Math.cos(j * 2.7f),
                        size * 0.7f, 0xFFFFFF, alpha * (1f - age));
            }
        }
    }

    // ---------------- 4: piorun kulisty ----------------

    private static float noise(int a, int b) {
        int h = a * 374761393 + b * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xFFFF) / 32767.5f - 1f;
    }

    private static void lightning(float clock) {
        int frame = (int) (clock * 16f);                     // łuki przeskakują 16 razy na sekundę
        for (int i = 0; i < count; i++) {
            float t = clock * speed + i * 5f;
            float[] p = wander(i, t);
            p[0] += 0.012f * noise(frame, i);
            p[1] += 0.012f * noise(frame, i + 31);
            float[][] path = new float[12][];
            for (int j = 0; j < 12; j++) {
                path[j] = wander(i, t - trail * 0.8f * j / 11f);
                if (j > 0) {
                    path[j][0] += 0.035f * noise(frame, i * 97 + j);
                    path[j][1] += 0.035f * noise(frame, i * 89 + j);
                    path[j][2] += 0.035f * noise(frame, i * 83 + j);
                }
            }
            for (int j = 0; j < 11; j++) {
                float f = 1f - j / 11f;
                segment(path[j], path[j + 1], size * 0.45f * f, size * 0.4f * f, color, 0.55f * alpha * f, 0.5f * alpha * f);
                segment(path[j], path[j + 1], size * 0.13f * f, size * 0.12f * f, 0xFFFFFF, alpha * f, alpha * f);
            }
            M.orb(p[0], p[1], p[2], size * 3f, color, 0.2f * alpha);
            M.orb(p[0], p[1], p[2], size * 1.5f, color, 0.65f * alpha);
            M.orb(p[0], p[1], p[2], size * 0.85f, 0xFFFFFF, alpha);
            for (int j = 0; j < 4; j++) {                    // krótkie wyładowania z kuli
                float[] end = {p[0] + noise(frame, i * 7 + j) * size * 5f, p[1] + noise(frame, i * 11 + j) * size * 5f,
                        p[2] + noise(frame, i * 13 + j) * size * 5f};
                bolt(p, end, frame + j * 17 + i, size * 2f, size * 0.16f);
            }
            if (sparks && (frame / 3 + i) % 3 == 0) {        // co chwilę łuk uderza w gracza
                float[] body = {noise(frame / 3, i) * hw * 0.7f, p[1] + noise(frame / 3, i + 5) * 0.25f, noise(frame / 3, i + 9) * hw * 0.7f};
                bolt(p, body, frame + i * 41, 0.09f, size * 0.22f);
                M.orb(body[0], body[1], body[2], size * 1.6f, light, 0.5f * alpha);
            }
        }
    }

    private static void bolt(float[] a, float[] b, int seed, float jitter, float width) {
        float[] prev = a;
        for (int j = 1; j <= 5; j++) {
            float u = j / 5f;
            float k = j == 5 ? 0f : jitter;
            float[] q = {a[0] + (b[0] - a[0]) * u + noise(seed, j) * k, a[1] + (b[1] - a[1]) * u + noise(seed, j + 50) * k,
                    a[2] + (b[2] - a[2]) * u + noise(seed, j + 100) * k};
            segment(prev, q, width * 3f, width * 3f, color, 0.4f * alpha, 0.4f * alpha);
            segment(prev, q, width, width, 0xFFFFFF, alpha, alpha);
            prev = q;
        }
    }

    // ---------------- 5: shurikeny ----------------

    private static float[] bladeAt(int i, float t) {
        float ang = i * 6.2832f / count + t * 3.4f;
        float rad = hw + 0.28f + 0.14f * (float) Math.sin(t * 5.1f + i);
        return new float[]{(float) Math.cos(ang) * rad, band(i) + height / count * 0.3f * (float) Math.sin(t * 2.7f + i * 1.9f),
                (float) Math.sin(ang) * rad};
    }

    private static void shurikens(float clock) {
        int steel = mix(color, 0xC9D2DC, 0.6f);
        for (int i = 0; i < count; i++) {
            float t = clock * speed + i * 3f;
            float[] p = bladeAt(i, t);
            float[][] path = new float[20][];
            for (int j = 0; j < 20; j++) path[j] = bladeAt(i, t - trail * 0.7f * j / 19f);
            ribbon(path, size * 0.85f, 0xFFFFFF, color, 0.5f * alpha);
            float spin = clock * 17f + i;
            float r = size * 3.1f;
            for (int j = 0; j < 4; j++) {
                float a = spin + j * 1.5708f;
                float[] tip = flat(p, a, r, 0f), l = flat(p, a + 0.78f, r * 0.34f, 0f), m = flat(p, a - 0.78f, r * 0.34f, 0f);
                float[] top = {p[0], p[1] + r * 0.16f, p[2]}, bot = {p[0], p[1] - r * 0.16f, p[2]};
                M.face(tip, l, top, top, p, steel, alpha, false);
                M.face(tip, m, top, top, p, mix(steel, 0xFFFFFF, 0.45f), alpha, false);
                M.face(tip, l, bot, bot, p, dark, alpha, false);
                M.face(tip, m, bot, bot, p, steel, alpha, false);
            }
            M.orb(p[0], p[1], p[2], size * 0.5f, color, alpha);
            if (sparks) M.orb(p[0], p[1], p[2], size * 3f, color, 0.12f * alpha);
        }
    }

    private static float[] flat(float[] c, float ang, float r, float dy) {
        return new float[]{c[0] + (float) Math.cos(ang) * r, c[1] + dy, c[2] + (float) Math.sin(ang) * r};
    }

    // ---------------- 6: motyle ----------------

    private static void butterflies(float clock) {
        for (int i = 0; i < count; i++) {
            float t = clock * speed * 0.6f + i * 9f;
            float[] p = wander(i, t);
            float[] ahead = wander(i, t + 0.06f);
            float fx = ahead[0] - p[0], fz = ahead[2] - p[2];
            float l = (float) Math.sqrt(fx * fx + fz * fz);
            if (l < 1e-5f) {
                fx = 1f;
                fz = 0f;
                l = 1f;
            }
            fx /= l;
            fz /= l;
            p[1] += 0.025f * (float) Math.sin(clock * 13f + i);
            float flap = 0.15f + 1.15f * (float) Math.abs(Math.sin(clock * 11f + i * 2f));
            float s = size * 3.6f;
            for (int side = -1; side <= 1; side += 2) {
                float out = (float) Math.cos(flap - 0.3f) * side, up = (float) Math.sin(flap - 0.3f);
                // górne (większe) i dolne skrzydło: punkty {do przodu, od tułowia}
                wing(p, fx, fz, out, up, s, new float[][]{{0.15f, 0f}, {0.9f, 0.55f}, {0.75f, 1.15f}, {0.05f, 0.85f}}, color);
                wing(p, fx, fz, out, up, s, new float[][]{{0.05f, 0f}, {-0.05f, 0.8f}, {-0.7f, 0.7f}, {-0.6f, 0.15f}}, mix(color, 0xFFFFFF, 0.3f));
            }
            float[] head = {p[0] + fx * s * 0.4f, p[1], p[2] + fz * s * 0.4f};
            float[] tail = {p[0] - fx * s * 0.5f, p[1], p[2] - fz * s * 0.5f};
            segment(head, tail, s * 0.07f, s * 0.05f, 0x1C1410, alpha, alpha);
            M.orb(head[0], head[1], head[2], s * 0.11f, 0x1C1410, alpha);
            if (!sparks) continue;
            for (int j = 0; j < 12; j++) {                   // pyłek ze skrzydeł
                float age = (float) j / 12f + (clock * 2f % (1f / 12f));
                float[] q = wander(i, t - age * trail);
                M.puff(q[0] + 0.025f * (float) Math.sin(j * 7f), q[1] - 0.12f * age, q[2] + 0.025f * (float) Math.cos(j * 5f),
                        size * 0.22f * (1f - age * 0.6f), light, alpha * (1f - age));
            }
        }
    }

    private static void wing(float[] p, float fx, float fz, float out, float up, float s, float[][] shape, int rgb) {
        float[][] q = new float[4][];
        float[][] in = new float[4][];
        for (int j = 0; j < 4; j++) {
            float d = shape[j][0] * s, w = shape[j][1] * s;
            q[j] = new float[]{p[0] + fx * d - fz * w * out, p[1] + w * up, p[2] + fz * d + fx * w * out};
        }
        float[] c = mid(mid(q[0], q[1]), mid(q[2], q[3]));
        for (int j = 0; j < 4; j++) in[j] = new float[]{c[0] + (q[j][0] - c[0]) * 0.6f, c[1] + (q[j][1] - c[1]) * 0.6f, c[2] + (q[j][2] - c[2]) * 0.6f};
        M.face(in[0], in[1], in[2], in[3], null, mix(rgb, 0xFFFFFF, 0.25f), alpha, true);
        for (int j = 0; j < 4; j++) M.face(q[j], q[(j + 1) % 4], in[(j + 1) % 4], in[j], null, j == 1 ? dark : rgb, alpha, true);
    }

    // ---------------- 7: duszki ----------------

    private static void spirits(float clock) {
        int body = mix(color, 0xFFFFFF, 0.55f);
        for (int i = 0; i < count; i++) {
            float t = clock * speed * 0.75f + i * 13f;
            float[] p = wander(i, t);
            p[1] += 0.03f * (float) Math.sin(clock * 4f + i);
            float r = size * 1.7f;
            // falujący ogon z kolejnych przeszłych pozycji
            float[][] tube = new float[10][];
            for (int j = 0; j < 10; j++) {
                float f = j / 9f;
                float[] q = wander(i, t - trail * f);
                tube[j] = new float[]{q[0], q[1] - r * 1.2f * f + r * 0.35f * f * (float) Math.sin(clock * 9f - j), q[2],
                        r * (1f - 0.93f * f)};
            }
            tube[0][1] = p[1] - r * 0.3f;
            M.tube(tube, 7, body, 0.55f * alpha, true);
            M.tube(new float[][]{{p[0], p[1] - r * 0.4f, p[2], r * 0.85f}, {p[0], p[1] + r * 0.2f, p[2], r * 1.12f},
                    {p[0], p[1] + r * 0.85f, p[2], r * 0.8f}, {p[0], p[1] + r * 1.15f, p[2], r * 0.12f}}, 10, body, 0.82f * alpha, true);
            // oczy zawsze w stronę kamery
            float dx = camX - p[0], dz = camZ - p[2];
            float l = (float) Math.max(1e-3, Math.sqrt(dx * dx + dz * dz));
            dx /= l;
            dz /= l;
            for (int side = -1; side <= 1; side += 2) {
                M.orb(p[0] + dx * r * 1.25f - dz * side * r * 0.4f, p[1] + r * 0.4f, p[2] + dz * r * 1.25f + dx * side * r * 0.4f,
                        r * 0.2f, 0x0A1420, alpha);
            }
            M.orb(p[0], p[1] + r * 0.2f, p[2], r * 2.5f, color, 0.14f * alpha);
            if (!sparks) continue;
            for (int j = 0; j < 8; j++) {
                float age = (clock * 1.1f + j * 0.618f) % 1f;
                M.puff(p[0] + r * 1.8f * (float) Math.sin(j * 2.4f), p[1] - r + age * r * 4f, p[2] + r * 1.8f * (float) Math.cos(j * 2.4f),
                        size * 0.22f, light, alpha * (float) Math.sin(Math.PI * age));
            }
        }
    }

    // ---------------- kształty ----------------

    /** Kanciasty kamień (ośmiościan z nierównymi ramionami), obraca się. */
    private static void rock(float[] c, float r, float spin, int rgb) {
        float cs = (float) Math.cos(spin), sn = (float) Math.sin(spin);
        float[][] v = {{cs * r * 1.15f, r * 0.25f, sn * r * 1.15f}, {-sn * r * 0.9f, -r * 0.15f, cs * r * 0.9f},
                {-cs * r, -r * 0.2f, -sn * r}, {sn * r * 1.05f, r * 0.2f, -cs * r * 1.05f}, {r * 0.2f, r, 0f}, {-r * 0.15f, -r * 0.85f, r * 0.1f}};
        for (float[] q : v) for (int k = 0; k < 3; k++) q[k] += c[k];
        for (int i = 0; i < 4; i++) {
            float[] a = v[i], b = v[(i + 1) % 4];
            M.face(a, b, v[4], v[4], c, i % 2 == 0 ? rgb : mix(rgb, color, 0.4f), alpha, false);
            M.face(a, b, v[5], v[5], c, mix(rgb, 0x000000, 0.3f), alpha, false);
        }
    }

    /** Sześciokątny kryształ zaostrzony z obu stron. */
    private static void shard(float[] c, float r, float h, float spin, int rgb, float a) {
        float[] top = {c[0], c[1] + h, c[2]}, bot = {c[0], c[1] - h, c[2]};
        for (int j = 0; j < 6; j++) {
            float a0 = spin + j * 1.0472f, a1 = spin + (j + 1) * 1.0472f;
            float[] p0 = flat(c, a0, r, h * 0.3f), p1 = flat(c, a1, r, h * 0.3f), q0 = flat(c, a0, r, -h * 0.3f), q1 = flat(c, a1, r, -h * 0.3f);
            int col = j % 2 == 0 ? rgb : mix(rgb, 0xFFFFFF, 0.35f);
            M.face(p0, p1, top, top, c, mix(col, 0xFFFFFF, 0.3f), a, false);
            M.face(q0, q1, p1, p0, c, col, a, false);
            M.face(q0, q1, bot, bot, c, mix(col, color, 0.5f), a, false);
        }
    }

    private static void star(float x, float y, float z, float r, int rgb, float a) {
        float[] c = {x, y, z};
        segment(new float[]{x - r, y, z}, c, 0f, r * 0.2f, rgb, a, a);
        segment(c, new float[]{x + r, y, z}, r * 0.2f, 0f, rgb, a, a);
        segment(new float[]{x, y - r, z}, c, 0f, r * 0.2f, rgb, a, a);
        segment(c, new float[]{x, y + r, z}, r * 0.2f, 0f, rgb, a, a);
    }

    private static void flake(float x, float y, float z, float r, int rgb, float a) {
        for (int i = 0; i < 3; i++) {
            float an = i * 1.0472f;
            float cs = (float) Math.cos(an) * r, sn = (float) Math.sin(an) * r;
            segment(new float[]{x - cs, y - sn, z}, new float[]{x + cs, y + sn, z}, r * 0.11f, r * 0.11f, rgb, a, a);
        }
    }

    /** Pasek od a do b zwrócony do kamery. */
    private static void segment(float[] a, float[] b, float wa, float wb, int rgb, float alphaA, float alphaB) {
        float[] sa = side(a, b, a, wa), sb = side(a, b, b, wb);
        M.face(new float[]{a[0] - sa[0], a[1] - sa[1], a[2] - sa[2]}, new float[]{a[0] + sa[0], a[1] + sa[1], a[2] + sa[2]},
                new float[]{b[0] + sb[0], b[1] + sb[1], b[2] + sb[2]}, new float[]{b[0] - sb[0], b[1] - sb[1], b[2] - sb[2]},
                null, rgb, (alphaA + alphaB) * 0.5f, true);
    }

    private static float[] side(float[] from, float[] to, float[] at, float w) {
        float tx = to[0] - from[0], ty = to[1] - from[1], tz = to[2] - from[2];
        float vx = camX - at[0], vy = camY - at[1], vz = camZ - at[2];
        float x = ty * vz - tz * vy, y = tz * vx - tx * vz, z = tx * vy - ty * vx;
        float l = (float) Math.sqrt(x * x + y * y + z * z);
        if (l < 1e-7f) return new float[]{0f, 0f, 0f};
        return new float[]{x / l * w, y / l * w, z / l * w};
    }

    /** Ciągły szlak przez punkty od głowy (indeks 0) do końca; zwęża się, blednie i zmienia kolor. */
    private static void ribbon(float[][] p, float width, int head, int tail, float a) {
        int n = p.length;
        float[][] s = new float[n][];
        for (int i = 0; i < n; i++) {
            float w = width * (1f - (float) i / (n - 1));
            s[i] = side(p[Math.min(i + 1, n - 1)], p[Math.max(i - 1, 0)], p[i], w);
        }
        for (int i = 0; i < n - 1; i++) {
            float f = (float) i / (n - 1);
            float[] a0 = p[i], b0 = p[i + 1];
            M.face(new float[]{a0[0] - s[i][0], a0[1] - s[i][1], a0[2] - s[i][2]},
                    new float[]{a0[0] + s[i][0], a0[1] + s[i][1], a0[2] + s[i][2]},
                    new float[]{b0[0] + s[i + 1][0], b0[1] + s[i + 1][1], b0[2] + s[i + 1][2]},
                    new float[]{b0[0] - s[i + 1][0], b0[1] - s[i + 1][1], b0[2] - s[i + 1][2]},
                    null, mix(head, tail, f * 1.5f), a * (1f - f), true);
        }
    }

    private static int mix(int a, int b, float t) {
        t = clamp01(t);
        int r = (int) (((a >> 16) & 0xFF) * (1 - t) + ((b >> 16) & 0xFF) * t);
        int g = (int) (((a >> 8) & 0xFF) * (1 - t) + ((b >> 8) & 0xFF) * t);
        int bl = (int) ((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
        return (r << 16) | (g << 8) | bl;
    }
}
