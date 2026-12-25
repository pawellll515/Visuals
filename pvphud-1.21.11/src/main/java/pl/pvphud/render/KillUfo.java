package pl.pvphud.render;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;

import static pl.pvphud.render.KillMesh.*;

/** Efekt zabójstwa "UFO": spodek zawisa nad ofiarą, zielony promień wciąga ją do środka, po czym UFO znika w błysku. */
public final class KillUfo {
    private KillUfo() {}

    // ---------------- oś czasu (sekundy) ----------------
    private static final float T_ARRIVE = 1.5f;         // spodek zawisa
    private static final float T_BEAM = 1.8f;           // włącza promień
    private static final float T_LIFT = 2.4f;           // ofiara odrywa się od ziemi
    private static final float T_IN = 5.0f;             // ofiara w środku
    private static final float T_BEAM_OFF = 5.1f;
    private static final float T_GO = 5.9f;             // odlot
    private static final float T_FLASH = 6.35f;         // błysk
    static final float T_END = 7.2f;
    static final float T_GONE_BODY = T_IN;

    private static final float HOVER = 4.1f;            // wysokość spodu spodka
    private static final int SEG = 24;

    private static final KillMesh M = new KillMesh();
    private static float time;

    public static void start(Vec3d feet) {
        if (!M.anchor(feet)) return;
        time = 0f;
        KillCrystals.beginBody(feet, KillCrystals.UFO);
    }

    // ---------------- ciało ofiary ----------------

    static float bodyAlpha(float t) {
        return 1f - smooth((t - (T_IN - 0.5f)) / 0.5f);
    }

    /** 0 = stoi na ziemi, 1 = w spodku. */
    private static float rise(float t) {
        float u = clamp01((t - T_LIFT) / (T_IN - T_LIFT));
        return u * u * (1.6f - 0.6f * u);
    }

