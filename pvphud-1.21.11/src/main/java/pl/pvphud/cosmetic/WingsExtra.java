package pl.pvphud.cosmetic;

import static pl.pvphud.cosmetic.WingMesh.*;

/** Skrzydła: ognisty i kościany smok, feniks, kryształowe, kosmiczne, neonowe, cienie i pikselowe. */
final class WingsExtra {
    private WingsExtra() {}

    private static final float[] ROOT = {0f, 0f}, ELBOW = {0.42f, 0.42f}, WRIST = {0.88f, 0.56f}, INNER = {0.09f, -0.44f};
    private static final float[][] TIPS = {{1.74f, 0.80f}, {1.70f, 0.12f}, {1.34f, -0.40f}, {0.82f, -0.62f}};

    private static float[][][] sails() {
        return new float[][][]{{WRIST, TIPS[0], TIPS[1]}, {WRIST, TIPS[1], TIPS[2]}, {WRIST, TIPS[2], TIPS[3]},
                {WRIST, TIPS[3], INNER}, {WRIST, INNER, ROOT}, {ELBOW, WRIST, ROOT}};
    }

    private static float[] armAt(float t) {
        return t < 0.5f ? lerp(ROOT, ELBOW, t * 2f) : lerp(ELBOW, WRIST, t * 2f - 1f);
    }

    private static float wave(float x) {
        return (float) Math.sin(x);
    }

    /** Miękka, okrągła plamka po obu stronach (dym, żar, płomyk). */
    private static void puff(float u, float v, float r, float w, int color, float opacity) {
        for (int i = 0; i < 8; i += 2) {
            double a0 = i * Math.PI / 4, a1 = (i + 1) * Math.PI / 4, a2 = (i + 2) * Math.PI / 4;
            q.quad(at(u, v, w), at(u + r * (float) Math.cos(a0), v + r * (float) Math.sin(a0), w),
                    at(u + r * (float) Math.cos(a1), v + r * (float) Math.sin(a1), w),
                    at(u + r * (float) Math.cos(a2), v + r * (float) Math.sin(a2), w), color, color, color, color, opacity);
        }
    }

    // ================================================================ ognisty smok

    static void lava(int red, int glow) {
        float[][][] s = sails();
        int dark = Quads.shade(red, 0.38f), charcoal = 0x2A1210;
        q.metal = false;
        for (float[][] m : s) membrane(m[0], m[1], m[2], red, dark);
        for (int i = 0; i < 4; i++) scales(s[i], Quads.shade(red, 0.9f), charcoal);
        limb(ROOT, ELBOW, 0.105f, 0.080f, charcoal);
        limb(ELBOW, WRIST, 0.080f, 0.060f, charcoal);
        for (float[] t : TIPS) {
            limb(WRIST, t, 0.042f, 0.006f, charcoal);
            claw(WRIST, t, 0.13f, 0x171010);
        }
        knuckle(ELBOW, 0.108f, charcoal);
        knuckle(WRIST, 0.100f, charcoal);
        armScales(ROOT, ELBOW, WRIST, Quads.shade(red, 0.8f), charcoal);
        for (int i = 0; i < 7; i++) {
            float[] a = armAt((i + 0.5f) / 7f);
            limb(a, new float[]{a[0] - 0.07f, a[1] + (i % 2 == 0 ? 0.24f : 0.15f)}, 0.036f, 0.001f, 0x1C1212);
        }
        // dym unoszący się znad ramienia
        for (int i = 0; i < 9; i++) {
            float life = (time * 0.35f + i * 0.618f) % 1f;
            float[] a = armAt(((i * 4) % 9) / 9f);
            puff(a[0] + 0.08f * wave(life * 5f + i), a[1] + 0.1f + life * 0.6f, 0.02f + 0.05f * life, -0.05f,
                    Quads.mix(0x3A3236, 0x6A646A, life), 0.5f * (1f - life));
        }
    }

