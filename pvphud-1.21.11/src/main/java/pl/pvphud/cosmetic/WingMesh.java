package pl.pvphud.cosmetic;

import pl.pvphud.ModConfig;

/**
 * Kształt skrzydeł. Najpierw punkt na płaskim skrzydle (u = od pleców na bok, v = w górę, w = w tył),
 * potem zgięcie i machnięcie. Im dalej od nasady, tym bardziej opóźniony ruch, więc skrzydło faluje.
 */
final class WingMesh {
    private WingMesh() {}

    static final float SPAN = 1.25f;       // rozpiętość jednego skrzydła przy 100%

    static Quads q;
    static float side, size, sweep, amp, lift, liftAmp, phase, shrink;
    static float rootX, rootY, rootZ, time;

    static void draw(Quads quads, ModConfig.Cosmetic c, int style, boolean chestplate, float age) {
        setup(quads, c, chestplate);
        time = age * 0.05f * c.speed;
        int c1 = c.color1 & 0xFFFFFF, c2 = c.color2 & 0xFFFFFF;
        for (int s = -1; s <= 1; s += 2) {
            root(s, c, chestplate);
            q.metal = false;
            switch (style) {
                case 2 -> demon(c1, c2);
                case 3 -> dragon(c1, c2);
                case 4 -> butterfly(c1, c2);
                case 5 -> fairy(c1, c2);
                case 6 -> mech(c1, c2);
                case 7 -> fire(c1, c2);
                case 8 -> gears(c1, c2);
                case 9 -> ice(c1, c2, age);
                case 10 -> electric(c1, c2);
                case 11 -> WingsExtra.lava(c1, c2);
                case 12 -> WingsExtra.boneDragon(c1, c2);
                case 13 -> WingsExtra.phoenix(c1, c2);
                case 14 -> WingsExtra.crystal(c1, c2);
                case 15 -> WingsExtra.cosmic(c1, c2);
                case 16 -> WingsExtra.neon(c1, c2);
                case 17 -> WingsExtra.shadow(c1, c2);
                case 18 -> WingsExtra.pixel(c1, c2);
                default -> angel(c1, c2);
            }
        }
    }

    /** Świecące elementy skrzydeł mechanicznych (osobno, bo rysowane pełnym światłem). */
    static void lights(Quads quads, ModConfig.Cosmetic c, int style, boolean chestplate, float age) {
        setup(quads, c, chestplate);
        time = age * 0.05f * c.speed;
        for (int s = -1; s <= 1; s += 2) {
            root(s, c, chestplate);
            int c1 = c.color1 & 0xFFFFFF, c2 = c.color2 & 0xFFFFFF;
            switch (style) {
                case 10 -> electricLights(c2, age * c.speed);
                case 11 -> WingsExtra.lavaLights(c2);
                case 12 -> WingsExtra.boneFire(c2);
                case 14 -> WingsExtra.crystalGlints(c1, c2);
                case 15 -> WingsExtra.stars(c1, c2);
                default -> mechLights(c2);
            }
        }
    }

    static void root(int s, ModConfig.Cosmetic c, boolean chestplate) {
        side = s;
        rootX = s * 0.07f;
        rootY = 0.20f - c.offsetY;
        rootZ = (chestplate ? 0.21f : 0.15f) + c.offsetZ;
    }

    static void setup(Quads quads, ModConfig.Cosmetic c, boolean chestplate) {
        q = quads;
        size = c.size;
        float run = Cosmetics.run(), air = Cosmetics.air(), fold = Cosmetics.fold();
        float ground = 1f - air;

        // kąty w radianach: sweep = odchylenie do tyłu, lift = uniesienie końcówek
        sweep = rad(28f + c.angle + 24f * run * ground - 10f * air + 42f * fold);
        amp = rad((9f + 6f * run * ground + 24f * air) * (1f - 0.7f * fold)) * c.strength;
        lift = rad(3f - 8f * run * ground - 26f * fold);
        liftAmp = rad((4f + 3f * run + 15f * air) * (1f - 0.7f * fold)) * c.strength;
        phase = Cosmetics.phase();
        shrink = 1f - 0.2f * fold;

    }

    static float rad(float deg) {
        return (float) Math.toRadians(deg);
    }

    /** Punkt skrzydła (w jednostkach dla 100%) -> układ tułowia. */
    static float[] at(float u, float v, float w) {
        float along = Math.max(0f, Math.min(1.2f, u / SPAN));
        float a = sweep + amp * (float) Math.sin(phase - 1.1f * along) * (0.45f + 0.75f * along);
        float l = lift + liftAmp * (float) Math.sin(phase - 1.5f * along + 0.6f);
        float uu = u * shrink;
        float cl = (float) Math.cos(l), sl = (float) Math.sin(l);
        float pu = uu * cl - v * sl * 0.35f, pv = v + uu * sl;
        float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
        float x = pu * ca - w * sa * 0.5f, z = pu * sa + w * ca;
        return new float[]{rootX + side * x * size, rootY - pv * size, rootZ + z * size};
    }

    // ---------------------------------------------------------------- anioł

    /** Kość górna skrzydła: nasada -> nadgarstek -> końcówka. t = 0..1. */
    static float[] bone(float t) {
        float u, v;
        if (t < 0.45f) {
            float k = t / 0.45f;
            u = 0.55f * k;
            v = 0.42f * (float) Math.sin(k * Math.PI / 2);
        } else {
            float k = (t - 0.45f) / 0.55f;
            u = 0.55f + 0.70f * k;
            v = 0.42f - 0.20f * k * k;
        }
        return new float[]{u, v};
    }

    static void angel(int main, int tip) {
        // lotki pierwszego rzędu (długie, przy końcu skrzydła)
        for (int i = 0; i < 11; i++) {
            float k = i / 10f;
            float[] b = bone(0.5f + 0.5f * k);
            float dir = rad(-84f + 92f * k * k + 6f * k);                  // od "w dół" do prawie "w bok"
            float len = 0.62f + 0.14f * (float) Math.sin(k * Math.PI * 0.8f) - 0.10f * k * k;
            feather(b[0], b[1] - 0.02f, dir, len, 0.135f, -0.004f * i, Quads.mix(main, 0, 0.10f), Quads.mix(main, 0, 0.06f), tip);
        }
        // lotki drugiego rzędu (przy plecach)
        for (int i = 0; i < 9; i++) {
            float k = i / 8f;
            float[] b = bone(0.03f + 0.47f * k);
            float dir = rad(-100f + 16f * k);
            float len = 0.36f + 0.25f * k;
            feather(b[0], b[1] - 0.03f, dir, len, 0.14f, 0.012f - 0.002f * i, Quads.mix(main, 0, 0.14f), Quads.mix(main, 0, 0.09f), Quads.mix(main, tip, 0.8f));
        }
        // pokrywy: dwa krótsze rzędy na wierzchu, lekko przyciemnione u nasady
        int soft = Quads.mix(main, tip, 0.25f);
        for (int row = 0; row < 2; row++) {
            int n = row == 0 ? 13 : 15;
            for (int i = 0; i < n; i++) {
                float k = i / (float) (n - 1);
                float[] b = bone(0.02f + 0.94f * k);
                float dir = rad(-95f + 82f * k * k);
                float len = (row == 0 ? 0.30f : 0.17f) * (0.75f + 0.45f * (float) Math.sin(Math.PI * Math.min(1f, k * 0.9f + 0.08f)));
                float w = 0.024f + 0.018f * row + 0.001f * (i % 3);
                feather(b[0], b[1] + 0.015f, dir, len, row == 0 ? 0.12f : 0.095f, w, main, main, soft);
            }
        }
        // puch wzdłuż górnej krawędzi
        for (int i = 0; i < 20; i++) {
            float k = i / 19f;
            float[] b = bone(0.02f + 0.90f * k);
            float dir = rad(-105f + 75f * k + (i % 2 == 0 ? 8f : -6f));
            feather(b[0], b[1] + 0.04f, dir, 0.11f - 0.03f * k, 0.062f, 0.050f + 0.0006f * (i % 4),
                    main, Quads.mix(main, 0xFFFFFF, 0.5f), soft);
        }
        // ramię skrzydła
        float[] prev = bone(0f);
        for (int i = 1; i <= 14; i++) {
            float t = i / 14f;
            float[] b = bone(t);
            strip(prev, b, 0.06f * (1.1f - (i - 1) / 14f) + 0.012f, 0.06f * (1.1f - t) + 0.012f, 0.055f, main);
            prev = b;
        }
    }

