package pl.pvphud.cosmetic;

import pl.pvphud.ModConfig;

/**
 * Nakrycia i ozdoby głowy. Układ lokalny: (0,0,0) = czubek głowy, y w GÓRĘ, z w tył; P() przelicza go na układ głowy
 * z uwzględnieniem rozmiaru, pozycji i pochylenia z edytora.
 */
final class HeadMesh {
    private HeadMesh() {}

    private static ModConfig.Cosmetic cfg;
    private static float topY, cos, sin;

    private static void setup(ModConfig.Cosmetic c, boolean helmet) {
        cfg = c;
        topY = helmet ? -0.565f : -0.525f;
        cos = (float) Math.cos(Math.toRadians(c.angle));
        sin = (float) Math.sin(Math.toRadians(c.angle));
    }

    private static float[] P(float x, float y, float z) {
        float s = cfg.size;
        float ty = y * cos - z * sin, tz = y * sin + z * cos;
        return new float[]{x * s, topY - cfg.offsetY - ty * s, tz * s + cfg.offsetZ};
    }

    private static float[] P(float x, float y, float z, float r) {
        float[] p = P(x, y, z);
        return new float[]{p[0], p[1], p[2], r * cfg.size};
    }

    static void crown(Quads q, ModConfig.Cosmetic c, boolean helmet) {
        setup(c, helmet);
        int gold = c.color1 & 0xFFFFFF, gem = c.color2 & 0xFFFFFF;
        final int n = 32;
        float r = 0.24f;
        // aksamitna poduszka w środku
        float[] cap = P(0, 0.02f, 0);
        q.ball(cap[0], cap[1], cap[2], 0.205f * c.size, 0.11f * c.size, 0.205f * c.size, Quads.shade(gem, 0.55f));
        q.metal = true;
        for (int i = 0; i < n; i++) {
            float a0 = i * 6.2832f / n, a1 = (i + 1) * 6.2832f / n;
            float x0 = r * (float) Math.cos(a0), z0 = r * (float) Math.sin(a0);
            float x1 = r * (float) Math.cos(a1), z1 = r * (float) Math.sin(a1);
            // ząbki: wysokość ścianki zmienia się co 4 odcinki
            float h0 = 0.09f + 0.10f * peak(i), h1 = 0.09f + 0.10f * peak(i + 1);
            int col = Quads.mix(gold, 0x000000, i % 2 == 0 ? 0f : 0.10f);
            q.face(P(x0, -0.03f, z0), P(x1, -0.03f, z1), P(x1, h1, z1), P(x0, h0, z0), P(0, 0.04f, 0), col);
            q.face(P(x0 * 1.07f, -0.03f, z0 * 1.07f), P(x1 * 1.07f, -0.03f, z1 * 1.07f),
                    P(x1 * 1.07f, 0.015f, z1 * 1.07f), P(x0 * 1.07f, 0.015f, z0 * 1.07f), P(0, 0, 0),
                    Quads.mix(gold, 0xFFFFFF, 0.35f));
        }
        q.tube(ring(r * 1.04f, 0.085f, 0.008f), 5, Quads.shade(gold, 0.75f), Quads.shade(gold, 0.75f));
        q.tube(ring(r * 1.08f, -0.03f, 0.012f), 6, gold, gold);
        for (int i = 0; i < 32; i++) {                      // perełki na obręczy
            float a = i * 6.2832f / 32;
            float[] p = P(r * 1.10f * (float) Math.cos(a), 0.022f, r * 1.10f * (float) Math.sin(a));
            float s = 0.009f * c.size;
            q.ball(p[0], p[1], p[2], s, s, s, 0xF4F0E8);
        }
        for (int i = 0; i < 8; i++) {
            float a = i * 6.2832f / 8;
            float[] tip = P(r * (float) Math.cos(a), 0.205f, r * (float) Math.sin(a));
            float s = 0.022f * c.size;
            q.ball(tip[0], tip[1], tip[2], s, s, s, Quads.mix(gold, 0xFFFFFF, 0.5f));
            float g = a + 0.3927f;
            float[] stone = P(r * 1.04f * (float) Math.cos(g), 0.045f, r * 1.04f * (float) Math.sin(g));
            q.ball(stone[0], stone[1], stone[2], s * 1.45f, s * 1.9f, s * 0.9f, Quads.shade(gold, 0.7f));      // oprawa
            float[] front = P(r * 1.085f * (float) Math.cos(g), 0.045f, r * 1.085f * (float) Math.sin(g));
            q.ball(front[0], front[1], front[2], s, s * 1.4f, s, i % 2 == 0 ? gem : 0x3DA5FF);
            float[] glint = P(r * 1.14f * (float) Math.cos(g), 0.058f, r * 1.14f * (float) Math.sin(g));
            q.ball(glint[0], glint[1], glint[2], s * 0.28f, s * 0.28f, s * 0.28f, 0xFFFFFF);
        }
    }