    /** Pęknięcia z lawą i żar. */
    static void lavaLights(int glow) {
        float[][][] s = sails();
        int hot = Quads.mix(glow, 0xFFF0A0, 0.6f);
        for (int i = 0; i < 5; i++) {
            float pulse = 0.5f + 0.5f * wave(time * 3f - i * 1.1f);
            int col = Quads.mix(glow, hot, pulse);
            float[] from = lerp(s[i][0], edge(s[i], 0.5f), 0.12f), to = edge(s[i], 0.45f + 0.1f * (i % 2));
            to = lerp(from, to, 0.90f);
            crack(from, to, 0.09f, 11 + i * 7, 0.016f, col);
            float[] mid = lerp(from, to, 0.5f);
            crack(mid, lerp(mid, edge(s[i], 0.12f), 0.75f), 0.05f, 91 + i, 0.009f, col);
            crack(lerp(from, to, 0.68f), lerp(mid, edge(s[i], 0.9f), 0.8f), 0.04f, 57 + i, 0.007f, col);
        }
        crack(ROOT, ELBOW, 0.04f, 5, 0.012f, hot);
        crack(ELBOW, WRIST, 0.04f, 9, 0.012f, hot);
        for (int i = 0; i < 26; i++) {                      // żar
            float life = (time * 0.6f + i * 0.618f) % 1f;
            float[] p = edge(s[i % 5], (i * 0.377f) % 1f);
            sparkle(new float[]{p[0] + 0.09f * wave(life * 6f + i), p[1] + life * 0.7f}, 0.030f * (1f - life), 0.05f,
                    Quads.mix(hot, 0xE0301A, life));
        }
    }

    /** Stały (nie migający) zygzak po obu stronach skrzydła. */
    private static void crack(float[] a, float[] b, float jitter, int seed, float width, int color) {
        float du = b[0] - a[0], dv = b[1] - a[1];
        float l = (float) Math.sqrt(du * du + dv * dv);
        if (l < 1e-4f) return;
        float nu = -dv / l, nv = du / l;
        float[] prev = a;
        float pw = width;
        for (int i = 1; i <= 6; i++) {
            float t = i / 6f;
            float off = i == 6 ? 0f : (noise(seed * 31 + i) - 0.5f) * 2f * jitter;
            float[] p = {a[0] + du * t + nu * off, a[1] + dv * t + nv * off};
            float nw = width * (1f - 0.8f * t);
            for (float z = -0.075f; z <= 0.076f; z += 0.150f) strip(prev, p, pw, nw, z, color);
            prev = p;
            pw = nw;
        }
    }

    // ================================================================ kościany smok

    private static void boneLine(float[] a, float[] b, int parts, float radius, int bone) {
        for (int i = 0; i < parts; i++) {
            float[] s = lerp(a, b, (i + 0.07f) / parts), e = lerp(a, b, (i + 0.93f) / parts);
            float[] m = lerp(s, e, 0.5f);
            float r = radius * (1f - 0.5f * i / parts);
            float[] p0 = at(s[0], s[1], 0f), p1 = at(m[0], m[1], 0f), p2 = at(e[0], e[1], 0f);
            q.tube(new float[][]{{p0[0], p0[1], p0[2], r * 1.25f * size}, {p1[0], p1[1], p1[2], r * 0.65f * size},
                    {p2[0], p2[1], p2[2], r * 1.15f * size}}, 6, Quads.shade(bone, 0.85f), bone);
        }
    }

    static void boneDragon(int bone, int fire) {
        q.metal = false;
        int old = Quads.shade(bone, 0.70f);
        boneLine(ROOT, ELBOW, 2, 0.062f, bone);
        boneLine(ELBOW, WRIST, 2, 0.052f, bone);
        boneLine(new float[]{0.04f, -0.10f}, new float[]{0.80f, 0.40f}, 3, 0.026f, old);       // druga kość przedramienia
        for (float[] t : TIPS) {
            float[] mid = {(WRIST[0] + t[0]) / 2f, (WRIST[1] + t[1]) / 2f + 0.09f};
            boneLine(WRIST, mid, 2, 0.034f, bone);
            boneLine(mid, t, 3, 0.022f, bone);
            claw(mid, t, 0.14f, old);
            ballAt(mid, 0.040f, bone);
        }
        ballAt(ELBOW, 0.085f, bone);
        ballAt(WRIST, 0.082f, bone);
        for (int i = 0; i < 9; i++) {                       // kręgi-kolce na ramieniu
            float[] a = armAt((i + 0.5f) / 9f);
            limb(a, new float[]{a[0] - 0.06f, a[1] + (i % 2 == 0 ? 0.18f : 0.10f)}, 0.024f, 0.001f, old);
        }
        // strzępy zbutwiałej błony
        int rag = Quads.mix(0x3A3430, fire, 0.12f);
        for (int i = 0; i < 4; i++) {
            float[] a = lerp(WRIST, TIPS[i], 0.35f);
            for (int k = 0; k < 3; k++) {
                float[] p = lerp(a, TIPS[i], k * 0.24f), n = lerp(a, TIPS[i], k * 0.24f + 0.18f);
                float len = 0.09f + 0.13f * noise(i * 13 + k);
                float[] low = {(p[0] + n[0]) / 2f + 0.03f * wave(time * 2f + i + k), (p[1] + n[1]) / 2f - len};
                q.quad(at(p[0], p[1], 0.004f), at(n[0], n[1], 0.004f), at(low[0], low[1], 0.02f), at(p[0], p[1] - len * 0.3f, 0.01f), rag);
            }
        }
    }