    /** Pojedyncze pióro: wąska nasada, szerszy środek, zaokrąglony czubek. */
    static void feather(float u, float v, float dir, float len, float width, float w,
                                int cBase, int cMid, int cTip) {
        float du = (float) Math.cos(dir), dv = (float) Math.sin(dir);
        float pu = -dv, pv = du;
        float[] at = {0f, 0.28f, 0.66f, 0.90f, 1f};
        float[] wd = {0.35f, 0.92f, 1f, 0.62f, 0.08f};
        int[] col = {cBase, cMid, Quads.mix(cMid, cTip, 0.45f), Quads.mix(cMid, cTip, 0.85f), cTip};
        float[] pl = null, pm = null, pr = null;
        int pc = 0;
        for (int i = 0; i < at.length; i++) {
            float cu = u + du * len * at[i], cv = v + dv * len * at[i], hw = width * 0.5f * wd[i];
            float[] l = at(cu + pu * hw, cv + pv * hw, w);
            float[] m = at(cu, cv, w + 0.006f);
            float[] r = at(cu - pu * hw, cv - pv * hw, w);
            if (i > 0) {
                // jedna połówka ciemniejsza (cień od sąsiedniego pióra), brzegi przygaszone
                q.quad(pl, l, m, pm, Quads.mix(pc, 0, 0.17f), Quads.mix(col[i], 0, 0.17f), col[i], pc, 1f);
                q.quad(pm, m, r, pr, pc, col[i], Quads.mix(col[i], 0, 0.06f), Quads.mix(pc, 0, 0.06f), 1f);
            }
            pl = l;
            pm = m;
            pr = r;
            pc = col[i];
        }
        // stosina i kilka promieni
        int shaft = Quads.mix(cMid, 0xFFFFFF, 0.55f), barb = Quads.mix(cMid, 0, 0.13f);
        float[] a = {u, v}, b = {u + du * len * 0.88f, v + dv * len * 0.88f};
        strip(a, b, 0.0055f, 0.0012f, w + 0.009f, shaft);
        if (len > 0.3f) {
            for (int i = 1; i <= 4; i++) {
                float t = 0.16f * i;
                float[] s = {u + du * len * t, v + dv * len * t};
                for (int sgn = -1; sgn <= 1; sgn += 2) {
                    float[] e = {s[0] + du * len * 0.11f + pu * width * 0.38f * sgn, s[1] + dv * len * 0.11f + pv * width * 0.38f * sgn};
                    strip(s, e, 0.0024f, 0.0006f, w + 0.0085f, barb);
                }
            }
        }
    }

    /** Płaski pasek (kość) między dwoma punktami skrzydła. */
    static void strip(float[] a, float[] b, float wa, float wb, float w, int color) {
        float du = b[0] - a[0], dv = b[1] - a[1];
        float l = (float) Math.sqrt(du * du + dv * dv);
        if (l < 1e-5f) return;
        float pu = -dv / l, pv = du / l;
        q.quad(at(a[0] + pu * wa, a[1] + pv * wa, w), at(b[0] + pu * wb, b[1] + pv * wb, w),
                at(b[0] - pu * wb, b[1] - pv * wb, w), at(a[0] - pu * wa, a[1] - pv * wa, w), color);
    }

    // ---------------------------------------------------------------- demon

    static void demon(int skin, int boneColor) {
        float[] root = {0f, 0f}, elbow = {0.30f, 0.34f}, wrist = {0.62f, 0.56f};
        float[][] tips = {{1.34f, 0.44f}, {1.20f, -0.10f}, {0.88f, -0.48f}, {0.48f, -0.62f}};
        int dim = Quads.mix(skin, boneColor, 0.55f);

        // błona między palcami, z wycięciami na dole
        for (int i = 0; i < tips.length - 1; i++) membrane(wrist, tips[i], tips[i + 1], skin, dim);
        membrane(wrist, tips[3], new float[]{0.06f, -0.36f}, skin, dim);
        membrane(wrist, new float[]{0.06f, -0.36f}, root, skin, dim);
        membrane(elbow, wrist, root, skin, dim);

        // ramię i palce
        limb(root, elbow, 0.050f, 0.040f, boneColor);
        limb(elbow, wrist, 0.040f, 0.033f, boneColor);
        for (float[] t : tips) {
            float[] mid = {(wrist[0] + t[0]) / 2f, (wrist[1] + t[1]) / 2f + 0.05f};
            limb(wrist, mid, 0.024f, 0.016f, boneColor);
            limb(mid, t, 0.016f, 0.003f, boneColor);
        }
        knuckle(elbow, 0.055f, boneColor);
        knuckle(wrist, 0.062f, boneColor);
        for (float[] t : tips) claw(wrist, t, 0.085f, Quads.mix(boneColor, 0xE8DCC8, 0.65f));
        // szpon na nadgarstku
        int claw = Quads.mix(boneColor, 0xE8DCC8, 0.6f);
        limb(wrist, new float[]{0.66f, 0.72f}, 0.030f, 0.016f, claw);
        limb(new float[]{0.66f, 0.72f}, new float[]{0.76f, 0.78f}, 0.016f, 0.001f, claw);
    }

    /** Kość widoczna z obu stron skrzydła (dwa paski przed i za błoną). */
    static void limb(float[] a, float[] b, float wa, float wb, int color) {
        int steps = 4;
        float[] prev = a;
        for (int i = 1; i <= steps; i++) {
            float t = i / (float) steps;
            float[] p = {a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t};
            float w0 = wa + (wb - wa) * (i - 1) / steps, w1 = wa + (wb - wa) * t;
            strip(prev, p, w0, w1, 0.016f, color);
            strip(prev, p, w0, w1, -0.016f, color);
            prev = p;
        }
    }