    private static float[][] ring(float radius, float y, float thick) {
        float[][] p = new float[33][];
        for (int i = 0; i <= 32; i++) {
            float a = i * 6.2832f / 32;
            p[i] = P(radius * (float) Math.cos(a), y, radius * (float) Math.sin(a), thick);
        }
        return p;
    }

    private static float peak(int i) {
        int m = Math.floorMod(i, 4);
        return m == 0 ? 1f : m == 2 ? 0f : 0.35f;
    }

    static void horns(Quads q, ModConfig.Cosmetic c, boolean helmet) {
        setup(c, helmet);
        for (int s = -1; s <= 1; s += 2) {
            float[][] p = new float[28][];
            for (int i = 0; i < 28; i++) {
                float t = i / 27f;
                float ridge = 1f + (i % 3 == 0 && t < 0.75f ? 0.13f : 0f);
                p[i] = P(s * (0.15f + 0.16f * (float) Math.sin(t * 2.2f)), -0.06f + 0.30f * t * t + 0.06f * t,
                        -0.14f - 0.05f * (float) Math.sin(t * 3.1416f) + 0.12f * t * t, (0.064f * (1f - t) + 0.002f) * ridge);
            }
            q.metal = true;
            q.tube(p, 10, c.color1 & 0xFFFFFF, c.color2 & 0xFFFFFF);
            q.tube(new float[][]{P(s * 0.150f, -0.065f, -0.14f, 0.080f), P(s * 0.162f, -0.030f, -0.145f, 0.074f)}, 10,
                    Quads.shade(c.color1 & 0xFFFFFF, 0.6f), Quads.shade(c.color1 & 0xFFFFFF, 0.8f));
        }
    }

    static void antlers(Quads q, ModConfig.Cosmetic c, boolean helmet) {
        setup(c, helmet);
        int base = c.color1 & 0xFFFFFF, tip = c.color2 & 0xFFFFFF;
        for (int s = -1; s <= 1; s += 2) {
            float[][] main = {{0.13f, -0.04f}, {0.20f, 0.14f}, {0.32f, 0.25f}, {0.40f, 0.40f}, {0.38f, 0.55f}};
            float[][] p = new float[main.length][];
            for (int i = 0; i < main.length; i++) p[i] = P(s * main[i][0], main[i][1], 0.02f * i, 0.040f - 0.008f * i);
            q.tube(p, 8, base, tip);
            for (int i = 0; i < 7; i++) {                    // guzowata róża u nasady
                float a = i * 0.8976f;
                float[] b = P(s * 0.135f + 0.040f * (float) Math.cos(a), -0.025f, 0.040f * (float) Math.sin(a));
                float r = 0.017f * c.size;
                q.ball(b[0], b[1], b[2], r, r, r, Quads.shade(base, 0.75f));
            }
            branch(q, s, 0.25f, 0.20f, 0.03f, 0.20f, 0.29f, 0.10f, base, tip);
            branch(q, s, 0.20f, 0.14f, 0.02f, 0.17f, 0.33f, -0.08f, base, tip);
            branch(q, s, 0.32f, 0.25f, 0.04f, 0.52f, 0.30f, 0.02f, base, tip);
            branch(q, s, 0.40f, 0.40f, 0.06f, 0.55f, 0.52f, 0.08f, base, tip);
        }
    }