    private static void ballAt(float[] p, float r, int color) {
        float[] a = at(p[0], p[1], 0f);
        q.ball(a[0], a[1], a[2], r * size, r * size, r * size, color);
    }

    /** Zielony (domyślnie) ogień między kośćmi i żarzące się stawy. */
    static void boneFire(int fire) {
        int hot = Quads.mix(fire, 0xFFFFFF, 0.6f);
        float[][][] s = sails();
        for (int i = 0; i < 5; i++) {
            for (int k = 0; k < 6; k++) {
                float life = (time * 1.1f + k * 0.167f + i * 0.31f) % 1f;
                float[] from = lerp(s[i][0], edge(s[i], 0.25f + 0.1f * (k % 5)), 0.30f + 0.09f * k);
                float[] p = {from[0] + 0.04f * wave(time * 6f + k * 2f), from[1] + life * 0.28f};
                feather(p[0], p[1], rad(90f) + 0.3f * wave(time * 8f + i + k), 0.19f * (1f - life), 0.085f * (1f - life),
                        -0.02f, hot, fire, Quads.shade(fire, 0.75f));
            }
        }
        for (float[] p : new float[][]{ELBOW, WRIST}) {
            float r = 0.036f * (1f + 0.25f * wave(time * 7f));
            disc(p, r, 0.095f, hot);
            disc(p, r, -0.095f, hot);
        }
    }

    // ================================================================ feniks

    static void phoenix(int gold, int crimson) {
        q.metal = false;
        int white = Quads.mix(gold, 0xFFFFFF, 0.6f), orange = Quads.mix(gold, crimson, 0.5f);
        // bardzo długie, falujące pióra ogonowe z "oczkiem" na końcu
        for (int i = 0; i < 4; i++) {
            float[] prev = bone(0.08f + 0.16f * i);
            float dir = -100f + 17f * i;
            float len = 1.20f - 0.10f * i;
            float wPrev = 0.050f;
            for (int k = 1; k <= 12; k++) {
                float t = k / 12f;
                float a = rad(dir) + 0.45f * wave(time * 2.5f - t * 4f + i) * t;
                float[] p = {prev[0] + (float) Math.cos(a) * len / 12f, prev[1] + (float) Math.sin(a) * len / 12f};
                float wNow = 0.050f * (1f - t) + 0.012f;
                strip(prev, p, wPrev, wNow, 0.02f + 0.003f * i, Quads.mix(gold, crimson, t));
                prev = p;
                wPrev = wNow;
            }
            puff(prev[0], prev[1], 0.085f, 0.028f + 0.003f * i, crimson, 1f);
            puff(prev[0], prev[1], 0.055f, 0.033f + 0.003f * i, gold, 1f);
            puff(prev[0], prev[1], 0.026f, 0.038f + 0.003f * i, white, 1f);
        }
        // trzy warstwy piór, końcówki dłuższe i rozcapierzone
        for (int row = 0; row < 3; row++) {
            int n = 15 - row;
            for (int i = 0; i < n; i++) {
                float k = i / (float) (n - 1);
                float[] b = bone(0.02f + 0.96f * k);
                float flick = wave(time * 5f + i * 1.9f + row);
                float dir = rad(-96f + 122f * k * k) + 0.06f * flick;
                float len = (row == 0 ? 0.56f + 0.52f * k * k : row == 1 ? 0.38f + 0.14f * k : 0.20f + 0.06f * k) * (1f + 0.07f * flick);
                feather(b[0], b[1], dir, len, row == 0 ? 0.125f : 0.105f, 0.016f * row - 0.001f * i,
                        row == 2 ? white : gold, row == 0 ? orange : gold, row == 0 ? crimson : orange);
            }
        }
        for (int i = 0; i < 30; i++) {                      // iskry i popiół opadający za skrzydłem
            float life = (time * 0.55f + i * 0.618f) % 1f;
            float[] b = bone((i * 0.377f) % 1f);
            sparkle(new float[]{b[0] + 0.10f * wave(life * 5f + i), b[1] - 0.2f - life * 0.8f}, 0.034f * (1f - life), 0.04f,
                    Quads.mix(white, crimson, life));
        }
    }

