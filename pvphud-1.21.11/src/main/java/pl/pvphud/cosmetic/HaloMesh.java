package pl.pvphud.cosmetic;

import pl.pvphud.ModConfig;

/** Aureola: świecący pierścień nad głową (układ głowy: czubek na y = -0.5), z poświatą i krążącym błyskiem. */
final class HaloMesh {
    private HaloMesh() {}

    private static final int SEG = 40, SIDES = 8;

    /** Punkt torusa: an = dookoła pierścienia, bn = dookoła przekroju. */
    private static float[] point(ModConfig.Cosmetic c, float age, float an, float bn, float tube) {
        float s = c.size;
        float radius = 0.24f * s, r = tube * s;
        float cs = (float) Math.cos(an), sn = (float) Math.sin(an);
        float x = (radius + r * (float) Math.cos(bn)) * cs;
        float z = (radius + r * (float) Math.cos(bn)) * sn;
        float y = r * (float) Math.sin(bn);
        float tilt = (float) Math.toRadians(c.angle);
        float ty = y * (float) Math.cos(tilt) - z * (float) Math.sin(tilt);
        float tz = y * (float) Math.sin(tilt) + z * (float) Math.cos(tilt);
        float bob = 0.025f * c.strength * (float) Math.sin(age * 0.09f * c.speed);
        return new float[]{x, -0.72f - c.offsetY + ty + bob, c.offsetZ + tz};
    }

    private static int color(ModConfig.Cosmetic c, float age, float an) {
        float spark = (float) Math.pow(Math.max(0, Math.cos(an - age * 0.11f * c.speed)), 24);
        float wave = 0.5f + 0.5f * (float) Math.sin(an * 2f + age * 0.05f * c.speed);
        return Quads.mix(Quads.mix(c.color1 & 0xFFFFFF, c.color2 & 0xFFFFFF, wave), 0xFFFFFF, spark);
    }

    static void ring(Quads q, ModConfig.Cosmetic c, float age) {
        torus(q, c, age, 0.032f, 1f);
    }

    static void glow(Quads q, ModConfig.Cosmetic c, float age) {
        torus(q, c, age, 0.058f, 0.22f);
        torus(q, c, age, 0.090f, 0.09f);
    }

    private static void torus(Quads q, ModConfig.Cosmetic c, float age, float tube, float opacity) {
        for (int i = 0; i < SEG; i++) {
            float a0 = i * 6.2832f / SEG, a1 = (i + 1) * 6.2832f / SEG;
            int c0 = color(c, age, a0), c1 = color(c, age, a1);
            for (int j = 0; j < SIDES; j++) {
                float b0 = j * 6.2832f / SIDES, b1 = (j + 1) * 6.2832f / SIDES;
                q.quad(point(c, age, a0, b0, tube), point(c, age, a1, b0, tube),
                        point(c, age, a1, b1, tube), point(c, age, a0, b1, tube), c0, c1, c1, c0, opacity);
            }
        }
    }
}