    private static void branch(Quads q, int s, float x0, float y0, float z0, float x1, float y1, float z1, int base, int tip) {
        float[][] p = {P(s * x0, y0, z0, 0.026f), P(s * (x0 + x1) / 2, (y0 + y1) / 2 - 0.02f, (z0 + z1) / 2, 0.018f),
                P(s * x1, y1, z1, 0.004f)};
        q.tube(p, 5, Quads.mix(base, tip, 0.35f), tip);
    }

    static void ears(Quads q, ModConfig.Cosmetic c, boolean helmet) {
        setup(c, helmet);
        int fur = c.color1 & 0xFFFFFF, inside = c.color2 & 0xFFFFFF;
        for (int s = -1; s <= 1; s += 2) {
            float[] a = P(s * 0.06f, -0.01f, -0.06f), b = P(s * 0.24f, -0.03f, -0.06f), tip = P(s * 0.22f, 0.21f, -0.04f);
            float[] back = P(s * 0.15f, -0.01f, 0.06f), in = P(s * 0.16f, 0.05f, -0.01f);
            q.face(a, b, tip, tip, in, fur);
            q.face(b, back, tip, tip, in, Quads.mix(fur, 0, 0.15f));
            q.face(back, a, tip, tip, in, Quads.mix(fur, 0, 0.1f));
            float[] ia = P(s * 0.10f, 0.005f, -0.066f), ib = P(s * 0.21f, -0.005f, -0.066f), it = P(s * 0.205f, 0.15f, -0.052f);
            q.face(ia, ib, it, it, in, Quads.shade(inside, 0.82f));
            float[] ja = P(s * 0.125f, 0.010f, -0.069f), jb = P(s * 0.190f, 0.002f, -0.069f), jt = P(s * 0.198f, 0.105f, -0.060f);
            q.face(ja, jb, jt, jt, in, inside);
            for (int i = 0; i < 5; i++) {                    // jasne kępki w środku ucha
                float x = 0.11f + 0.024f * i;
                q.tube(new float[][]{P(s * x, 0.0f, -0.072f, 0.008f), P(s * (x + 0.012f), 0.045f + 0.012f * (i % 2), -0.085f, 0.001f)},
                        4, Quads.mix(inside, 0xFFFFFF, 0.6f), 0xFFFFFF);
            }
            for (int i = 0; i < 4; i++) {                    // futro na krawędzi
                float t = 0.2f + 0.2f * i;
                float x = 0.24f - 0.02f * t, y = -0.03f + 0.24f * t;
                q.tube(new float[][]{P(s * x, y, -0.055f, 0.012f), P(s * (x + 0.030f), y + 0.022f, -0.055f, 0.001f)}, 4, fur, fur);
            }
            q.tube(new float[][]{P(s * 0.220f, 0.195f, -0.042f, 0.010f), P(s * 0.232f, 0.255f, -0.042f, 0.001f)}, 4, fur, fur);
        }
    }