    // ================================================================ kryształowe

    /** {nasada u, nasada v, kąt, długość, szerokość} każdego odłamka. */
    private static float[][] shards() {
        float[][] out = new float[24][];
        int n = 0;
        for (int i = 0; i < 10; i++) {
            float k = i / 9f;
            float[] b = bone(0.25f + 0.75f * k);
            out[n++] = new float[]{b[0], b[1] - 0.06f, -86f + 108f * k * k, 0.46f + 0.26f * (float) Math.sin(k * 2.6f), 0.074f};
        }
        for (int i = 0; i < 8; i++) {
            float k = i / 7f;
            float[] b = bone(0.05f + 0.80f * k);
            out[n++] = new float[]{b[0], b[1] + 0.02f, -98f + 60f * k, 0.24f + 0.06f * k, 0.064f};
        }
        for (int i = 0; i < 6; i++) {
            float k = i / 5f;
            float[] b = bone(0.12f + 0.80f * k);
            out[n++] = new float[]{b[0], b[1] + 0.09f, 72f - 45f * k, 0.15f + 0.05f * (i % 2), 0.045f};
        }
        return out;
    }

    private static int shimmer(int a, int b, float x) {
        return Quads.mix(a, b, 0.5f + 0.5f * wave(x));
    }

    static void crystal(int c1, int c2) {
        q.metal = true;
        float[][] all = shards();
        for (int i = 0; i < all.length; i++) {
            float[] s = all[i];
            float bob = 0.028f * wave(time * 2.2f + i * 1.3f);
            float a = rad(s[2]) + 0.06f * wave(time * 1.7f + i);
            float du = (float) Math.cos(a), dv = (float) Math.sin(a);
            float u = s[0] + du * 0.07f, v = s[1] + dv * 0.07f + bob;
            float len = s[3], half = s[4];
            int col = shimmer(c1, c2, time * 1.5f - u * 2.6f);
            float[] start = at(u, v, 0f), end = at(u + du * len, v + dv * len, 0f);
            float mu = u + du * len * 0.62f, mv = v + dv * len * 0.62f;
            float[] left = at(mu - dv * half, mv + du * half, 0f), right = at(mu + dv * half, mv - du * half, 0f);
            float[] front = at(mu, mv, -half * 0.7f), back = at(mu, mv, half * 0.7f), in = at(mu, mv, 0f);
            float[][] ring = {left, front, right, back};
            for (int k = 0; k < 4; k++) {
                float[] r0 = ring[k], r1 = ring[(k + 1) % 4];
                int facet = k % 2 == 0 ? Quads.mix(col, 0xFFFFFF, 0.35f) : Quads.shade(col, 0.82f);
                q.face(start, r0, r1, start, in, Quads.shade(facet, 0.82f));
                q.face(end, r1, r0, end, in, facet);
            }
        }
    }

