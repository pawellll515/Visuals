package pl.pvphud.cosmetic;

import pl.pvphud.ModConfig;

/**
 * Kształt skrzydeł. Najpierw punkt na płaskim skrzydle (u = od pleców na bok, v = w górę, w = w tył),
 * potem zgięcie i machnięcie. Im dalej od nasady, tym bardziej opóźniony ruch, więc skrzydło faluje.
 */
final class WingMesh {
    private WingMesh() {}

    private static final float SPAN = 1.25f;       // rozpiętość jednego skrzydła przy 100%

    private static Quads q;
    private static float side, size, sweep, amp, lift, liftAmp, phase, shrink;
    private static float rootX, rootY, rootZ;

    static void draw(Quads quads, ModConfig.Cosmetic c, boolean demon, boolean chestplate) {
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

        for (int s = -1; s <= 1; s += 2) {
            side = s;
            rootX = s * 0.07f;
            rootY = 0.20f - c.offsetY;
            rootZ = (chestplate ? 0.21f : 0.15f) + c.offsetZ;
            if (demon) demon(c.color1 & 0xFFFFFF, c.color2 & 0xFFFFFF);
            else angel(c.color1 & 0xFFFFFF, c.color2 & 0xFFFFFF);
        }
    }

    private static float rad(float deg) {
        return (float) Math.toRadians(deg);
    }

    /** Punkt skrzydła (w jednostkach dla 100%) -> układ tułowia. */
    private static float[] at(float u, float v, float w) {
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
    private static float[] bone(float t) {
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

    private static void angel(int main, int tip) {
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
    private static void feather(float u, float v, float dir, float len, float width, float w,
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
                // dwie połówki z delikatnie różnym odcieniem = widoczna stosina
                q.quad(pl, l, m, pm, Quads.mix(pc, 0, 0.09f), Quads.mix(col[i], 0, 0.09f), col[i], pc, 1f);
                q.quad(pm, m, r, pr, pc, col[i], col[i], pc, 1f);
            }
            pl = l;
            pm = m;
            pr = r;
            pc = col[i];
        }
    }

    /** Płaski pasek (kość) między dwoma punktami skrzydła. */
    private static void strip(float[] a, float[] b, float wa, float wb, float w, int color) {
        float du = b[0] - a[0], dv = b[1] - a[1];
        float l = (float) Math.sqrt(du * du + dv * dv);
        if (l < 1e-5f) return;
        float pu = -dv / l, pv = du / l;
        q.quad(at(a[0] + pu * wa, a[1] + pv * wa, w), at(b[0] + pu * wb, b[1] + pv * wb, w),
                at(b[0] - pu * wb, b[1] - pv * wb, w), at(a[0] - pu * wa, a[1] - pv * wa, w), color);
    }

    // ---------------------------------------------------------------- demon

    private static void demon(int skin, int boneColor) {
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
        // szpon na nadgarstku
        int claw = Quads.mix(boneColor, 0xE8DCC8, 0.6f);
        limb(wrist, new float[]{0.66f, 0.72f}, 0.030f, 0.016f, claw);
        limb(new float[]{0.66f, 0.72f}, new float[]{0.76f, 0.78f}, 0.016f, 0.001f, claw);
    }

    /** Kość widoczna z obu stron skrzydła (dwa paski przed i za błoną). */
    private static void limb(float[] a, float[] b, float wa, float wb, int color) {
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
    private static void membrane(float[] c, float[] a, float[] b, int inner, int outer) {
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
                q.quad(g[i][j], g[i][j + 1], g[i + 1][j + 1], g[i + 1][j], col[j], col[j + 1], col[j + 1], col[j], 1f);
            }
        }
    }
}
