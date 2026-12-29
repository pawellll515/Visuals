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
        int top = c.color1 & 0xFFFFFF, bottom = c.color2 & 0xFFFFFF, gold = 0xFFC93A;
        for (int j = 0; j < rows; j++) {
            for (int i = 0; i < cols; i++) {
                boolean border = i == 0 || i == cols - 1 || j == rows - 1;
                int[] col = new int[4];
                int[][] corner = {{j, i}, {j, i + 1}, {j + 1, i + 1}, {j + 1, i}};
                for (int k = 0; k < 4; k++) {
                    int jj = corner[k][0], ii = corner[k][1];
                    int base = border ? gold : Quads.mix(top, bottom, jj / (float) rows);
                    // cień w zagłębieniach fałd i pod kołnierzem
                    float fold = 0.88f + 0.18f * (float) Math.cos((ii / (float) cols * 2f - 1f) * 3f * 3.1416f);
                    col[k] = Quads.shade(base, fold * (jj == 0 ? 0.75f : 1f));
                }
                q.quad(g[j][i], g[j][i + 1], g[j + 1][i + 1], g[j + 1][i], col[0], col[1], col[2], col[3], 1f);
            }
        }
        // herb na plecach: romb z jasnym środkiem
        float[] m = at(g[5][4], 0.013f), up = at(g[3][4], 0.013f), down = at(g[8][4], 0.013f);
        float[] left = at(g[5][3], 0.013f), right = at(g[5][5], 0.013f);
        q.quad(up, right, down, left, gold);
        q.quad(at(lerp(m, up, 0.55f), 0.004f), at(lerp(m, right, 0.55f), 0.004f), at(lerp(m, down, 0.55f), 0.004f),
                at(lerp(m, left, 0.55f), 0.004f), Quads.shade(top, 0.7f));
        // futrzany kołnierz
        float y0 = 0.015f - c.offsetY, z0 = backZ(chest) + c.offsetZ;
        for (int i = 0; i <= 14; i++) {
            float u = i / 14f * 2f - 1f;
            float r = (0.048f + 0.008f * (i % 2)) * c.size;
            q.ball(u * half * 0.98f, y0 + 0.012f * u * u, z0 + 0.004f, r, r * 0.85f, r, i % 2 == 0 ? 0xF2EEE6 : 0xDCD6CC);
        }
        q.metal = true;
        for (int s = -1; s <= 1; s += 2) {                   // klamry na ramionach i łańcuch z przodu
            q.ball(s * half * 0.85f, y0 + 0.03f, -0.15f, 0.036f, 0.036f, 0.022f, gold);
            q.ball(s * half * 0.85f, y0 + 0.03f, -0.17f, 0.014f, 0.014f, 0.012f, 0xE0303F);
            q.tube(new float[][]{{s * half * 0.9f, y0 - 0.01f, z0, 0.011f}, {s * half * 0.92f, y0 - 0.015f, 0f, 0.011f},
                    {s * half * 0.85f, y0 + 0.02f, -0.15f, 0.011f}}, 5, gold, gold);
        }
        for (int i = 1; i < 9; i++) {
            float t = i / 9f;
            float x = half * 0.85f * (t * 2f - 1f);
            q.ball(x, y0 + 0.03f + 0.07f * (float) Math.sin(t * 3.1416f), -0.155f, 0.014f, 0.012f, 0.008f, gold);
        }
    }

    private static float[] at(float[] p, float back) {
        return new float[]{p[0], p[1], p[2] + back};
    }

    private static float[] lerp(float[] a, float[] b, float t) {
        return new float[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t};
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
        q.metal = true;
        q.ball(end[0], end[1], end[2], end[3], end[3], end[3], 0xFFC93A);
        for (int i = 0; i < 4; i++) {                       // jasne romby na rękojeści
            float[] p = sword(c, chest, 0.755f + 0.062f * i, 0.012f);
            q.ball(p[0], p[1], p[2] + 0.027f * c.size, p[3], p[3] * 1.3f, p[3] * 0.6f, 0xF2EEE6);
        }
        for (float t : new float[]{0.20f, 0.32f, 0.44f}) {  // złocenia na pochwie
            float[] p = sword(c, chest, t, 0.010f);
            q.ball(p[0], p[1], p[2] + 0.031f * c.size, p[3], p[3], p[3] * 0.5f, 0xFFC93A);
        }
        q.metal = false;
        // sznur z frędzlem kołyszący się przy gardzie
        float[] from = sword(c, chest, 0.55f, 0.008f);
        float swing = 0.04f * (float) Math.sin(System.nanoTime() / 4.0e8) * (0.4f + Cosmetics.run()) * c.size;
        float[] mid = {from[0] + swing * 0.5f, from[1] + 0.11f * c.size, from[2] + 0.03f, from[3]};
        float[] low = {from[0] + swing, from[1] + 0.21f * c.size, from[2] + 0.02f, from[3]};
        q.tube(new float[][]{{from[0], from[1], from[2] + 0.03f, from[3]}, mid, low}, 5, grip, grip);
        q.ball(low[0], low[1], low[2], 0.022f * c.size, 0.022f * c.size, 0.022f * c.size, 0xFFC93A);
        q.tube(new float[][]{{low[0], low[1] + 0.01f, low[2], 0.016f * c.size},
                {low[0] + swing * 0.4f, low[1] + 0.10f * c.size, low[2], 0.032f * c.size}}, 8, grip, Quads.shade(grip, 0.65f));
    }

    static void jetpack(Quads q, ModConfig.Cosmetic c, boolean chest) {
        float s = c.size, z = backZ(chest) + 0.08f * s + c.offsetZ, y = 0.30f - c.offsetY;
        int metal = c.color1 & 0xFFFFFF, dark = Quads.mix(metal, 0, 0.55f);
        int strap = 0x3A2A20;
        float front = -(chest ? 0.19f : 0.135f);
        for (int side = -1; side <= 1; side += 2) {          // szelki: przez ramiona i po klatce
            float x = side * 0.13f;
            q.tube(new float[][]{{x, 0.10f, z, 0.020f}, {x, -0.02f, 0.09f, 0.020f}, {x, -0.02f, front + 0.04f, 0.020f},
                    {x, 0.06f, front, 0.020f}, {x, 0.46f, front, 0.020f}, {x, 0.52f, 0.10f, 0.020f}}, 6, strap, strap);
        }
        q.metal = true;
        q.ball(0, 0.22f, front - 0.012f, 0.028f, 0.028f, 0.012f, 0xFFC93A);
        q.tube(new float[][]{{-0.13f, 0.22f, front - 0.008f, 0.012f}, {0.13f, 0.22f, front - 0.008f, 0.012f}}, 5, strap, strap);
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
        for (int side = -1; side <= 1; side += 2) {
            float x = side * 0.13f * s;
            for (int i = 0; i < 6; i++) {                    // nity na obręczach
                float a = 0.45f + i * 0.45f;
                for (float band : new float[]{-0.083f, 0.117f}) {
                    q.ball(x + 0.103f * s * (float) Math.cos(a), y + band * s, z + 0.103f * s * (float) Math.sin(a),
                            0.009f * s, 0.009f * s, 0.009f * s, 0xF0F0F0);
                }
            }
            q.tube(new float[][]{{x, y - 0.28f * s, z, 0.022f * s}, {x, y - 0.33f * s, z, 0.022f * s}}, 8, 0xE0303F, 0xE0303F);
            q.tube(new float[][]{{x * 1.1f, y - 0.17f * s, z + 0.07f * s, 0.016f * s}, {x * 0.5f, y - 0.10f * s, z + 0.12f * s, 0.016f * s},
                    {0, y - 0.02f * s, z + 0.09f * s, 0.016f * s}}, 6, 0xC98A4A, 0xC98A4A);
            // boczne lotki
            float[] a = {side * 0.22f * s, y - 0.06f * s, z}, b = {side * 0.36f * s, y + 0.12f * s, z + 0.02f};
            float[] d = {side * 0.34f * s, y + 0.22f * s, z + 0.02f}, e = {side * 0.22f * s, y + 0.14f * s, z};
            q.quad(a, b, d, e, Quads.shade(metal, 0.85f));
            q.tube(new float[][]{{a[0], a[1], a[2], 0.012f * s}, {b[0], b[1], b[2], 0.012f * s}}, 5, 0xE0303F, 0xE0303F);
        }
        q.ball(0, y + 0.02f * s, z + 0.062f * s, 0.048f * s, 0.048f * s, 0.016f * s, 0xFFC93A);      // zegar
        q.ball(0, y + 0.02f * s, z + 0.072f * s, 0.036f * s, 0.036f * s, 0.012f * s, 0xF4F0E8);
        float needle = (Cosmetics.air() * 1.6f + Cosmetics.run() * 0.8f) - 0.8f;
        q.tube(new float[][]{{0, y + 0.02f * s, z + 0.088f * s, 0.005f * s}, {0.030f * s * (float) Math.sin(needle),
                y + 0.02f * s - 0.030f * s * (float) Math.cos(needle), z + 0.088f * s, 0.002f * s}}, 4, 0xC01020, 0xC01020);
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
                    12, Quads.mix(fire, 0xFFFFFF, 0.35f), Quads.shade(fire, 0.9f));
            q.tube(new float[][]{{x, top - 0.005f, z + 0.035f * s, 0.035f * s}, {x, top + len * 0.55f, z + 0.035f * s, 0.002f}},
                    8, 0xFFFFFF, Quads.mix(fire, 0xFFFFFF, 0.45f));
            for (int i = 0; i < 6; i++) {                    // iskry
                float life = (age * 0.09f * c.speed + i * 0.17f) % 1f;
                float r = 0.014f * s * (1f - life) * power;
                if (r < 0.002f) continue;
                q.ball(x + 0.05f * s * (float) Math.sin(i * 2.7f + life * 5f), top + len * (0.5f + 1.1f * life),
                        z + 0.05f * s * (float) Math.cos(i * 1.9f), r, r, r, Quads.mix(0xFFFFFF, fire, life));
            }
        }
    }

    static void tail(Quads q, ModConfig.Cosmetic c, float age) {
        float s = c.size, t0 = age * 0.10f * c.speed;
        float lift = (float) Math.toRadians(c.angle);
        final int n = 30;
        float[][] p = new float[n][];
        for (int i = 0; i < n; i++) {
            float t = i / (float) (n - 1);
            float sway = 0.20f * c.strength * t * (float) Math.sin(t0 - t * 3.2f);
            float z = 0.11f + c.offsetZ + s * (0.62f * t);
            float y = 0.68f - c.offsetY + s * (0.55f * (float) Math.sin(t * 2.4f) - 0.20f * t * t * t)
                    - s * t * (float) Math.sin(lift) - 0.15f * Cosmetics.run() * t;
            p[i] = new float[]{sway * s, y, z, s * (0.055f * (1f - t) + 0.016f)};
        }
        int skin = c.color1 & 0xFFFFFF;
        q.tube(p, 10, skin, Quads.shade(skin, 0.75f));
        for (int i = 3; i < n - 3; i += 3) {                 // małe kolce na grzbiecie
            float[] a = p[i];
            q.tube(new float[][]{{a[0], a[1] - a[3] * 0.8f, a[2], a[3] * 0.38f}, {a[0], a[1] - a[3] * 2.1f, a[2] + 0.025f * s, 0.001f}},
                    5, c.color2 & 0xFFFFFF, Quads.mix(c.color2 & 0xFFFFFF, 0xE8DCC8, 0.4f));
        }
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
        float[] top = {e[0], e[1] - 0.028f * s, e[2]}, bottom = {e[0], e[1] + 0.028f * s, e[2]};
        float[] in = {e[0] + dx * 0.04f, e[1] + dy * 0.04f, e[2] + dz * 0.04f};
        q.metal = true;
        for (float[] ridge : new float[][]{top, bottom}) {   // grot z grubością
            q.face(left, tip, ridge, ridge, in, col);
            q.face(tip, right, ridge, ridge, in, col);
            q.face(right, back, ridge, ridge, in, Quads.shade(col, 0.8f));
            q.face(back, left, ridge, ridge, in, Quads.shade(col, 0.8f));
        }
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
            q.ball(x + side * 0.042f * s, y - 0.012f * s, z - 0.101f * s, 0.020f * s, 0.030f * s, 0.012f * s, 0x10142A);
            q.ball(x + side * 0.036f * s, y - 0.025f * s, z - 0.113f * s, 0.007f * s, 0.008f * s, 0.004f * s, 0xFFFFFF);
            q.ball(x + side * 0.072f * s, y + 0.022f * s, z - 0.082f * s, 0.018f * s, 0.011f * s, 0.010f * s, 0xFF8AB0);
            float flap = (float) Math.sin(t * 9f) * 0.08f * s;
            float[] a = {x + side * r * 0.8f, y, z + 0.02f}, b = {x + side * 0.27f * s, y - 0.11f * s - flap, z + 0.07f * s};
            float[] d = {x + side * 0.25f * s, y + 0.03f * s - flap * 0.6f, z + 0.07f * s};
            q.quad(a, b, d, a, wing);
            float[] low = {x + side * 0.20f * s, y + 0.11f * s - flap * 0.3f, z + 0.07f * s};
            q.quad(a, d, low, a, Quads.mix(wing, 0xFFFFFF, 0.35f));
            q.tube(new float[][]{{a[0], a[1], a[2], 0.006f * s}, {b[0], b[1], b[2], 0.002f * s}}, 4, 0xFFFFFF, 0xFFFFFF);
            q.tube(new float[][]{{a[0], a[1], a[2], 0.005f * s}, {d[0], d[1], d[2], 0.002f * s}}, 4, 0xFFFFFF, 0xFFFFFF);
        }
        q.tube(new float[][]{{x, y - r, z, 0.008f * s}, {x + 0.02f * s, y - r - 0.06f * s, z, 0.006f * s}}, 4, wing, wing);
        q.ball(x + 0.02f * s, y - r - 0.07f * s, z, 0.020f * s, 0.020f * s, 0.020f * s, 0xFFFFFF);
        for (int i = 0; i < 4; i++) {
            float a = t * 3f + i * 1.5708f, k = 0.011f * s * (0.6f + 0.4f * (float) Math.sin(t * 7f + i));
            q.ball(x + 0.19f * s * (float) Math.cos(a), y + 0.05f * s * (float) Math.sin(a * 2f), z + 0.19f * s * (float) Math.sin(a),
                    k, k, k, 0xFFFFFF);
        }
        for (int i = 1; i <= 3; i++) {                      // ogonek z kuleczek
            float k = r * (0.45f - 0.10f * i);
            q.ball(x - 0.03f * s * i * (float) Math.sin(t), y + r + 0.055f * s * i, z + 0.02f * s * i, k, k, k, Quads.mix(body, wing, i / 3f));
        }
    }
}