    static void crystalGlints(int c1, int c2) {
        float[][] all = shards();
        for (int i = 0; i < all.length; i++) {
            float tw = wave(time * 3f + i * 2.4f);
            if (tw < 0.55f) continue;
            float[] s = all[i];
            float a = rad(s[2]);
            float t = 0.3f + 0.6f * noise(i * 7);
            sparkle(new float[]{s[0] + (float) Math.cos(a) * s[3] * t, s[1] + (float) Math.sin(a) * s[3] * t},
                    0.10f * (tw - 0.55f), 0.07f, 0xFFFFFF);
        }
        for (int i = 0; i < 14; i++) {                      // pył kryształowy
            float life = (time * 0.4f + i * 0.618f) % 1f;
            float[] b = bone((i * 0.29f) % 1f);
            sparkle(new float[]{b[0], b[1] - 0.35f - life * 0.5f}, 0.022f * (1f - life), 0.03f, shimmer(c1, c2, i + time));
        }
    }

    // ================================================================ kosmiczne

    private static final float[][] COSMOS = {{0f, 0.04f}, {0.34f, 0.44f}, {0.82f, 0.66f}, {1.34f, 0.80f}, {1.80f, 0.74f},
            {1.52f, 0.42f}, {1.62f, 0.14f}, {1.22f, 0.02f}, {1.24f, -0.34f}, {0.84f, -0.26f}, {0.70f, -0.60f},
            {0.42f, -0.34f}, {0.14f, -0.46f}, {0f, -0.14f}};

    static void cosmic(int deep, int nebula) {
        q.metal = false;
        float[] center = {0.62f, 0.14f};
        int n = COSMOS.length;
        for (int i = 0; i < n; i++) {
            float[] a = COSMOS[i], b = COSMOS[(i + 1) % n];
            float[] prevA = center, prevB = center;
            int prevCol = shimmer(deep, nebula, time * 0.8f);
            for (int ring = 1; ring <= 4; ring++) {
                float t = ring / 4f;
                float[] pa = lerp(center, a, t), pb = lerp(center, b, t);
                float swirl = wave(i * 1.7f + ring * 2.1f + time * 0.9f);
                int col = Quads.mix(deep, nebula, Math.max(0f, 0.45f * swirl + (ring == 4 ? 0.65f : 0.12f * ring)));
                if (ring == 2) col = Quads.mix(col, 0x2060E0, 0.45f + 0.35f * wave(time * 0.6f + i));
                q.quad(at(prevA[0], prevA[1], 0f), at(pa[0], pa[1], 0f), at(pb[0], pb[1], 0f), at(prevB[0], prevB[1], 0f),
                        prevCol, col, col, prevCol, ring == 4 ? 0.85f : 1f);
                prevA = pa;
                prevB = pb;
                prevCol = col;
            }
        }
    }

    /** Gwiazdy, gwiazdozbiór, mgiełka przy krawędziach i planeta z pierścieniem. */
    static void stars(int deep, int nebula) {
        int pale = Quads.mix(nebula, 0xFFFFFF, 0.6f);
        float[] center = {0.62f, 0.14f};
        for (int i = 0; i < 46; i++) {
            float[] edgePoint = lerp(COSMOS[i % COSMOS.length], COSMOS[(i + 1) % COSMOS.length], noise(i * 3 + 1));
            float[] p = lerp(center, edgePoint, 0.15f + 0.80f * noise(i * 5 + 2));
            float tw = 0.55f + 0.45f * wave(time * 4f + i * 1.7f);
            float r = (i % 9 == 0 ? 0.050f : 0.018f) * tw;
            sparkle(p, r, 0.012f, i % 4 == 0 ? pale : 0xFFFFFF);
        }
        float[][] sign = {{0.30f, 0.16f}, {0.55f, 0.38f}, {0.86f, 0.30f}, {1.10f, 0.52f}, {1.42f, 0.62f}};
        for (int i = 0; i < sign.length; i++) {
            for (float z = -0.011f; z <= 0.012f; z += 0.022f) {
                if (i > 0) strip(sign[i - 1], sign[i], 0.004f, 0.004f, z, pale);
                disc(sign[i], 0.022f, z * 1.2f, 0xFFFFFF);
            }
        }
        for (int i = 0; i < COSMOS.length - 1; i++) {       // świecący brzeg
            for (float z = -0.006f; z <= 0.007f; z += 0.012f) strip(COSMOS[i], COSMOS[i + 1], 0.008f, 0.008f, z, shimmer(nebula, pale, time * 2f - i * 0.6f));
        }
        // planeta krążąca przed i za skrzydłem
        float a = time * 0.9f * (side > 0 ? 1f : -1f);
        float u = 0.95f + 0.55f * (float) Math.cos(a), v = 0.14f + 0.16f * wave(a * 2f), w = 0.22f * wave(a);
        float[] p = at(u, v, w);
        int planet = side > 0 ? 0xFFB060 : 0x60D0FF;
        float r = (side > 0 ? 0.075f : 0.055f) * size;
        q.ball(p[0], p[1], p[2], r, r, r, planet);
        for (int i = 0; i < 16; i++) {
            float a0 = i * 0.3927f, a1 = (i + 1) * 0.3927f;
            q.quad(ringPoint(p, r * 1.4f, a0), ringPoint(p, r * 2.0f, a0), ringPoint(p, r * 2.0f, a1), ringPoint(p, r * 1.4f, a1), pale);
        }
    }