    static void hat(Quads q, ModConfig.Cosmetic c, boolean helmet) {
        setup(c, helmet);
        int cloth = c.color1 & 0xFFFFFF, deco = c.color2 & 0xFFFFFF;
        final int n = 28;
        for (int i = 0; i < n; i++) {                       // rondo
            float a0 = i * 6.2832f / n, a1 = (i + 1) * 6.2832f / n;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            q.face(P(c0 * 0.25f, 0.005f, s0 * 0.25f), P(c1 * 0.25f, 0.005f, s1 * 0.25f),
                    P(c1 * 0.46f, -0.015f, s1 * 0.46f), P(c0 * 0.46f, -0.015f, s0 * 0.46f), P(0, -0.5f, 0),
                    Quads.mix(cloth, 0, 0.12f));
        }
        float[][] cone = {P(0, 0f, 0, 0.27f), P(0, 0.07f, 0, 0.245f), P(0, 0.22f, 0.01f, 0.17f), P(0, 0.38f, 0.04f, 0.10f),
                P(0, 0.49f, 0.11f, 0.055f), P(0, 0.52f, 0.21f, 0.005f)};
        q.tube(cone, 20, cloth, Quads.mix(cloth, 0xFFFFFF, 0.15f));
        q.tube(ring(0.46f, -0.015f, 0.011f), 6, deco, deco);                              // lamówka ronda
        q.tube(ring(0.262f, 0.012f, 0.014f), 6, Quads.shade(cloth, 0.6f), Quads.shade(cloth, 0.6f));
        // fałdy materiału
        q.tube(ring(0.135f, 0.285f, 0.016f), 6, Quads.shade(cloth, 0.85f), Quads.shade(cloth, 0.85f));
        // gwiazdki i księżyc na stożku: {kąt, wysokość, promień stożka, wielkość}
        float[][] stars = {{-1.9f, 0.16f, 0.203f, 0.034f}, {-0.7f, 0.27f, 0.145f, 0.024f}, {0.6f, 0.13f, 0.218f, 0.028f},
                {2.0f, 0.24f, 0.160f, 0.030f}, {3.3f, 0.17f, 0.198f, 0.022f}, {-2.7f, 0.34f, 0.121f, 0.020f}};
        for (float[] st : stars) star(q, st[0], st[1], st[2] + 0.006f, st[3], Quads.mix(deco, 0xFFFFFF, 0.25f));
        q.metal = true;
        float[][] band = {P(0, 0.015f, 0, 0.278f), P(0, 0.080f, 0.001f, 0.252f)};
        q.tube(band, 20, deco, deco);
        int buckle = Quads.mix(deco, 0xFFFFFF, 0.3f);                                     // klamra
        float[][] frame = {P(-0.065f, 0.010f, -0.284f, 0.012f), P(0.065f, 0.010f, -0.284f, 0.012f),
                P(0.065f, 0.095f, -0.272f, 0.012f), P(-0.065f, 0.095f, -0.272f, 0.012f), P(-0.065f, 0.010f, -0.284f, 0.012f)};
        for (int i = 0; i < 4; i++) q.tube(new float[][]{frame[i], frame[i + 1]}, 5, buckle, buckle);
        float[] gem = P(0, 0.052f, -0.285f);
        float s = 0.05f * c.size;
        q.ball(gem[0], gem[1], gem[2], s * 0.7f, s * 0.7f, s * 0.4f, 0xE0303F);
        float[] end = P(0, 0.52f, 0.22f);
        q.ball(end[0], end[1], end[2], s * 0.7f, s * 0.7f, s * 0.7f, deco);
    }

    /** Pięcioramienna gwiazdka leżąca na stożku kapelusza. */
    private static void star(Quads q, float angle, float y, float radius, float size, int color) {
        float cs = (float) Math.cos(angle), sn = (float) Math.sin(angle);
        float[] center = P(cs * (radius + 0.004f), y, sn * (radius + 0.004f));
        float[][] p = new float[10][];
        for (int i = 0; i < 10; i++) {
            float a = i * 0.6283f + 1.5708f, r = i % 2 == 0 ? size : size * 0.42f;
            float side = (float) Math.cos(a) * r, up = (float) Math.sin(a) * r;
            float rad = radius - up * 0.45f;                  // stożek zwęża się ku górze
            p[i] = P(cs * rad - sn * side, y + up, sn * rad + cs * side);
        }
        float[] in = P(0, y, 0);
        for (int i = 0; i < 10; i++) q.face(center, p[i], p[(i + 1) % 10], center, in, color);
    }
}
