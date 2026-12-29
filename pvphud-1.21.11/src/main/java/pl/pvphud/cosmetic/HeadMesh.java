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
        for (int i = 0; i < 8; i++) {
            float a = i * 6.2832f / 8;
            float[] tip = P(r * (float) Math.cos(a), 0.205f, r * (float) Math.sin(a));
            float s = 0.022f * c.size;
            q.ball(tip[0], tip[1], tip[2], s, s, s, Quads.mix(gold, 0xFFFFFF, 0.5f));
            float g = a + 0.3927f;
            float[] stone = P(r * 1.04f * (float) Math.cos(g), 0.045f, r * 1.04f * (float) Math.sin(g));
            q.ball(stone[0], stone[1], stone[2], s * 1.2f, s * 1.6f, s * 1.2f, i % 2 == 0 ? gem : 0x3DA5FF);
        }
    }

    private static float peak(int i) {
        int m = Math.floorMod(i, 4);
        return m == 0 ? 1f : m == 2 ? 0f : 0.35f;
    }

    static void horns(Quads q, ModConfig.Cosmetic c, boolean helmet) {
        setup(c, helmet);
        for (int s = -1; s <= 1; s += 2) {
            float[][] p = new float[10][];
            for (int i = 0; i < 10; i++) {
                float t = i / 9f;
                p[i] = P(s * (0.15f + 0.16f * (float) Math.sin(t * 2.2f)), -0.06f + 0.30f * t * t + 0.06f * t,
                        -0.14f - 0.05f * (float) Math.sin(t * 3.1416f) + 0.12f * t * t, 0.066f * (1f - t) + 0.003f);
            }
            q.tube(p, 7, c.color1 & 0xFFFFFF, c.color2 & 0xFFFFFF);
        }
    }

    static void antlers(Quads q, ModConfig.Cosmetic c, boolean helmet) {
        setup(c, helmet);
        int base = c.color1 & 0xFFFFFF, tip = c.color2 & 0xFFFFFF;
        for (int s = -1; s <= 1; s += 2) {
            float[][] main = {{0.13f, -0.04f}, {0.20f, 0.14f}, {0.32f, 0.25f}, {0.40f, 0.40f}, {0.38f, 0.55f}};
            float[][] p = new float[main.length][];
            for (int i = 0; i < main.length; i++) p[i] = P(s * main[i][0], main[i][1], 0.02f * i, 0.040f - 0.008f * i);
            q.tube(p, 6, base, tip);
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
            q.face(ia, ib, it, it, in, inside);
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
        q.tube(cone, 12, cloth, Quads.mix(cloth, 0xFFFFFF, 0.15f));
        float[][] band = {P(0, 0.015f, 0, 0.276f), P(0, 0.075f, 0.001f, 0.251f)};
        q.tube(band, 12, deco, deco);
        float[] star = P(0, 0.05f, -0.265f);
        float s = 0.05f * c.size;
        q.ball(star[0], star[1], star[2], s, s, s * 0.5f, Quads.mix(deco, 0xFFFFFF, 0.5f));
        float[] end = P(0, 0.52f, 0.22f);
        q.ball(end[0], end[1], end[2], s * 0.7f, s * 0.7f, s * 0.7f, deco);
    }
}