    private static float[] ringPoint(float[] c, float r, float a) {
        return new float[]{c[0] + r * (float) Math.cos(a), c[1] + r * wave(a) * 0.35f, c[2] + r * wave(a)};
    }

    // ================================================================ neonowe

    static void neon(int c1, int c2) {
        q.metal = false;
        float[][][] lines = {
                {{0f, 0f}, {0.40f, 0.44f}, {0.95f, 0.62f}, {1.80f, 0.86f}},
                {{0.95f, 0.62f}, {1.20f, 0.36f}, {1.74f, 0.34f}},
                {{0.78f, 0.46f}, {1.02f, 0.08f}, {1.52f, -0.08f}},
                {{0.56f, 0.34f}, {0.80f, -0.14f}, {1.16f, -0.44f}},
                {{0.36f, 0.20f}, {0.50f, -0.30f}, {0.70f, -0.66f}},
                {{0.14f, 0.04f}, {0.20f, -0.32f}, {0.28f, -0.58f}}};
        for (int l = 0; l < lines.length; l++) {
            float[][] p = lines[l];
            for (int i = 0; i + 1 < p.length; i++) {
                for (int k = 0; k < 4; k++) {               // kolor płynie wzdłuż linii
                    float[] a = lerp(p[i], p[i + 1], k / 4f), b = lerp(p[i], p[i + 1], (k + 1) / 4f);
                    float x = time * 3f - (a[0] - a[1]) * 3f;
                    int col = shimmer(c1, c2, x);
                    float pulse = (float) Math.pow(Math.max(0f, wave(time * 5f - a[0] * 4f - l * 0.3f)), 8);
                    int core = Quads.mix(col, 0xFFFFFF, 0.35f + 0.65f * pulse);
                    strip(a, b, 0.017f, 0.017f, 0.006f, core);
                    strip(a, b, 0.017f, 0.017f, -0.006f, core);
                    q.quad(at(a[0], a[1] + 0.046f, 0f), at(b[0], b[1] + 0.046f, 0f), at(b[0], b[1] - 0.046f, 0f),
                            at(a[0], a[1] - 0.046f, 0f), col, col, col, col, 0.22f);
                }
            }
            float[] end = p[p.length - 1];
            disc(end, 0.040f, 0.008f, Quads.mix(shimmer(c1, c2, time * 3f - l), 0xFFFFFF, 0.5f));
            disc(end, 0.040f, -0.008f, Quads.mix(shimmer(c1, c2, time * 3f - l), 0xFFFFFF, 0.5f));
        }
        // cienkie poprzeczki jak w hologramie
        for (int l = 1; l + 1 < lines.length; l++) {
            for (int i = 1; i <= 2; i++) {
                float[] a = lines[l][i], b = lines[l + 1][i];
                strip(a, b, 0.006f, 0.006f, 0f, shimmer(c2, c1, time * 2f + l + i));
            }
        }
    }

    // ================================================================ cienie