    static void transformBody(MatrixStack ms, double x, double y, double z, float t) {
        time = t;
        float f = smooth(t / 0.3f);
        ms.translate((M.baseX - x) * f, (M.baseY - y) * f, (M.baseZ - z) * f);
        float u = rise(t);
        float k = smooth((t - T_LIFT) / 0.5f);                                  // płynne oderwanie
        float scale = 1f - 0.65f * smooth((u - 0.7f) / 0.3f);
        ms.translate(0.0, u * (HOVER - 0.9f) + 0.9f + 0.08f * k * Math.sin(t * 4f), 0.0);
        float spin = t > T_LIFT ? (t - T_LIFT) * (t - T_LIFT) * 110f : 0f;       // kręci się coraz szybciej
        ms.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(spin));
        ms.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(k * 14f * (float) Math.sin(t * 3.1f)));
        ms.multiply(RotationAxis.POSITIVE_X.rotationDegrees(k * 12f * (float) Math.sin(t * 2.3f + 1f)));
        ms.scale(scale, scale, scale);
        ms.translate(0.0, -0.9, 0.0);
    }

    /** Patrzy na nadlatujący spodek. */
    static void aimBody(LivingEntityRenderState st) {
        st.bodyYaw = M.yawTo(0f, -1f);
        st.pitch = -60f * smooth((time - 0.7f) / 0.5f);
        st.relativeHeadYaw = 0f;
    }

    /** Po oderwaniu macha rękami i nogami. Wołane z BipedFloatMixin po setAngles. */
    public static void limbs(ModelPart rightArm, ModelPart leftArm, ModelPart rightLeg, ModelPart leftLeg) {
        float k = smooth((time - T_LIFT) / 0.4f);
        float a = (float) Math.sin(time * 11f), b = (float) Math.cos(time * 9f);
        rightArm.roll += k * (1.7f + 0.6f * a);
        leftArm.roll -= k * (1.7f - 0.6f * b);
        rightArm.pitch += k * 0.6f * b;
        leftArm.pitch -= k * 0.6f * a;
        rightLeg.pitch += k * 0.7f * a;
        leftLeg.pitch -= k * 0.7f * a;
        rightLeg.roll += 0.2f * k;
        leftLeg.roll -= 0.2f * k;
    }

    // ---------------- render ----------------

    static void render(WorldRenderContext ctx, float t) {
        MatrixStack ms = ctx.matrices();
        VertexConsumerProvider vcp = ctx.consumers();
        if (ms == null || vcp == null) return;
        M.begin();

        // położenie spodka
        float u = clamp01(t / T_ARRIVE), q = (1f - u) * (1f - u) * (1f - u);
        float f = 16f * q, y = HOVER + 9f * q + 0.1f * (float) Math.sin(t * 3f), z = 10f * q;
        float tiltF = -0.35f * q, tiltZ = 0.24f + 0.03f * (float) Math.sin(t * 2.1f);   // pochylony do kamery: widać kopułę
        if (t > T_BEAM_OFF && t < T_GO) {                                       // "przełknął": trzęsie się
            float s = (float) Math.sin(Math.PI * clamp01((t - T_BEAM_OFF) / 0.55f));
            f += 0.12f * s * (float) Math.sin(t * 45f);
            tiltF += 0.2f * s * (float) Math.sin(t * 22f);
        }
        if (t >= T_GO) {
            float g = clamp01((t - T_GO) / (T_FLASH - T_GO));
            f -= 7f * g * g * g;
            y += 6f * g * g * g;
            z += 14f * g * g * g;
            tiltF += 0.4f * smooth(g * 3f);
        }

        beam(t);
        if (t < T_FLASH) {
            saucer(t, f, y, z, tiltF, tiltZ, smooth(t / 0.2f));
            if (t > T_GO) {                                                      // smuga za odlatującym spodkiem
                for (int i = 1; i < 12; i++) {
                    float g = clamp01((t - i * 0.02f - T_GO) / (T_FLASH - T_GO));
                    float gg = g * g * g;
                    M.orb(-7f * gg, HOVER + 0.4f + 6f * gg, 14f * gg, 0.55f * (1f - i / 12f), 0x8CFFC8, 0.35f * (1f - i / 12f));
                }
            }
        } else {
            flash(t - T_FLASH);
        }
        M.flush(vcp.getBuffer(RenderLayers.debugQuads()), ms.peek().getPositionMatrix());
    }

    /** Punkt spodka: promień, kąt i wysokość nad spodem; z pochyleniem. */
    private static float[] sp(float f, float y, float z, float tf, float tz, float rad, double an, float h) {
        float lf = (float) Math.cos(an) * rad, lz = (float) Math.sin(an) * rad;
        return new float[]{f + lf - h * tf, y + h + lf * tf + lz * tz, z + lz - h * tz};
    }

    private static void saucer(float t, float f, float y, float z, float tf, float tz, float alpha) {
        // profil: {promień, wysokość}, od środka spodu do podstawy kopuły
        float[][] prof = {{0.05f, 0.02f}, {0.55f, 0f}, {0.7f, 0.14f}, {1.5f, 0.28f}, {2.35f, 0.5f}, {2.4f, 0.64f},
                {1.75f, 0.86f}, {1.05f, 1.06f}, {0.92f, 1.14f}};
        int[] col = {0x2A3036, 0x59636E, 0x8E99A6, 0xAEB9C6, 0x6A7380, 0xC9D3DE, 0xB7C1CD, 0x4C5560};
        for (int k = 0; k < prof.length - 1; k++) {
            float[] in = sp(f, y, z, tf, tz, 0, 0, (prof[k][1] + prof[k + 1][1]) / 2 + (k < 4 ? 0.4f : -0.4f));
            for (int i = 0; i < SEG; i++) {
                double a0 = i * Math.PI * 2 / SEG + t * 0.9, a1 = (i + 1) * Math.PI * 2 / SEG + t * 0.9;
                M.face(sp(f, y, z, tf, tz, prof[k][0], a0, prof[k][1]), sp(f, y, z, tf, tz, prof[k][0], a1, prof[k][1]),
                        sp(f, y, z, tf, tz, prof[k + 1][0], a1, prof[k + 1][1]), sp(f, y, z, tf, tz, prof[k + 1][0], a0, prof[k + 1][1]),
                        in, i % 4 == 0 ? shade(col[k], 0.85f) : col[k], alpha, false);
            }
        }
        // światła na obwodzie: biegnące, w trzech kolorach
        for (int i = 0; i < 12; i++) {
            double an = i * Math.PI / 6 + t * 0.9;
            float[] p = sp(f, y, z, tf, tz, 2.45f, an, 0.57f);
            boolean on = ((int) (t * 10f) + i) % 3 != 0;
            int rgb = i % 3 == 0 ? 0xFF4040 : i % 3 == 1 ? 0xFFE23D : 0x40E0FF;
            M.orb(p[0], p[1], p[2], 0.11f, on ? rgb : shade(rgb, 0.4f), alpha);
            if (on) M.orb(p[0], p[1], p[2], 0.23f, rgb, 0.25f * alpha);
        }
        alien(t, f - 1.05f * tf, y + 1.05f, z - 1.05f * tz, alpha);
        // szklana kopuła
        for (int k = 0; k < 4; k++) {
            double b0 = k * Math.PI / 8, b1 = (k + 1) * Math.PI / 8;
            float r0 = 0.92f * (float) Math.cos(b0), r1 = 0.92f * (float) Math.cos(b1);
            float h0 = 1.14f + 0.85f * (float) Math.sin(b0), h1 = 1.14f + 0.85f * (float) Math.sin(b1);
            float[] in = sp(f, y, z, tf, tz, 0, 0, 1.2f);
            for (int i = 0; i < SEG; i += 1) {
                double a0 = i * Math.PI * 2 / SEG, a1 = (i + 1) * Math.PI * 2 / SEG;
                M.face(sp(f, y, z, tf, tz, r0, a0, h0), sp(f, y, z, tf, tz, r0, a1, h0),
                        sp(f, y, z, tf, tz, r1, a1, h1), sp(f, y, z, tf, tz, r1, a0, h1), in,
                        i == 15 || i == 16 ? 0xF2FFFF : 0x8FE9FF, (i == 15 || i == 16 ? 0.45f : 0.22f) * alpha, true);
            }
        }
        // świecący otwór pod spodem
        float glow = 0.35f + 0.65f * smooth((t - T_BEAM + 0.3f) / 0.3f) * (1f - smooth((t - T_BEAM_OFF) / 0.3f));
        float[] e = sp(f, y, z, tf, tz, 0, 0, -0.02f);
        for (int i = 0; i < SEG; i += 2) {
            double a0 = i * Math.PI * 2 / SEG, a1 = (i + 1) * Math.PI * 2 / SEG, a2 = (i + 2) * Math.PI * 2 / SEG;
            M.face(e, sp(f, y, z, tf, tz, 0.55f, a0, -0.02f), sp(f, y, z, tf, tz, 0.55f, a1, -0.02f),
                    sp(f, y, z, tf, tz, 0.55f, a2, -0.02f), null, 0x9CFFB0, glow * alpha, true);
        }
    }

    /** Zielony ludzik w kopule; macha, gdy złapał ofiarę. */
    private static void alien(float t, float f, float y, float z, float alpha) {
        int skin = 0x6BD65A;
        M.tube(new float[][]{{f, y + 0.1f, z, 0.24f}, {f, y + 0.42f, z, 0.11f}}, 8, 0x3A4A66, alpha, false);
        M.tube(new float[][]{{f, y + 0.4f, z, 0.08f}, {f, y + 0.52f, z, 0.24f}, {f, y + 0.68f, z, 0.29f},
                {f, y + 0.82f, z, 0.18f}, {f, y + 0.87f, z, 0.02f}}, 10, skin, alpha, false);
        for (int s = -1; s <= 1; s += 2) {
            M.orb(f + s * 0.12f, y + 0.62f, z - 0.3f, 0.09f, 0x08100A, alpha);
            M.orb(f + s * 0.09f, y + 0.66f, z - 0.33f, 0.022f, 0xFFFFFF, alpha);
        }
        float wave = smooth((t - T_IN - 0.1f) / 0.2f);
        float hx = f + 0.45f + 0.1f * wave * (float) Math.sin(t * 14f);
        M.tube(new float[][]{{f + 0.12f, y + 0.3f, z, 0.05f}, {f + 0.35f, y + 0.25f + 0.2f * wave, z - 0.15f, 0.045f},
                {hx, y + 0.2f + 0.55f * wave, z - 0.25f, 0.04f}}, 5, skin, alpha, false);
        M.orb(hx, y + 0.2f + 0.55f * wave, z - 0.25f, 0.07f, skin, alpha);
    }

    private static void beam(float t) {
        float on = smooth((t - T_BEAM) / 0.3f), off = 1f - smooth((t - T_BEAM_OFF) / 0.25f);
        float a = on * off;
        if (a <= 0.01f) return;
        float top = HOVER, bottom = HOVER * (1f - on);
        float pulse = 1f + 0.05f * (float) Math.sin(t * 14f);
        for (int layer = 0; layer < 2; layer++) {
            float rt = (layer == 0 ? 0.55f : 0.35f) * pulse, rb = (layer == 0 ? 1.35f : 0.85f) * pulse;
            float rlow = rt + (rb - rt) * on;
            for (int i = 0; i < SEG; i++) {
                double a0 = i * Math.PI * 2 / SEG, a1 = (i + 1) * Math.PI * 2 / SEG;
                float al = a * (layer == 0 ? 0.13f : 0.17f) * (1f + 0.35f * (float) Math.sin(a0 * 4 + t * 5f));
                M.face(ring(rlow, a0, bottom), ring(rlow, a1, bottom), ring(rt, a1, top), ring(rt, a0, top),
                        null, layer == 0 ? 0x4CFF6A : 0xC8FFC0, al, true);
            }
        }
        // pierścienie wędrujące w górę
        for (int k = 0; k < 5; k++) {
            float h = ((t * 0.55f + k / 5f) % 1f);
            float y = h * HOVER;
            if (y < bottom) continue;
            float r1 = 1.35f + (0.55f - 1.35f) * h, r0 = r1 - 0.09f;
            for (int i = 0; i < SEG; i++) {
                double a0 = i * Math.PI * 2 / SEG, a1 = (i + 1) * Math.PI * 2 / SEG;
                M.face(ring(r0, a0, y), ring(r1, a0, y), ring(r1, a1, y), ring(r0, a1, y), null, 0xB6FFAE,
                        a * 0.55f * (float) Math.sin(Math.PI * h), true);
            }
        }
        // drobinki i kamyki unoszone przez promień
        for (int i = 0; i < 46; i++) {
            float h = (t * (0.25f + 0.3f * ((i * 0.381f) % 1f)) + i * 0.618f) % 1f;
            double an = i * 2.399 + t * 1.8;
            float rad = (1.25f - 0.8f * h) * (0.3f + 0.7f * ((i * 0.755f) % 1f));
            float y = h * HOVER;
            if (y < bottom) continue;
            boolean rock = i % 3 == 0;
            M.puff((float) Math.cos(an) * rad, y, (float) Math.sin(an) * rad, rock ? 0.045f : 0.022f,
                    rock ? 0x6B5A40 : 0xE4FFD8, a * (rock ? 0.95f : 0.85f) * (1f - h * 0.5f));
        }
        // plama światła na ziemi
        if (on > 0.95f) {
            for (int i = 0; i < SEG; i += 2) {
                double a0 = i * Math.PI * 2 / SEG, a1 = (i + 1) * Math.PI * 2 / SEG, a2 = (i + 2) * Math.PI * 2 / SEG;
                M.face(p(0, 0.02f, 0), ring(1.4f, a0, 0.02f), ring(1.4f, a1, 0.02f), ring(1.4f, a2, 0.02f), null, 0x7CFF80,
                        0.3f * a, true);
            }
        }
    }

    private static float[] ring(float r, double an, float y) {
        return p((float) Math.cos(an) * r, y, (float) Math.sin(an) * r);
    }

    /** Błysk w miejscu, w którym spodek zniknął. */
    private static void flash(float k) {
        float a = 1f - smooth(k / 0.6f);
        if (a <= 0.01f) return;
        float f = -7f, y = HOVER + 6.4f, z = 14f;
        M.orb(f, y, z, 0.6f + 3f * smooth(k / 0.25f), 0xD8FFF0, 0.45f * a);
        M.orb(f, y, z, 0.3f + 1.2f * smooth(k / 0.2f), 0xFFFFFF, a);
        for (int i = 0; i < 12; i++) {
            double an = i * Math.PI / 6;
            float r0 = 1f + 3.5f * smooth(k / 0.5f), r1 = r0 + 2.2f * a;
            float c = (float) Math.cos(an), s = (float) Math.sin(an);
            M.face(p(f + c * r0 - s * 0.09f, y + s * r0 + c * 0.09f, z), p(f + c * r1, y + s * r1, z),
                    p(f + c * r1, y + s * r1, z), p(f + c * r0 + s * 0.09f, y + s * r0 - c * 0.09f, z), null, 0xFFFFFF, a, true);
        }
    }
}
