package pl.pvphud.cosmetic;

import pl.pvphud.ModConfig;

/** Peleryna, katana, plecak, ogon i duszek. Układ tułowia: y w dół (0 = kark, 0.75 = biodra), z w tył. */
final class BackMesh {
    private BackMesh() {}

    private static float backZ(boolean chest) {
        return chest ? 0.20f : 0.14f;
    }

    static void cape(Quads q, ModConfig.Cosmetic c, boolean chest, float age) {
        float run = Cosmetics.run(), air = Cosmetics.air();
        float swing = (float) Math.toRadians(Math.max(0f, 7f + c.angle + 45f * run * (1f - air) + 40f * air));
        float len = 1.05f * c.size, half = 0.27f * c.size;
        float wave = c.strength * (0.015f + 0.05f * Math.max(run, air));
        float t0 = age * 0.22f * c.speed;
        final int rows = 14, cols = 8;
        float[][][] g = new float[rows + 1][cols + 1][];
        for (int j = 0; j <= rows; j++) {
            float t = j / (float) rows;
            float bend = swing * (0.45f + 0.55f * t);                  // dół odchyla się mocniej niż góra
            float y = 0.01f - c.offsetY + len * t * (float) Math.cos(bend);
            float z = backZ(chest) + c.offsetZ + len * t * (float) Math.sin(bend);
            float w = half * (0.85f + 0.35f * t);
            for (int i = 0; i <= cols; i++) {
                float u = i / (float) cols * 2f - 1f;
                float ripple = wave * t * (float) Math.sin(t0 - t * 5f + u * 1.6f);
                float fold = 0.018f * t * (float) Math.cos(u * 3f * 3.1416f);
                g[j][i] = new float[]{u * w, y, z + ripple + fold};
            }
        }
        int top = c.color1 & 0xFFFFFF, bottom = c.color2 & 0xFFFFFF;
        for (int j = 0; j < rows; j++) {
            int a = Quads.mix(top, bottom, j / (float) rows), b = Quads.mix(top, bottom, (j + 1) / (float) rows);
            for (int i = 0; i < cols; i++) {
                boolean border = i == 0 || i == cols - 1 || j == rows - 1;
                int ca = border ? Quads.mix(a, 0xFFD84A, 0.75f) : a, cb = border ? Quads.mix(b, 0xFFD84A, 0.75f) : b;
                q.quad(g[j][i], g[j][i + 1], g[j + 1][i + 1], g[j + 1][i], ca, ca, cb, cb, 1f);
            }
        }
    }

    /** Punkt na ukośnej katanie: t wzdłuż (0 = koniec pochwy, 1 = koniec rękojeści). */
    private static float[] sword(ModConfig.Cosmetic c, boolean chest, float t, float r) {
        float a = (float) Math.toRadians(42f + c.angle);
        float d = (t - 0.5f) * 1.25f * c.size;
        float bow = 0.05f * c.size * (float) Math.sin(t * 3.1416f);
        return new float[]{d * (float) Math.sin(a) + bow * (float) Math.cos(a),
                0.32f - c.offsetY - d * (float) Math.cos(a) + bow * (float) Math.sin(a),
                backZ(chest) + 0.04f + c.offsetZ, r * c.size};
    }

    static void katana(Quads q, ModConfig.Cosmetic c, boolean chest) {
        int sheath = c.color1 & 0xFFFFFF, grip = c.color2 & 0xFFFFFF;
        float[][] body = new float[9][];
        for (int i = 0; i < 9; i++) body[i] = sword(c, chest, 0.70f * i / 8f, i == 0 ? 0.008f : 0.032f);
        q.tube(body, 8, sheath, sheath);
        for (float t : new float[]{0.08f, 0.55f, 0.66f}) {
            q.tube(new float[][]{sword(c, chest, t, 0.037f), sword(c, chest, t + 0.02f, 0.037f)}, 8, 0xFFC93A, 0xFFC93A);
        }
        q.tube(new float[][]{sword(c, chest, 0.70f, 0.07f), sword(c, chest, 0.722f, 0.07f)}, 10, 0xFFC93A, 0xFFC93A);
        for (int i = 0; i < 8; i++) {                       // oplot rękojeści w dwóch odcieniach
            float t0 = 0.722f + 0.033f * i, t1 = t0 + 0.033f;
            int col = i % 2 == 0 ? grip : Quads.mix(grip, 0, 0.55f);
            q.tube(new float[][]{sword(c, chest, t0, 0.027f), sword(c, chest, t1, 0.027f)}, 8, col, col);
        }
        float[] end = sword(c, chest, 0.99f, 0.033f);
        q.ball(end[0], end[1], end[2], end[3], end[3], end[3], 0xFFC93A);
    }