    static void shadow(int dark, int glow) {
        q.metal = false;
        for (int f = 0; f < 11; f++) {                      // smugi dymu układające się w pióra
            float k = f / 10f;
            float[] b = bone(0.04f + 0.96f * k);
            float dir = rad(-95f + 112f * k * k);
            float len = 0.50f + 0.42f * (float) Math.sin(k * 2.4f);
            for (int i = 0; i < 9; i++) {
                float t = i / 9f;
                float u = b[0] + (float) Math.cos(dir) * len * t + 0.05f * t * wave(time * 2.6f + f + i * 0.9f);
                float v = b[1] + (float) Math.sin(dir) * len * t + 0.05f * t * wave(time * 2.1f + f * 1.7f + i);
                float r = 0.125f * (1f - 0.65f * t) * (0.85f + 0.25f * wave(time * 3f + i + f));
                int col = Quads.mix(dark, glow, t * t * 0.55f);
                puff(u, v, r, 0.002f * i - 0.001f * f, col, 0.72f * (1f - 0.6f * t));
            }
        }
        for (int i = 0; i < 22; i++) {                      // kłęby odrywające się od skrzydła
            float life = (time * 0.45f + i * 0.618f) % 1f;
            float[] b = bone((i * 0.377f) % 1f);
            puff(b[0] + 0.25f * life * wave(i * 2.2f), b[1] - 0.45f - 0.35f * life + 0.04f * wave(life * 9f + i),
                    0.07f * (1f - life), 0.02f, dark, 0.6f * (1f - life));
        }
        for (int i = 0; i < 10; i++) {                      // fioletowe błędne ogniki
            float life = (time * 0.7f + i * 0.1f) % 1f;
            float[] b = bone(((i * 3) % 10) / 9f);
            sparkle(new float[]{b[0] + 0.12f * wave(life * 7f + i), b[1] - 0.45f + life * 0.7f},
                    0.045f * wave(life * 3.1416f), 0.05f, Quads.mix(glow, 0xFFFFFF, 0.25f));
        }
    }

    // ================================================================ pikselowe

    static void pixel(int c1, int c2) {
        q.metal = false;
        final float cell = 0.105f;
        // co ok. 6 s skrzydło rozsypuje się od końcówki i składa z powrotem
        float cycle = (time / 6f) % 1f;
        float burst = cycle > 0.75f ? wave((cycle - 0.75f) * 4f * 3.1416f) : 0f;
        for (int i = 0; i < 16; i++) {
            float u = 0.08f + i * cell;
            float t = u / 1.72f;
            float top = 0.08f + 0.78f * (float) Math.sin(Math.min(1f, t * 1.15f) * 1.5708f);
            float low = -0.50f + 0.95f * t * t + (i % 3 == 1 ? -0.14f : 0f);
            int rows = Math.max(1, Math.round((top - low) / cell));
            for (int j = 0; j < rows; j++) {
                float v = top - j * cell;
                int seed = i * 37 + j;
                float loose = burst * t * 1.4f + Math.max(0f, t - 0.55f) * 0.10f * (1f + wave(time * 5f + seed));
                float du = (noise(seed) - 0.3f) * 0.5f * loose;
                float dv = (noise(seed + 500) - 0.55f) * 0.6f * loose;
                float dw = (noise(seed + 900) - 0.5f) * 0.5f * loose;
                int col = Quads.mix(c1, c2, Math.min(1f, t * 0.6f + 0.5f * j / rows));
                if (noise(seed + 77) > 0.80f) col = Quads.mix(col, 0xFFFFFF, 0.45f + 0.35f * wave(time * 4f + seed));
                cube(u + du, v + dv, dw, cell * 0.44f * (1f - 0.35f * Math.min(1f, loose)), col);
            }
        }
    }

    private static void cube(float u, float v, float w, float h, int color) {
        float[] a = at(u - h, v - h, w - h), b = at(u + h, v - h, w - h), c = at(u + h, v + h, w - h), d = at(u - h, v + h, w - h);
        float[] e = at(u - h, v - h, w + h), f = at(u + h, v - h, w + h), g = at(u + h, v + h, w + h), k = at(u - h, v + h, w + h);
        float[] in = at(u, v, w);
        q.face(a, b, c, d, in, color);
        q.face(e, f, g, k, in, color);
        q.face(d, c, g, k, in, Quads.mix(color, 0xFFFFFF, 0.30f));
        q.face(a, b, f, e, in, Quads.shade(color, 0.60f));
        q.face(a, d, k, e, in, Quads.shade(color, 0.78f));
        q.face(b, c, g, f, in, Quads.shade(color, 0.78f));
    }
}