    /** Płat błony: trójkąt nasada-a-b, krawędź a-b wygięta w stronę nasady. */
    static void membrane(float[] c, float[] a, float[] b, int inner, int outer) {
        final int n = 6, m = 3;
        float[][][] g = new float[n + 1][m + 1][];
        int[] col = new int[m + 1];
        for (int j = 0; j <= m; j++) col[j] = Quads.mix(inner, outer, j / (float) m);
        for (int i = 0; i <= n; i++) {
            float t = i / (float) n;
            float scallop = 0.17f * (float) Math.sin(Math.PI * t);
            float eu = a[0] + (b[0] - a[0]) * t, ev = a[1] + (b[1] - a[1]) * t;
            eu += (c[0] - eu) * scallop;
            ev += (c[1] - ev) * scallop;
            for (int j = 0; j <= m; j++) {
                float r = j / (float) m;
                float billow = 0.045f * (float) Math.sin(Math.PI * t) * r;
                g[i][j] = at(c[0] + (eu - c[0]) * r, c[1] + (ev - c[1]) * r, billow);
            }
        }
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < m; j++) {
                // przy kościach ciemniej, środek płata jaśniejszy
                float s0 = 0.78f + 0.30f * (float) Math.sin(Math.PI * i / n), s1 = 0.78f + 0.30f * (float) Math.sin(Math.PI * (i + 1) / n);
                q.quad(g[i][j], g[i][j + 1], g[i + 1][j + 1], g[i + 1][j],
                        Quads.shade(col[j], s0), Quads.shade(col[j + 1], s0), Quads.shade(col[j + 1], s1), Quads.shade(col[j], s1), 1f);
            }
        }
        // żyły w błonie
        int vein = Quads.shade(inner, 0.62f);
        for (int k = 1; k <= 3; k++) {
            float t = k / 4f;
            float[] e = {a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t};
            float[] s = lerp(c, e, 0.12f), mid = lerp(c, e, 0.45f), end = lerp(c, e, 0.74f);
            mid[0] += 0.02f * (k - 2);
            for (float z = -0.034f; z <= 0.035f; z += 0.068f) {
                float bz = z + 0.03f * (float) Math.sin(Math.PI * t);
                strip(s, mid, 0.006f, 0.004f, bz, vein);
                strip(mid, end, 0.004f, 0.001f, bz, vein);
                strip(mid, lerp(mid, lerp(c, b, 0.62f), 0.35f), 0.003f, 0.001f, bz, vein);
            }
        }
    }

    /** Zgrubienie stawu widoczne z obu stron. */
    static void knuckle(float[] p, float r, int color) {
        for (float z = -0.022f; z <= 0.023f; z += 0.044f) {
            for (int i = 0; i < 8; i++) {
                double a0 = i * Math.PI / 4, a1 = (i + 1) * Math.PI / 4;
                float[] c = at(p[0], p[1], z * 1.25f);
                float[] e0 = at(p[0] + r * (float) Math.cos(a0), p[1] + r * (float) Math.sin(a0), z);
                float[] e1 = at(p[0] + r * (float) Math.cos(a1), p[1] + r * (float) Math.sin(a1), z);
                q.quad(c, e0, e1, c, Quads.mix(color, 0xFFFFFF, 0.22f), color, color, Quads.mix(color, 0xFFFFFF, 0.22f), 1f);
            }
        }
    }

    /** Zagięty szpon na końcu palca. */
    static void claw(float[] from, float[] tip, float size, int color) {
        float dx = tip[0] - from[0], dy = tip[1] - from[1];
        float l = (float) Math.sqrt(dx * dx + dy * dy);
        dx /= l;
        dy /= l;
        float[] a = {tip[0] + dx * size, tip[1] + dy * size};
        float[] b = {a[0] + dx * size * 0.5f, a[1] + dy * size * 0.5f - size * 0.7f};
        limb(tip, a, size * 0.24f, size * 0.16f, color);
        limb(a, b, size * 0.16f, 0.001f, color);
    }

    // ---------------------------------------------------------------- smok

    static void dragon(int skin, int boneColor) {
        float[] root = {0f, 0f}, elbow = {0.40f, 0.44f}, wrist = {0.84f, 0.50f};
        float[][] tips = {{1.62f, 0.78f}, {1.62f, 0.14f}, {1.28f, -0.36f}, {0.80f, -0.58f}};
        int dim = Quads.mix(skin, 0x000000, 0.35f), belly = Quads.mix(skin, 0xE8E0A0, 0.25f);
        for (int i = 0; i < tips.length - 1; i++) membrane(wrist, tips[i], tips[i + 1], belly, dim);
        membrane(wrist, tips[3], new float[]{0.08f, -0.42f}, belly, dim);
        membrane(wrist, new float[]{0.08f, -0.42f}, root, belly, dim);
        membrane(elbow, wrist, root, belly, dim);
        limb(root, elbow, 0.085f, 0.065f, boneColor);
        limb(elbow, wrist, 0.065f, 0.050f, boneColor);
        for (float[] t : tips) limb(wrist, t, 0.034f, 0.004f, boneColor);
        int spike = Quads.mix(boneColor, 0xE8DCC8, 0.55f);
        for (int i = 0; i < 6; i++) {                       // kolce wzdłuż ramienia
            float t = i / 6f;
            float[] a = t < 0.5f ? lerp(root, elbow, t * 2f + 0.1f) : lerp(elbow, wrist, t * 2f - 1f);
            limb(a, new float[]{a[0] - 0.04f, a[1] + 0.17f}, 0.028f, 0.001f, spike);
        }
        limb(wrist, new float[]{0.98f, 0.76f}, 0.036f, 0.001f, spike);
        knuckle(elbow, 0.092f, boneColor);
        knuckle(wrist, 0.084f, boneColor);
        for (float[] t : tips) claw(wrist, t, 0.11f, spike);
        // łuski na ramieniu
        for (int i = 0; i < 14; i++) {
            float t = i / 14f;
            float[] a = t < 0.5f ? lerp(root, elbow, t * 2f) : lerp(elbow, wrist, t * 2f - 1f);
            int c = Quads.mix(skin, i % 2 == 0 ? 0xFFFFFF : 0x000000, 0.20f);
            for (float z = -0.030f; z <= 0.031f; z += 0.060f) {
                q.quad(at(a[0] - 0.040f, a[1], z), at(a[0], a[1] + 0.034f, z), at(a[0] + 0.040f, a[1], z),
                        at(a[0], a[1] - 0.060f, z), c);
            }
        }
    }

    static float[] lerp(float[] a, float[] b, float t) {
        return new float[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t};
    }

    // ---------------------------------------------------------------- motyl

    static void butterfly(int main, int edge) {
        // górny płat i mniejszy dolny, każdy z ciemną obwódką i jasnymi plamkami
        lobe(new float[][]{{0.04f, 0.04f}, {0.36f, 0.52f}, {0.78f, 0.82f}, {1.14f, 0.80f}, {1.18f, 0.48f},
                {0.98f, 0.14f}, {0.55f, -0.02f}, {0.06f, -0.04f}}, main, edge, 0f);
        lobe(new float[][]{{0.05f, -0.06f}, {0.50f, -0.08f}, {0.80f, -0.28f}, {0.76f, -0.58f}, {0.50f, -0.72f},
                {0.28f, -0.56f}, {0.08f, -0.26f}}, main, edge, 0.008f);
        if (side > 0) {                                     // drugi raz niepotrzebny: ciałko jest wspólne
            float[][] body = new float[9][];
            for (int i = 0; i < 9; i++) {
                float t = i / 8f;
                float[] p = at(-0.07f, 0.16f - 0.50f * t, 0.012f);
                body[i] = new float[]{0f, p[1], p[2], size * (0.018f + 0.020f * (float) Math.sin(Math.PI * t) * (i % 2 == 0 ? 1f : 0.82f))};
            }
            q.tube(body, 8, Quads.mix(edge, 0xFFFFFF, 0.12f), edge);
            q.ball(0f, body[0][1] - 0.02f * size, body[0][2], 0.032f * size, 0.032f * size, 0.032f * size, edge);
            for (int s = -1; s <= 1; s += 2) {
                float x = s * 0.10f * size, y = body[0][1] - 0.20f * size, z = body[0][2] + 0.04f * size;
                q.tube(new float[][]{{0f, body[0][1] - 0.03f * size, body[0][2], 0.006f * size},
                        {x * 0.5f, y + 0.04f * size, z, 0.004f * size}, {x, y, z, 0.004f * size}}, 4, edge, edge);
                q.ball(x, y, z, 0.014f * size, 0.014f * size, 0.014f * size, main);
            }
        }
    }

    static void lobe(float[][] pts, int main, int edge, float w) {
        float cu = 0, cv = 0;
        for (float[] p : pts) {
            cu += p[0];
            cv += p[1];
        }
        cu /= pts.length;
        cv /= pts.length;
        float[] center = {cu, cv};
        int light = Quads.mix(main, 0xFFFFFF, 0.45f);
        for (int i = 0; i < pts.length; i++) {
            float[] a = pts[i], b = pts[(i + 1) % pts.length];
            float[] ia = lerp(center, a, 0.80f), ib = lerp(center, b, 0.80f);
            float[] ha = lerp(center, a, 0.40f), hb = lerp(center, b, 0.40f);
            flat(center, ha, hb, center, w, Quads.mix(main, 0, 0.35f), light);
            float[] ma = lerp(center, a, 0.62f), mb = lerp(center, b, 0.62f);
            flat(ha, ma, mb, hb, w, light, main);
            flat(ma, ia, ib, mb, w, main, Quads.mix(main, 0, 0.22f));
            flat(ia, a, b, ib, w, edge, edge);
            strip(center, ia, 0.008f, 0.003f, w + 0.008f, edge);          // żyłki
            strip(center, ia, 0.008f, 0.003f, w - 0.008f, edge);
            dot(lerp(center, lerp(a, b, 0.5f), 0.90f), 0.028f, w, 0xFFFFFF);
            dot(lerp(center, a, 0.91f), 0.014f, w, Quads.mix(main, 0xFFFFFF, 0.6f));
            strip(ia, ib, 0.006f, 0.006f, w + 0.0095f, Quads.mix(main, 0xFFFFFF, 0.3f));
            strip(center, lerp(ia, ib, 0.5f), 0.004f, 0.001f, w + 0.0085f, Quads.mix(edge, main, 0.35f));
            dot(lerp(center, lerp(a, b, 0.5f), 0.68f), 0.016f, w, Quads.mix(main, 0xFFFFFF, 0.75f));
        }
    }

    /** Czworokąt na płaszczyźnie skrzydła: a, d w jednym kolorze, b, c w drugim. */
    static void flat(float[] a, float[] b, float[] c, float[] d, float w, int inner, int outer) {
        q.quad(at(a[0], a[1], w), at(b[0], b[1], w), at(c[0], c[1], w), at(d[0], d[1], w), inner, outer, outer, inner, 1f);
    }

    static void dot(float[] p, float r, float w, int color) {
        for (int s = -1; s <= 1; s += 2) {
            float z = w + 0.009f * s;
            q.quad(at(p[0] - r, p[1], z), at(p[0], p[1] + r, z), at(p[0] + r, p[1], z), at(p[0], p[1] - r, z), color);
        }
    }

    // ---------------------------------------------------------------- wróżka

    static void fairy(int near, int far) {
        petal(rad(48f), 1.15f, 0.40f, near, far, 0f);
        petal(rad(10f), 0.92f, 0.30f, near, far, 0.006f);
        petal(rad(-34f), 0.70f, 0.24f, near, far, 0.012f);
        for (int i = 0; i < 18; i++) {
            float tw = (float) Math.sin(time * 4f + i * 1.9f);
            if (tw < 0f) continue;
            float dir = rad(i % 3 == 0 ? 48f : i % 3 == 1 ? 10f : -34f), d = 0.25f + 0.045f * i;
            float[] p = {(float) Math.cos(dir) * d, (float) Math.sin(dir) * d + 0.07f * (float) Math.sin(i * 3.3f)};
            sparkle(p, 0.045f * tw, 0.03f, i % 2 == 0 ? 0xFFFFFF : far);
        }
    }

    static void petal(float dir, float len, float width, int near, int far, float w) {
        float du = (float) Math.cos(dir), dv = (float) Math.sin(dir), pu = -dv, pv = du;
        final int n = 10;
        float[] pl = null, pm = null, pr = null;
        int pc = 0;
        for (int i = 0; i <= n; i++) {
            float t = i / (float) n;
            float half = width * 0.5f * (float) Math.sin(Math.PI * Math.min(0.98f, 0.04f + t * 0.94f));
            float cu = 0.02f + du * len * t, cv = dv * len * t;
            float[] l = {cu + pu * half, cv + pv * half}, m = {cu, cv}, r = {cu - pu * half, cv - pv * half};
            int col = Quads.mix(near, far, t);
            if (i > 0) {
                q.quad(at(pl[0], pl[1], w), at(l[0], l[1], w), at(m[0], m[1], w), at(pm[0], pm[1], w), pc, col, col, pc, 0.8f);
                q.quad(at(pm[0], pm[1], w), at(m[0], m[1], w), at(r[0], r[1], w), at(pr[0], pr[1], w), pc, col, col, pc, 0.8f);
                strip(pl, l, 0.008f, 0.008f, w, 0xFFFFFF);
                strip(pr, r, 0.008f, 0.008f, w, 0xFFFFFF);
                strip(pm, m, 0.005f, 0.005f, w + 0.004f, 0xFFFFFF);
                if (i % 2 == 0 && i < n) {
                    strip(pm, l, 0.003f, 0.002f, w + 0.004f, 0xFFFFFF);
                    strip(pm, r, 0.003f, 0.002f, w + 0.004f, 0xFFFFFF);
                }
            }
            pl = l;
            pm = m;
            pr = r;
            pc = col;
        }
    }

    /** Czteroramienna gwiazdka. */
    static void sparkle(float[] p, float r, float w, int color) {
        for (float z = -w; z <= w + 0.001f; z += 2f * w) {
            q.quad(at(p[0] - r, p[1], z), at(p[0], p[1] + r * 0.22f, z), at(p[0] + r, p[1], z), at(p[0], p[1] - r * 0.22f, z), color);
            q.quad(at(p[0], p[1] - r, z), at(p[0] - r * 0.22f, p[1], z), at(p[0], p[1] + r, z), at(p[0] + r * 0.22f, p[1], z), color);
        }
    }

    // ---------------------------------------------------------------- mechaniczne

    static final float[][] ARM = {{0f, 0f}, {0.40f, 0.36f}, {0.86f, 0.52f}};

    static float[] arm(float t) {
        return t < 0.5f ? lerp(ARM[0], ARM[1], t * 2f) : lerp(ARM[1], ARM[2], t * 2f - 1f);
    }

    static float[] bladeEnd(int i) {
        float k = i / 7f;
        float[] base = arm(0.12f + 0.88f * k);
        float dir = rad(-92f + 100f * k * k);
        float len = 0.48f + 0.34f * k;
        return new float[]{base[0] + (float) Math.cos(dir) * len, base[1] + (float) Math.sin(dir) * len};
    }

    static void mech(int metal, int glow) {
        q.metal = true;
        for (int i = 0; i < 8; i++) {
            float[] base = arm(0.12f + 0.88f * i / 7f), end = bladeEnd(i);
            float[] mid = lerp(base, end, 0.72f);
            float w = 0.003f * i - 0.012f;
            int col = Quads.mix(metal, 0x000000, i % 2 == 0 ? 0.05f : 0.20f);
            strip(base, mid, 0.030f, 0.062f, w, col);
            strip(mid, end, 0.062f, 0.002f, w, Quads.mix(col, 0xFFFFFF, 0.25f));
            for (float z = -0.004f; z <= 0.005f; z += 0.008f) {
                float nx = -(end[1] - base[1]), ny = end[0] - base[0];
                float l = (float) Math.sqrt(nx * nx + ny * ny);
                nx /= l;
                ny /= l;
                for (int e = -1; e <= 1; e += 2) {           // jasna i ciemna krawędź płyty
                    float[] a0 = {base[0] + nx * 0.028f * e, base[1] + ny * 0.028f * e};
                    float[] a1 = {mid[0] + nx * 0.058f * e, mid[1] + ny * 0.058f * e};
                    int edge = e > 0 ? Quads.mix(col, 0xFFFFFF, 0.5f) : Quads.shade(col, 0.6f);
                    strip(a0, a1, 0.005f, 0.005f, w + z, edge);
                    strip(a1, end, 0.005f, 0.001f, w + z, edge);
                }
                for (float t : new float[]{0.18f, 0.55f}) dot(lerp(base, end, t), 0.013f, w + z, Quads.shade(metal, 0.45f));
            }
        }
        int dark = Quads.mix(metal, 0x000000, 0.55f);
        limb(ARM[0], ARM[1], 0.070f, 0.052f, dark);
        limb(ARM[1], ARM[2], 0.052f, 0.034f, dark);
        piston(new float[]{0.08f, -0.10f}, arm(0.34f), metal);
        piston(new float[]{0.30f, 0.14f}, arm(0.74f), metal);
        for (float[] joint : ARM) {
            dot(joint, 0.085f, 0.014f, metal);
        }
    }

    static void mechLights(int glow) {
        float pulse = 0.5f + 0.5f * (float) Math.sin(time * 3f);
        int col = Quads.mix(glow, 0xFFFFFF, 0.35f * pulse);
        for (int i = 0; i < 8; i++) {
            float[] base = arm(0.12f + 0.88f * i / 7f), end = bladeEnd(i);
            strip(lerp(base, end, 0.16f), lerp(base, end, 0.74f), 0.010f, 0.010f, 0.003f * i - 0.012f + 0.006f, col);
            strip(lerp(base, end, 0.16f), lerp(base, end, 0.74f), 0.010f, 0.010f, 0.003f * i - 0.012f - 0.006f, col);
        }
        for (float[] joint : ARM) dot(joint, 0.035f, 0.022f, col);
    }

    // ---------------------------------------------------------------- ogniste

    static void fire(int core, int tip) {
        for (int row = 0; row < 2; row++) {
            int n = row == 0 ? 14 : 12;
            for (int i = 0; i < n; i++) {
                float k = i / (float) (n - 1);
                float[] b = bone(0.03f + 0.95f * k);
                float flick = (float) Math.sin(time * 7f + i * 2.3f + row * 1.7f);
                float dir = rad(-96f + 110f * k * k) + 0.10f * flick;
                float len = (row == 0 ? 0.48f + 0.30f * k : 0.28f + 0.12f * k) * (1f + 0.14f * flick);
                int mid = row == 0 ? Quads.mix(core, tip, 0.45f) : Quads.mix(core, 0xFFFFFF, 0.25f);
                feather(b[0], b[1], dir, len, row == 0 ? 0.13f : 0.10f, 0.014f * row - 0.001f * i,
                        Quads.mix(core, 0xFFFFFF, 0.4f), mid, row == 0 ? tip : core);
            }
        }
        for (int i = 0; i < 10; i++) {                      // rozżarzony rdzeń przy ramieniu
            float k = i / 9f;
            float[] b = bone(0.04f + 0.86f * k);
            float flick = (float) Math.sin(time * 11f + i * 1.3f);
            feather(b[0], b[1] + 0.03f, rad(-80f + 80f * k) + 0.14f * flick, 0.15f + 0.04f * flick, 0.070f, 0.034f,
                    0xFFFFFF, Quads.mix(core, 0xFFFFFF, 0.55f), core);
        }
        for (int i = 0; i < 16; i++) {                      // iskry unoszące się nad skrzydłem
            float life = (time * 0.8f + i * 0.618f) % 1f;
            float[] b = bone(((i * 7) % 16) / 15f);
            dot(new float[]{b[0] + 0.06f * (float) Math.sin(life * 6f + i), b[1] - 0.25f + life * 0.65f},
                    0.022f * (1f - life), 0.01f, Quads.mix(core, tip, life));
        }
    }

    // ---------------------------------------------------------------- zębate (steampunk)

    /** Tłok: ciemny cylinder i jaśniejsze tłoczysko. */
    static void piston(float[] a, float[] b, int metal) {
        float[] m = lerp(a, b, 0.55f);
        limb(a, m, 0.030f, 0.030f, Quads.shade(metal, 0.5f));
        limb(m, b, 0.014f, 0.014f, Quads.mix(metal, 0xFFFFFF, 0.45f));
        knuckle(a, 0.034f, Quads.shade(metal, 0.7f));
        knuckle(m, 0.034f, Quads.shade(metal, 0.7f));
        knuckle(b, 0.028f, Quads.shade(metal, 0.7f));
    }

    /** Koło zębate o promieniu r, obrócone o angle; z = warstwa w głąb. */
    static void gear(float u, float v, float r, int teeth, float angle, float z, int color) {
        float t = 0.018f;                                   // połowa grubości
        int n = teeth * 4;
        int light = Quads.mix(color, 0xFFFFFF, 0.30f), dark = Quads.shade(color, 0.55f);
        float[] ou = new float[n + 1], ov = new float[n + 1];
        for (int i = 0; i <= n; i++) {
            double a = angle + i * Math.PI * 2 / n;
            float rr = (i % 4 == 1 || i % 4 == 2) ? r * 1.20f : r * 0.98f;
            ou[i] = (float) Math.cos(a) * rr;
            ov[i] = (float) Math.sin(a) * rr;
        }
        float ri = r * 0.70f, rh = r * 0.28f;
        for (int i = 0; i < n; i++) {
            double a0 = angle + i * Math.PI * 2 / n, a1 = angle + (i + 1) * Math.PI * 2 / n;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            int shade = c0 * 0.4f + s0 > 0 ? light : color;
            for (int f = -1; f <= 1; f += 2) {
                float zz = z + t * f;
                q.quad(at(u + ou[i], v + ov[i], zz), at(u + ou[i + 1], v + ov[i + 1], zz), at(u + c1 * ri, v + s1 * ri, zz),
                        at(u + c0 * ri, v + s0 * ri, zz), shade, shade, color, color, 1f);
                q.quad(at(u + c0 * ri, v + s0 * ri, zz + 0.002f * f), at(u + c1 * ri, v + s1 * ri, zz + 0.002f * f),
                        at(u + c1 * ri * 0.86f, v + s1 * ri * 0.86f, zz + 0.002f * f),
                        at(u + c0 * ri * 0.86f, v + s0 * ri * 0.86f, zz + 0.002f * f), dark);
            }
            // bok zęba = widoczna grubość
            q.quad(at(u + ou[i], v + ov[i], z - t), at(u + ou[i + 1], v + ov[i + 1], z - t),
                    at(u + ou[i + 1], v + ov[i + 1], z + t), at(u + ou[i], v + ov[i], z + t), dark);
        }
        for (int k = 0; k < 5; k++) {                       // szprychy
            float a = angle + k * 1.2566f;
            float c = (float) Math.cos(a), s = (float) Math.sin(a);
            for (int f = -1; f <= 1; f += 2) {
                float[] p0 = {u + c * rh, v + s * rh}, p1 = {u + c * ri * 0.92f, v + s * ri * 0.92f};
                strip(p0, p1, r * 0.085f, r * 0.065f, z + t * 0.7f * f, color);
            }
        }
        float[] hub = {u, v};
        for (int f = -1; f <= 1; f += 2) {
            disc(hub, rh * 1.25f, z + (t + 0.004f) * f, light);
            disc(hub, rh * 0.55f, z + (t + 0.008f) * f, dark);
        }
    }

    static void disc(float[] p, float r, float z, int color) {
        for (int i = 0; i < 10; i++) {
            double a0 = i * Math.PI / 5, a1 = (i + 1) * Math.PI / 5;
            float[] c = at(p[0], p[1], z);
            q.quad(c, at(p[0] + r * (float) Math.cos(a0), p[1] + r * (float) Math.sin(a0), z),
                    at(p[0] + r * (float) Math.cos(a1), p[1] + r * (float) Math.sin(a1), z), c, color);
        }
    }

    static void gears(int brass, int copper) {
        q.metal = true;
        float spin = time * 2.2f;
        int iron = Quads.mix(Quads.shade(brass, 0.45f), 0x404048, 0.5f);
        // mosiężne "pióra": żebrowane ostrza z nitami
        for (int i = 0; i < 9; i++) {
            float k = i / 8f;
            float[] base = arm(0.14f + 0.86f * k);
            float dir = rad(-94f + 104f * k * k);
            float len = 0.46f + 0.36f * k;
            float du = (float) Math.cos(dir), dv = (float) Math.sin(dir);
            float[] end = {base[0] + du * len, base[1] + dv * len};
            float[] mid = lerp(base, end, 0.80f);
            float z = -0.030f - 0.003f * i;
            int plate = i % 2 == 0 ? copper : Quads.mix(copper, brass, 0.45f);
            strip(base, mid, 0.026f, 0.052f, z, plate);
            strip(mid, end, 0.052f, 0.004f, z, Quads.mix(plate, 0xFFFFFF, 0.18f));
            for (float f = -0.006f; f <= 0.007f; f += 0.012f) {
                strip(base, lerp(base, end, 0.94f), 0.007f, 0.003f, z + f, brass);
                for (int r = 1; r <= 3; r++) {
                    float[] p = lerp(base, end, 0.22f * r);
                    strip(new float[]{p[0] + dv * 0.040f, p[1] - du * 0.040f}, new float[]{p[0] - dv * 0.040f, p[1] + du * 0.040f},
                            0.005f, 0.005f, z + f, Quads.shade(plate, 0.6f));
                    dot(p, 0.012f, z + f, Quads.mix(brass, 0xFFFFFF, 0.55f));
                }
            }
        }
        // ramię z dwóch prętów i poprzeczek
        for (float off = -0.040f; off <= 0.041f; off += 0.080f) {
            limb(new float[]{ARM[0][0], ARM[0][1] + off}, new float[]{ARM[1][0], ARM[1][1] + off}, 0.020f, 0.018f, brass);
            limb(new float[]{ARM[1][0], ARM[1][1] + off}, new float[]{ARM[2][0], ARM[2][1] + off * 0.4f}, 0.018f, 0.012f, brass);
        }
        for (int i = 1; i < 8; i++) {
            float[] p = arm(i / 8f), n = arm(i / 8f + 0.07f);
            limb(new float[]{p[0], p[1] - 0.038f}, new float[]{n[0], n[1] + 0.034f}, 0.008f, 0.008f, iron);
        }
        piston(new float[]{0.07f, -0.14f}, arm(0.36f), brass);
        piston(new float[]{0.34f, 0.10f}, arm(0.78f), brass);
        // zazębione koła: sąsiednie kręcą się w przeciwne strony
        gear(0.02f, 0.02f, 0.135f, 12, spin, 0.040f, brass);
        gear(0.19f, -0.07f, 0.078f, 8, -spin * 1.5f + 0.2f, 0.044f, copper);
        gear(ARM[1][0], ARM[1][1], 0.165f, 14, -spin * 0.8f, 0.048f, copper);
        gear(ARM[1][0] + 0.16f, ARM[1][1] - 0.13f, 0.074f, 8, spin * 1.7f, 0.054f, brass);
        gear(ARM[1][0] - 0.14f, ARM[1][1] - 0.15f, 0.058f, 7, spin * 2.2f, 0.040f, iron);
        gear(ARM[2][0], ARM[2][1], 0.100f, 10, spin * 1.25f, 0.046f, brass);
        gear(arm(0.75f)[0], arm(0.75f)[1] - 0.10f, 0.055f, 7, -spin * 2.3f, 0.050f, iron);
        // para z zaworu przy nasadzie
        for (int i = 0; i < 5; i++) {
            float life = (time * 0.9f + i * 0.2f) % 1f;
            float r = 0.018f + 0.055f * life;
            float[] p = {0.10f + 0.10f * life + 0.02f * (float) Math.sin(i * 4f), 0.16f + 0.40f * life};
            for (int s = 0; s < 8; s++) {
                double a0 = s * Math.PI / 4, a1 = (s + 1) * Math.PI / 4;
                float[] c = at(p[0], p[1], 0.07f);
                q.quad(c, at(p[0] + r * (float) Math.cos(a0), p[1] + r * (float) Math.sin(a0), 0.07f),
                        at(p[0] + r * (float) Math.cos(a1), p[1] + r * (float) Math.sin(a1), 0.07f), c,
                        0xF0F0F0, 0xF0F0F0, 0xF0F0F0, 0xF0F0F0, 0.45f * (1f - life));
            }
        }
    }

    // ---------------------------------------------------------------- lodowy smok

    static void ice(int pale, int blue, float age) {
        float[] root = {0f, 0f}, elbow = {0.40f, 0.44f}, wrist = {0.86f, 0.54f};
        float[][] tips = {{1.66f, 0.82f}, {1.66f, 0.18f}, {1.32f, -0.32f}, {0.82f, -0.54f}};
        float[] inner = {0.08f, -0.40f};
        // każdy płat błony: {środek, a, b}
        float[][][] sails = {{wrist, tips[0], tips[1]}, {wrist, tips[1], tips[2]}, {wrist, tips[2], tips[3]},
                {wrist, tips[3], inner}, {wrist, inner, root}, {elbow, wrist, root}};

        q.metal = false;
        int deep = Quads.shade(blue, 0.82f), frost = Quads.mix(pale, blue, 0.30f);
        for (float[][] m : sails) membrane(m[0], m[1], m[2], deep, frost);
        q.metal = true;
        for (int i = 0; i < 4; i++) scales(sails[i], pale, blue);

        // kości: granatowe z jasnym grzbietem
        int boneColor = Quads.shade(blue, 0.62f);
        limb(root, elbow, 0.090f, 0.068f, boneColor);
        limb(elbow, wrist, 0.068f, 0.052f, boneColor);
        for (float[] t : tips) {
            limb(wrist, t, 0.036f, 0.005f, boneColor);
            claw(wrist, t, 0.12f, Quads.mix(pale, 0xFFFFFF, 0.6f));
        }
        knuckle(elbow, 0.096f, blue);
        knuckle(wrist, 0.090f, blue);
        armScales(root, elbow, wrist, pale, blue);

        // lodowe kryształy na grzbiecie ramienia
        for (int i = 0; i < 8; i++) {
            float t = (i + 0.5f) / 8f;
            float[] a = t < 0.5f ? lerp(root, elbow, t * 2f) : lerp(elbow, wrist, t * 2f - 1f);
            float h = i % 2 == 0 ? 0.24f : 0.13f;
            float[] from = at(a[0], a[1] + 0.02f, 0f), to = at(a[0] - 0.05f, a[1] + h, 0f);
            q.tube(new float[][]{{from[0], from[1], from[2], 0.030f * size}, {to[0], to[1], to[2], 0.001f}}, 5,
                    pale, 0xFFFFFF);
        }

        // sople: duże na końcach palców i w wycięciach, małe wzdłuż dolnych krawędzi
        for (int i = 1; i < 4; i++) icicle(tips[i], 0.34f - 0.02f * i, 0.040f, pale);
        icicle(inner, 0.24f, 0.034f, pale);
        for (int k = 1; k < 5; k++) {                        // płaty 1..4 tworzą dolny brzeg
            float[][] m = sails[k];
            for (int i = 1; i < 8; i++) {
                float[] e = edge(m, i / 8f);
                boolean big = i == 4;
                float len = big ? 0.22f : 0.06f + 0.035f * ((i * 3 + k) % 3);
                icicle(e, len, big ? 0.028f : 0.014f, i % 2 == 0 ? pale : Quads.mix(pale, 0xFFFFFF, 0.45f));
            }
        }

        snow(sails, age);
    }

    /** Punkt na wyciętej dolnej krawędzi płata (ten sam wzór co w membrane). */
    static float[] edge(float[][] m, float t) {
        float scallop = 0.17f * (float) Math.sin(Math.PI * t);
        float[] e = lerp(m[1], m[2], t);
        return lerp(e, m[0], scallop);
    }

    /** Sopel wisi zawsze w dół, niezależnie od ustawienia skrzydła. */
    static void icicle(float[] p, float len, float radius, int color) {
        float[] a = at(p[0], p[1], 0f);
        float l = len * size, r = radius * size;
        q.tube(new float[][]{{a[0], a[1] - 0.01f, a[2], r}, {a[0], a[1] + l * 0.45f, a[2], r * 0.55f},
                {a[0], a[1] + l, a[2], 0.001f}}, len > 0.15f ? 7 : 5, color, 0xFFFFFF);
    }

    /** Łuski na błonie: zachodzące na siebie tarczki skierowane od nadgarstka, z jasnym czubkiem. */
    static void scales(float[][] m, int pale, int blue) {
        for (int row = 0; row < 5; row++) {
            float r0 = 0.16f + 0.13f * row;
            int n = 3 + row;
            for (int i = 0; i < n; i++) {
                float t = (i + (row % 2 == 0 ? 0.35f : 0.65f)) / n;
                float[] e = edge(m, t);
                float dt = 0.46f / n;
                float[] base = lerp(m[0], e, r0), tip = lerp(m[0], e, r0 + 0.17f);
                float[] left = lerp(m[0], edge(m, Math.max(0f, t - dt)), r0 + 0.07f);
                float[] right = lerp(m[0], edge(m, Math.min(1f, t + dt)), r0 + 0.07f);
                int col = Quads.mix(blue, pale, 0.30f + row * 0.12f + (i % 2) * 0.15f);
                int rim = Quads.mix(col, 0xFFFFFF, 0.80f), shadow = Quads.shade(col, 0.78f);
                // każdy róg dostaje wypukłość błony w swoim miejscu, żeby łuska nie chowała się pod nią
                float zb = billow(t, r0), zl = billow(t - dt, r0 + 0.07f), zt = billow(t, r0 + 0.17f),
                        zr = billow(t + dt, r0 + 0.07f);
                for (int f = -1; f <= 1; f += 2) {
                    float o = 0.012f * f;
                    q.quad(at(base[0], base[1], zb + o), at(left[0], left[1], zl + o), at(tip[0], tip[1], zt + o * 1.4f),
                            at(right[0], right[1], zr + o), shadow, col, rim, col, 1f);
                }
            }
        }
    }

    static float billow(float t, float r) {
        return 0.045f * (float) Math.sin(Math.PI * Math.max(0f, Math.min(1f, t))) * r;
    }

    /** Gęste łuski wzdłuż ramienia, dwa rzędy po obu stronach. */
    static void armScales(float[] root, float[] elbow, float[] wrist, int pale, int blue) {
        for (int i = 1; i < 22; i++) {
            float t = i / 22f;
            float[] a = t < 0.5f ? lerp(root, elbow, t * 2f) : lerp(elbow, wrist, t * 2f - 1f);
            for (int row = 0; row < 2; row++) {
                float v = a[1] + (row == 0 ? 0.028f : -0.030f);
                float u = a[0] + row * 0.022f;
                int col = Quads.mix(blue, pale, ((i + row) % 3) * 0.3f);
                for (int f = -1; f <= 1; f += 2) {
                    float z = (0.026f + 0.004f * row) * f;
                    q.quad(at(u - 0.036f, v, z), at(u, v + 0.030f, z), at(u + 0.036f, v, z), at(u, v - 0.058f, z + 0.004f * f),
                            col, Quads.mix(col, 0xFFFFFF, 0.45f), col, Quads.shade(col, 0.75f), 1f);
                }
            }
        }
    }

    /** Co ok. 5 sekund ze skrzydeł sypie się śnieg przez ok. 3 sekundy. */
    static void snow(float[][][] sails, float age) {
        float cycle = (age / 100f) % 1f;                     // 100 ticków = 5 s
        for (int i = 0; i < 28; i++) {
            float start = (i * 0.618f) % 1f * 0.32f;         // płatki odrywają się po kolei
            float life = (cycle - start) / 0.40f;
            if (life < 0f || life > 1f) continue;
            float[] p = edge(sails[1 + (i % 4)], (i * 0.377f) % 1f);
            float[] a = at(p[0], p[1], 0f);
            float x = a[0] + 0.07f * (float) Math.sin(life * 7f + i);
            float y = a[1] + life * life * 0.55f + life * 0.55f;
            float z = a[2] + 0.06f * (float) Math.cos(life * 5f + i * 2f);
            float r = (0.016f + 0.012f * (i % 3)) * size * (life > 0.75f ? (1f - life) * 4f : 1f);
            flake(x, y, z, r, life * 4f + i);
        }
    }

    /** Sześcioramienny płatek śniegu. */
    static void flake(float x, float y, float z, float r, float spin) {
        for (int k = 0; k < 3; k++) {
            float a = spin + k * 1.0472f;
            float dx = (float) Math.cos(a) * r, dy = (float) Math.sin(a) * r;
            float nx = -dy * 0.16f, ny = dx * 0.16f;
            q.quad(new float[]{x - dx, y - dy, z}, new float[]{x + nx, y + ny, z}, new float[]{x + dx, y + dy, z},
                    new float[]{x - nx, y - ny, z}, 0xF6FCFF);
        }
    }

    // ---------------------------------------------------------------- elektryczny smok

    static final float[] E_ROOT = {0f, 0f}, E_ELBOW = {0.44f, 0.40f}, E_WRIST = {0.90f, 0.58f},
            E_INNER = {0.10f, -0.46f};
    static final float[][] E_TIPS = {{1.84f, 0.70f}, {1.74f, 0.04f}, {1.36f, -0.46f}, {0.82f, -0.66f}};

    static float[][][] electricSails() {
        float[] w = E_WRIST;
        return new float[][][]{{w, E_TIPS[0], E_TIPS[1]}, {w, E_TIPS[1], E_TIPS[2]}, {w, E_TIPS[2], E_TIPS[3]},
                {w, E_TIPS[3], E_INNER}, {w, E_INNER, E_ROOT}, {E_ELBOW, w, E_ROOT}};
    }

    static void electric(int purple, int bolt) {
        float[][][] sails = electricSails();
        int dark = Quads.shade(purple, 0.55f), bright = Quads.mix(purple, 0xB070FF, 0.35f);
        int horn = 0xA9A6B8, hornLight = 0xD8D6E4;

        q.metal = false;
        for (float[][] m : sails) membrane(m[0], m[1], m[2], bright, Quads.shade(purple, 0.80f));
        q.metal = true;
        for (int i = 0; i < 5; i++) scales(sails[i], Quads.mix(purple, bolt, 0.25f), dark);

        // grube, "kanciaste" kości jak w modzie
        limb(E_ROOT, E_ELBOW, 0.110f, 0.085f, dark);
        limb(E_ELBOW, E_WRIST, 0.085f, 0.064f, dark);
        for (float[] t : E_TIPS) {
            float[] mid = {(E_WRIST[0] + t[0]) / 2f, (E_WRIST[1] + t[1]) / 2f + 0.07f};
            limb(E_WRIST, mid, 0.046f, 0.032f, dark);
            limb(mid, t, 0.032f, 0.008f, dark);
            knuckle(mid, 0.044f, purple);
            claw(mid, t, 0.13f, horn);
        }
        knuckle(E_ELBOW, 0.115f, purple);
        knuckle(E_WRIST, 0.108f, purple);
        armScales(E_ROOT, E_ELBOW, E_WRIST, Quads.mix(purple, bolt, 0.35f), Quads.shade(purple, 0.75f));

        // szare rogi: rząd kolców na ramieniu i para dużych na nadgarstku
        for (int i = 0; i < 7; i++) {
            float t = (i + 0.5f) / 7f;
            float[] a = t < 0.5f ? lerp(E_ROOT, E_ELBOW, t * 2f) : lerp(E_ELBOW, E_WRIST, t * 2f - 1f);
            spikeHorn(a[0], a[1] + 0.05f, a[0] - 0.10f, a[1] + (i % 2 == 0 ? 0.25f : 0.17f), 0.036f, horn, hornLight);
        }
        spikeHorn(0.90f, 0.62f, 0.98f, 0.98f, 0.055f, horn, hornLight);
        spikeHorn(0.80f, 0.62f, 0.72f, 0.88f, 0.040f, horn, hornLight);
    }

    static void spikeHorn(float u0, float v0, float u1, float v1, float radius, int base, int tip) {
        float[] a = at(u0, v0, 0f), m = at((u0 + u1) / 2f - 0.01f, (v0 + v1) / 2f + 0.02f, 0f), b = at(u1, v1, 0f);
        q.tube(new float[][]{{a[0], a[1], a[2], radius * size}, {m[0], m[1], m[2], radius * 0.6f * size},
                {b[0], b[1], b[2], 0.001f}}, 6, base, tip);
    }

    /** Świecące części: błyskawice po kościach, wyładowania między palcami, żarzące się żyły i iskry. */
    static void electricLights(int bolt, float age) {
        float[][][] sails = electricSails();
        int white = Quads.mix(bolt, 0xFFFFFF, 0.70f);
        int step = (int) (age / 2f);                         // nowy kształt błyskawicy co 2 ticki

        // żyły energii wzdłuż palców, pulsują od nadgarstka na zewnątrz
        for (int i = 0; i < E_TIPS.length; i++) {
            float pulse = (age * 0.04f + i * 0.23f) % 1f;
            float[] mid = {(E_WRIST[0] + E_TIPS[i][0]) / 2f, (E_WRIST[1] + E_TIPS[i][1]) / 2f + 0.07f};
            float[] p = pulse < 0.5f ? lerp(E_WRIST, mid, pulse * 2f) : lerp(mid, E_TIPS[i], pulse * 2f - 1f);
            for (float z = -0.052f; z <= 0.053f; z += 0.104f) {
                strip(E_WRIST, mid, 0.006f, 0.005f, z, bolt);
                strip(mid, E_TIPS[i], 0.005f, 0.001f, z, bolt);
                disc(p, 0.026f, z * 1.1f, white);
            }
        }
        // drobne wyładowania po ramieniu (ciągle migoczą)
        arc(E_ROOT, E_ELBOW, 0.06f, step, 0.007f, white);
        arc(E_ELBOW, E_WRIST, 0.06f, step + 31, 0.007f, white);
        // co ok. 2 sekundy duże wyładowanie przez błonę
        float cycle = age % 40f;
        if (cycle < 12f && ((int) cycle / 2) % 3 != 2) {
            int which = (int) (age / 40f);
            for (int k = 0; k < 2; k++) {
                int i = Math.floorMod(which + k * 2, E_TIPS.length);
                arc(E_WRIST, E_TIPS[i], 0.11f, step + 7 * k, 0.012f, bolt);
                arc(E_WRIST, E_TIPS[i], 0.11f, step + 7 * k, 0.004f, 0xFFFFFF);
                arc(E_TIPS[i], edge(sails[Math.min(i, 3)], 0.5f), 0.08f, step + 13, 0.006f, white);
            }
        }
        // iskry opadające z końcówek
        for (int i = 0; i < 14; i++) {
            float life = (age * 0.035f + i * 0.618f) % 1f;
            float[] from = i % 2 == 0 ? E_TIPS[(i / 2) % E_TIPS.length] : edge(sails[1 + i % 3], (i * 0.29f) % 1f);
            float[] p = {from[0] + 0.07f * (float) Math.sin(i * 2.1f + life * 9f), from[1] - life * 0.45f};
            sparkle(p, 0.036f * (1f - life), 0.02f, i % 3 == 0 ? 0xFFFFFF : bolt);
        }
    }

    /** Zygzak z a do b po obu stronach skrzydła; kształt zależy od "seed". */
    static void arc(float[] a, float[] b, float jitter, int seed, float width, int color) {
        float du = b[0] - a[0], dv = b[1] - a[1];
        float l = (float) Math.sqrt(du * du + dv * dv);
        if (l < 1e-4f) return;
        float nu = -dv / l, nv = du / l;
        float[] prev = a;
        final int n = 8;
        for (int i = 1; i <= n; i++) {
            float t = i / (float) n;
            float off = i == n ? 0f : (noise(seed * 31 + i) - 0.5f) * 2f * jitter;
            float[] p = {a[0] + du * t + nu * off, a[1] + dv * t + nv * off};
            for (float z = -0.066f; z <= 0.067f; z += 0.132f) strip(prev, p, width, width, z, color);
            prev = p;
        }
    }

    static float noise(int n) {
        float x = (float) Math.sin(n * 12.9898) * 43758.547f;
        return x - (float) Math.floor(x);
    }
}