    static void jetpack(Quads q, ModConfig.Cosmetic c, boolean chest) {
        float s = c.size, z = backZ(chest) + 0.08f * s + c.offsetZ, y = 0.30f - c.offsetY;
        int metal = c.color1 & 0xFFFFFF, dark = Quads.mix(metal, 0, 0.55f);
        for (int side = -1; side <= 1; side += 2) {
            float x = side * 0.13f * s;
            q.tube(new float[][]{{x, y - 0.20f * s, z, 0.095f * s}, {x, y + 0.20f * s, z, 0.095f * s}}, 12, metal, metal);
            q.ball(x, y - 0.20f * s, z, 0.095f * s, 0.085f * s, 0.095f * s, Quads.mix(metal, 0xFFFFFF, 0.3f));
            q.tube(new float[][]{{x, y + 0.19f * s, z, 0.075f * s}, {x, y + 0.29f * s, z, 0.105f * s}}, 12, dark, dark);
            for (float band : new float[]{-0.10f, 0.10f}) {
                q.tube(new float[][]{{x, y + band * s, z, 0.102f * s}, {x, y + (band + 0.035f) * s, z, 0.102f * s}}, 12, dark, dark);
            }
        }
        q.ball(0, y, z - 0.01f * s, 0.10f * s, 0.15f * s, 0.07f * s, dark);
    }

    static void flames(Quads q, ModConfig.Cosmetic c, boolean chest, float age) {
        float s = c.size, z = backZ(chest) + 0.08f * s + c.offsetZ, y = 0.30f - c.offsetY;
        float power = (0.25f + 0.75f * Math.max(Cosmetics.air(), Cosmetics.run() * 0.6f)) * c.strength;
        int fire = c.color2 & 0xFFFFFF;
        for (int side = -1; side <= 1; side += 2) {
            float x = side * 0.13f * s, flick = 1f + 0.22f * (float) Math.sin(age * 1.7f * c.speed + side);
            float len = 0.42f * s * power * flick;
            if (len < 0.01f) continue;
            float top = y + 0.29f * s;
            q.tube(new float[][]{{x, top, z, 0.075f * s}, {x, top + len * 0.4f, z, 0.060f * s}, {x, top + len, z, 0.002f}},
                    10, Quads.mix(fire, 0xFFFFFF, 0.55f), fire);
        }
    }

    static void tail(Quads q, ModConfig.Cosmetic c, float age) {
        float s = c.size, t0 = age * 0.10f * c.speed;
        float lift = (float) Math.toRadians(c.angle);
        final int n = 18;
        float[][] p = new float[n][];
        for (int i = 0; i < n; i++) {
            float t = i / (float) (n - 1);
            float sway = 0.20f * c.strength * t * (float) Math.sin(t0 - t * 3.2f);
            float z = 0.11f + c.offsetZ + s * (0.62f * t);
            float y = 0.68f - c.offsetY + s * (0.55f * (float) Math.sin(t * 2.4f) - 0.20f * t * t * t)
                    - s * t * (float) Math.sin(lift) - 0.15f * Cosmetics.run() * t;
            p[i] = new float[]{sway * s, y, z, s * (0.055f * (1f - t) + 0.016f)};
        }
        q.tube(p, 8, c.color1 & 0xFFFFFF, c.color1 & 0xFFFFFF);
        // grot na końcu
        float[] e = p[n - 1], b = p[n - 3];
        float dx = e[0] - b[0], dy = e[1] - b[1], dz = e[2] - b[2];
        float l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        dx /= l;
        dy /= l;
        dz /= l;
        float w = 0.085f * s, h = 0.17f * s;
        float[] tip = {e[0] + dx * h, e[1] + dy * h, e[2] + dz * h};
        float[] left = {e[0] - w, e[1], e[2]}, right = {e[0] + w, e[1], e[2]}, back = {e[0] - dx * 0.03f, e[1] - dy * 0.03f, e[2] - dz * 0.03f};
        int col = c.color2 & 0xFFFFFF;
        q.quad(left, tip, right, back, col);
    }

    static void pet(Quads q, ModConfig.Cosmetic c, float age) {
        float s = c.size, t = age * 0.08f * c.speed;
        float x = 0.68f + 0.06f * (float) Math.sin(t * 0.7f);
        float y = -0.28f - c.offsetY + 0.08f * c.strength * (float) Math.sin(t * 1.6f);
        float z = 0.08f + c.offsetZ + 0.06f * (float) Math.cos(t * 0.9f);
        int body = c.color1 & 0xFFFFFF, wing = c.color2 & 0xFFFFFF;
        float r = 0.11f * s;
        q.ball(x, y, z, r, r, r, body);
        for (int side = -1; side <= 1; side += 2) {
            q.ball(x + side * 0.042f * s, y - 0.012f * s, z - 0.101f * s, 0.018f * s, 0.028f * s, 0.012f * s, 0x10142A);
            float flap = (float) Math.sin(t * 9f) * 0.08f * s;
            float[] a = {x + side * r * 0.8f, y, z + 0.02f}, b = {x + side * 0.27f * s, y - 0.11f * s - flap, z + 0.07f * s};
            float[] d = {x + side * 0.25f * s, y + 0.03f * s - flap * 0.6f, z + 0.07f * s};
            q.quad(a, b, d, a, wing);
        }
        for (int i = 1; i <= 3; i++) {                      // ogonek z kuleczek
            float k = r * (0.45f - 0.10f * i);
            q.ball(x - 0.03f * s * i * (float) Math.sin(t), y + r + 0.055f * s * i, z + 0.02f * s * i, k, k, k, Quads.mix(body, wing, i / 3f));
        }
    }
}
