package pl.pvphud.render;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.joml.Matrix4f;

import java.util.Arrays;

/**
 * Efekt zabójstwa "Kostka Rubika": za zabitym spada wielka kostka, zza niej wychodzi dwóch agentów, przywiązują go do
 * niej w kształt X i odchodzą. Kostka się obraca warstwami i po kolei odrywa ręce i nogi (bez krwi).
 *
 * Układ: u = poziomo od ofiary "w tył" (od kamery), z = w bok (dodatnie = prawa ręka ofiary), y = w górę od ziemi.
 */
public final class KillCube {
    private KillCube() {}

    // ---------------- oś czasu (sekundy) ----------------
    private static final float T_LAND = 0.9f;
    private static final float T_AGENTS = 1.0f;
    private static final float T_GRAB = 2.4f;       // agenci łapią ofiarę
    private static final float T_PINNED = 3.8f;     // ofiara na ścianie
    private static final float T_TIED = 4.7f;       // przywiązana, agenci odchodzą
    private static final float T_SPIN = 5.7f;       // kostka zaczyna się kręcić
    private static final float[] RIP = {6.45f, 7.25f, 8.05f, 8.85f};    // prawa ręka, lewa noga, lewa ręka, prawa noga
    private static final float T_DROP = 9.5f;       // tułów spada
    private static final float T_FADE = 10.6f;
    static final float T_END = 11.3f;

    private static final float CUBIE = 1.2f;
    private static final float FACE = 1.3f;                 // u przedniej ściany kostki
    private static final float CENTER = FACE + 1.5f * CUBIE;
    private static final float LIFT = 0.9f;                 // na tej wysokości wiszą stopy
    private static final float PIN = FACE - 0.18f;          // u przywiązanej ofiary

    private static double baseX, baseY, baseZ;
    private static float ex, ez, wx, wz;
    private static float time;

    public static void start(Vec3d feet) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (feet == null || mc.world == null || mc.player == null || mc.gameRenderer == null) return;
        double gy = feet.y;
        BlockHitResult down = mc.world.raycast(new RaycastContext(feet.add(0, 0.5, 0), feet.add(0, -12, 0),
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player));
        if (down.getType() != HitResult.Type.MISS) gy = down.getPos().y;
        baseX = feet.x;
        baseY = gy;
        baseZ = feet.z;
        Vec3d cam = mc.gameRenderer.getCamera().getCameraPos();
        double dx = feet.x - cam.x, dz = feet.z - cam.z;       // od kamery do ofiary = "za modelem"
        double dl = Math.sqrt(dx * dx + dz * dz);
        if (dl < 1e-3) {
            dx = 0;
            dz = -1;
        } else {
            dx /= dl;
            dz /= dl;
        }
        ex = (float) dx;
        ez = (float) dz;
        // ofiara patrzy w -e; jej prawa strona to (-e) x up = (ez, 0, -ex)
        wx = ez;
        wz = -ex;
        time = 0f;
        KillCrystals.beginBody(feet, KillCrystals.CUBE);
    }

    // ---------------- ciało ofiary ----------------

    static float bodyAlpha(float t) {
        return 1f - smooth((t - T_FADE) / (T_END - T_FADE));
    }

    private static float carry(float t) {
        return smooth((t - T_GRAB) / (T_PINNED - T_GRAB));
    }

    private static float bodyY(float t) {
        float y = LIFT * carry(t);
        if (t > T_DROP) {
            float k = t - T_DROP;
            y = Math.max(-0.7f, LIFT - 8f * k * k);          // bez nóg: tułów ląduje na ziemi
        }
        return y;
    }

    static void transformBody(MatrixStack ms, double x, double y, double z, float t) {
        time = t;
        float f = smooth(t / 0.3f);
        ms.translate((baseX - x) * f, (baseY - y) * f, (baseZ - z) * f);
        float u = PIN * carry(t) - 0.5f * smooth((t - T_DROP) / 0.5f);
        ms.translate(ex * u, bodyY(t), ez * u);
    }

    static void aimBody(LivingEntityRenderState st) {
        st.bodyYaw = (float) Math.toDegrees(Math.atan2(ex, -ez));
        st.pitch = time > RIP[0] ? 25f : 0f;
        st.relativeHeadYaw = time > T_PINNED && time < RIP[3] ? 18f * (float) Math.sin(time * 7f) : 0f;
    }

    /** Poza X, a potem odrywanie po kolei. Wołane z BipedFloatMixin po setAngles. */
    public static void limbs(ModelPart rightArm, ModelPart leftArm, ModelPart rightLeg, ModelPart leftLeg) {
        float u = carry(time);
        pose(rightArm, 2.35f * u, u);
        pose(leftArm, -2.35f * u, u);
        pose(rightLeg, 0.5f * u, u);
        pose(leftLeg, -0.5f * u, u);
        tear(rightArm, RIP[0], 1f, LIFT + 1.31f);
        tear(leftLeg, RIP[1], -1f, LIFT + 0.7f);
        tear(leftArm, RIP[2], -1f, LIFT + 1.31f);
        tear(rightLeg, RIP[3], 1f, LIFT + 0.7f);
    }

    private static void pose(ModelPart p, float roll, float u) {
        p.pitch *= 1f - u;
        p.yaw *= 1f - u;
        p.roll += (roll - p.roll) * u;
    }

    /** side: +1 = prawa strona ofiary; height = wysokość zawiasu kończyny nad ziemią. */
    private static void tear(ModelPart p, float at, float side, float height) {
        float k = time - at;
        if (k <= 0f) return;
        float fall = height - 0.15f, vy = 1.6f;
        float land = (vy + (float) Math.sqrt(vy * vy + 18f * fall)) / 9f;       // czas upadku
        float q = Math.min(k, land);
        float out = side * (0.35f + 1.5f * q);           // w bok
        float upd = vy * q - 4.5f * q * q;               // w górę
        float front = 1.1f * q;                          // do kamery
        // przestrzeń modelu: -x = prawa strona, -y = góra, -z = przód; 1 blok = 17.07 jednostek
        p.originX -= out * 17.07f;
        p.originY -= upd * 17.07f;
        p.originZ -= front * 17.07f;
        float flat = smooth((k - land * 0.6f) / (land * 0.4f));
        p.roll = p.roll + side * 7f * q * (1f - flat) + (side * 1.57f - p.roll) * flat;
        p.pitch = 5f * q * (1f - flat);
    }

    // ---------------- render ----------------

    private static final int MAXF = 2600;
    private static final float[] V = new float[MAXF * 12];
    private static final int[] C = new int[MAXF];
    private static final long[] KEY = new long[MAXF];
    private static int fn;
    private static float ox, oy, oz;                // pod ofiarą, względem kamery
    private static float alpha;

    // ruchy kostki: oś (0 = bok, 1 = pion, 2 = przód-tył), warstwa -1..1, kierunek
    private static final int[][] MOVES = {
            {2, 1, 1}, {1, 1, 1}, {1, -1, -1}, {0, -1, 1}, {0, 1, -1}, {1, 0, 1}, {2, 1, -1}, {0, 0, 1}, {1, 1, -1}, {2, 0, 1},
    };
    private static final float[] MOVE_AT = {5.75f, 6.25f, 7.05f, 7.85f, 8.65f, 9.3f, 9.75f, 10.15f, 10.5f, 10.85f};
    private static final float MOVE_TIME = 0.4f;

    private static final int[] RED = {0xD11A1A, 0x9B0F12, 0xF03030};     // kawałki przy odrywaniu
    private static final float[][] DIRS = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    // kolory ścian w układzie (z, y, u): prawa, lewa, góra, dół, tył, przód
    private static final int[] STICKER = {0xD8262C, 0xFF8A1E, 0xF4F4F4, 0xFFD92E, 0x2462E0, 0x21B04B};

    static void render(WorldRenderContext ctx, float t) {
        MatrixStack ms = ctx.matrices();
        VertexConsumerProvider vcp = ctx.consumers();
        if (ms == null || vcp == null) return;
        Vec3d cam = MinecraftClient.getInstance().gameRenderer.getCamera().getCameraPos();
        VertexConsumer vc = vcp.getBuffer(RenderLayers.debugQuads());
        Matrix4f m = ms.peek().getPositionMatrix();
        ox = (float) (baseX - cam.x);
        oy = (float) (baseY - cam.y);
        oz = (float) (baseZ - cam.z);
        float fade = 1f - smooth((t - T_FADE) / (T_END - T_FADE));
        if (fade <= 0.01f) return;
        fn = 0;

        alpha = fade;
        cube(t);
        if (t > T_AGENTS && t < T_SPIN) {
            alpha = smooth((t - T_AGENTS) / 0.25f) * (1f - smooth((t - (T_SPIN - 0.5f)) / 0.5f));
            agent(t, 1f);
            agent(t, -1f);
        }
        alpha = fade;
        ropes(t);
        debris(t);

        Arrays.sort(KEY, 0, fn);
        for (int i = fn - 1; i >= 0; i--) {
            int f = (int) KEY[i], o = f * 12;
            for (int k = 0; k < 4; k++) vc.vertex(m, V[o + k * 3], V[o + k * 3 + 1], V[o + k * 3 + 2]).color(C[f]);
            for (int k = 3; k >= 0; k--) vc.vertex(m, V[o + k * 3], V[o + k * 3 + 1], V[o + k * 3 + 2]).color(C[f]);
        }
    }

    /** Obrót punktu {z, y, u} o kąt wokół osi 0 = z, 1 = y, 2 = u. */
    private static void turn(float[] p, int axis, float a) {
        int i = (axis + 1) % 3, j = (axis + 2) % 3;
        float c = (float) Math.cos(a), s = (float) Math.sin(a), pi = p[i], pj = p[j];
        p[i] = c * pi - s * pj;
        p[j] = s * pi + c * pj;
    }

    private static void cube(float t) {
        float drop = t < T_LAND ? 22f * (1f - (t / T_LAND) * (t / T_LAND)) : 0f;      // spada coraz szybciej
        float k = t - T_LAND;
        float bounce = k > 0f ? 0.35f * (float) (Math.exp(-6f * k) * Math.abs(Math.sin(11f * k))) : 0f;
        float h = CUBIE / 2f;
        for (int x = -1; x <= 1; x++) {
            for (int y = -1; y <= 1; y++) {
                for (int z = -1; z <= 1; z++) {
                    // stan kostki: pozycja i osie klocka po wykonanych ruchach
                    float[] pos = {x, y, z};
                    float[][] axes = {{1, 0, 0}, {0, 1, 0}, {0, 0, 1}};
                    for (int i = 0; i < MOVES.length; i++) {
                        float p = smooth((t - MOVE_AT[i]) / MOVE_TIME);
                        if (p <= 0f) break;
                        int axis = MOVES[i][0];
                        if (Math.round(pos[axis]) != MOVES[i][1]) continue;
                        float ang = (float) (Math.PI / 2) * MOVES[i][2] * p;
                        turn(pos, axis, ang);
                        for (float[] a : axes) turn(a, axis, ang);
                    }
                    int[] col = {x, y, z};
                    for (int f = 0; f < 6; f++) {
                        float[] n = DIRS[f];
                        int axis = f / 2;
                        boolean outer = col[axis] == (int) n[axis];
                        float[] wn = new float[3], a = new float[3], b = new float[3], c = new float[3];
                        for (int d = 0; d < 3; d++) {
                            wn[d] = axes[axis][d] * n[axis];
                            a[d] = axes[(axis + 1) % 3][d] * h;
                            b[d] = axes[(axis + 2) % 3][d] * h;
                            c[d] = pos[d] * CUBIE + wn[d] * h;
                        }
                        float[] nw = world(wn[0], wn[1], wn[2]);
                        float[] cw = point(c[0], c[1] + 1.5f * CUBIE + drop + bounce, CENTER + c[2]);
                        if (nw[0] * cw[0] + nw[1] * cw[1] + nw[2] * cw[2] >= 0f) continue;
                        float lit = 0.75f + 0.25f * Math.max(-0.4f, nw[0] * 0.35f + nw[1] * 0.85f + nw[2] * 0.4f);
                        float[] aw = world(a[0], a[1], a[2]), bw = world(b[0], b[1], b[2]);
                        int black = argb(alpha, shade(0x14151A, lit));
                        if (!outer) {
                            face(cw, aw, bw, -1, 1, -1, 1, black);
                            continue;
                        }
                        float s = 0.86f;            // naklejka + czarna ramka (bez nakładania się)
                        face(cw, aw, bw, -s, s, -s, s, argb(alpha, shade(STICKER[f], lit)));
                        face(cw, aw, bw, -1, -s, -1, 1, black);
                        face(cw, aw, bw, s, 1, -1, 1, black);
                        face(cw, aw, bw, -s, s, -1, -s, black);
                        face(cw, aw, bw, -s, s, s, 1, black);
                    }
                }
            }
        }
    }

    private static void face(float[] c, float[] a, float[] b, float a0, float a1, float b0, float b1, int col) {
        float[][] q = {{a0, b0}, {a1, b0}, {a1, b1}, {a0, b1}};
        float[] v = new float[12];
        for (int k = 0; k < 4; k++)
            for (int d = 0; d < 3; d++) v[k * 3 + d] = c[d] + a[d] * q[k][0] + b[d] * q[k][1];
        add(v, col);
    }

    private static void add(float[] v, int col) {
        if (fn >= MAXF) return;
        System.arraycopy(v, 0, V, fn * 12, 12);
        float mx = (v[0] + v[3] + v[6] + v[9]) / 4, my = (v[1] + v[4] + v[7] + v[10]) / 4, mz = (v[2] + v[5] + v[8] + v[11]) / 4;
        C[fn] = col;
        KEY[fn] = ((long) Float.floatToIntBits(mx * mx + my * my + mz * mz) << 32) | fn;
        fn++;
    }

    // ---------------- agenci ----------------

    // trasa: czas, u, |z|
    private static final float[][] PATH = {
            {T_AGENTS, CENTER + 2.2f, 1.0f}, {1.45f, CENTER + 2.0f, 2.6f}, {1.95f, FACE - 0.4f, 2.6f},
            {T_GRAB, 0f, 0.95f}, {T_PINNED, PIN - 0.15f, 1.15f}, {T_TIED, PIN - 0.15f, 1.15f},
            {T_SPIN, FACE, 4.2f},
    };

    private static void agent(float t, float side) {
        int i = 0;
        while (i < PATH.length - 2 && t > PATH[i + 1][0]) i++;
        float[] a = PATH[i], b = PATH[i + 1];
        float p = Math.max(0f, Math.min(1f, (t - a[0]) / (b[0] - a[0])));
        float u = a[1] + (b[1] - a[1]) * p, z = side * (a[2] + (b[2] - a[2]) * p);
        boolean working = t >= T_GRAB && t <= T_TIED;
        // kierunek marszu (du, dz); przy pracy patrzy na ofiarę
        float du = b[1] - a[1], dz = side * (b[2] - a[2]);
        if (working) {
            du = 0.25f;
            dz = -side;
        }
        float len = (float) Math.sqrt(du * du + dz * dz);
        if (len < 1e-3f) return;
        du /= len;
        dz /= len;
        float swing = working ? 0f : 0.7f * (float) Math.sin(t * 11f + side);
        // przy wiązaniu: obie ręce wyciągnięte do ofiary, pracują naprzemiennie przy nadgarstku i niżej
        float tie = t > T_PINNED ? 1f : 0f;
        float arms = working ? 2.25f : -swing * 0.8f;
        boolean boss = side > 0f;             // jeden w kapeluszu, drugi łysy z brodą i słuchawką
        final int suit = boss ? 0x14151A : 0x2B3242, dark = boss ? 0x08090C : 0x1A1F2B;
        final int skin = boss ? 0xD2A27E : 0xA9754F, shirt = 0xF2F2F2, black = 0x050507;
        // nogi i buty
        for (int s = -1; s <= 1; s += 2) {
            float leg = swing * -s;
            part(u, z, du, dz, s * 0.13f, 0.75f, leg, -0.11f, 0.11f, -0.66f, 0f, -0.11f, 0.11f, suit);
            part(u, z, du, dz, s * 0.13f, 0.75f, leg, -0.12f, 0.12f, -0.75f, -0.66f, -0.12f, 0.2f, black);
        }
        // tułów: marynarka, pasek, koszula, krawat, klapy, guziki, barki
        part(u, z, du, dz, 0f, 0.75f, 0f, -0.26f, 0.26f, 0f, 0.72f, -0.14f, 0.14f, suit);
        part(u, z, du, dz, 0f, 0.75f, 0f, -0.27f, 0.27f, 0f, 0.07f, -0.15f, 0.15f, black);
        part(u, z, du, dz, 0f, 0.75f, 0f, -0.1f, 0.1f, 0.36f, 0.72f, 0.141f, 0.15f, shirt);
        part(u, z, du, dz, 0f, 0.75f, 0f, -0.035f, 0.035f, 0.3f, 0.66f, 0.151f, 0.165f, boss ? 0x9E1B22 : black);
        for (int s = -1; s <= 1; s += 2) {
            part(u, z, du, dz, s * 0.12f, 0.75f, 0f, -0.035f, 0.035f, 0.34f, 0.7f, 0.151f, 0.162f, dark);
            part(u, z, du, dz, 0f, 0.75f, 0f, s * 0.03f - 0.02f, s * 0.03f + 0.02f, 0.14f + s * 0.04f, 0.17f + s * 0.04f,
                    0.141f, 0.155f, 0xC9A23A);
            part(u, z, du, dz, s * 0.31f, 0.75f, 0f, -0.08f, 0.08f, 0.6f, 0.74f, -0.13f, 0.13f, suit);
        }
        // ręce: rękaw, biały mankiet, czarna rękawiczka
        for (int s = -1; s <= 1; s += 2) {
            float an = working ? arms + tie * 0.3f * (float) Math.sin(t * 15f + s * 1.6f + side) : arms * s;
            part(u, z, du, dz, s * 0.37f, 1.42f, an, -0.1f, 0.1f, -0.53f, 0.05f, -0.1f, 0.1f, suit);
            part(u, z, du, dz, s * 0.37f, 1.42f, an, -0.085f, 0.085f, -0.57f, -0.53f, -0.085f, 0.085f, shirt);
            part(u, z, du, dz, s * 0.37f, 1.42f, an, -0.095f, 0.095f, -0.72f, -0.57f, -0.095f, 0.095f, black);
        }
        // głowa, okulary z zausznikami, nos, usta
        part(u, z, du, dz, 0f, 1.47f, 0f, -0.23f, 0.23f, 0f, 0.46f, -0.23f, 0.23f, skin);
        part(u, z, du, dz, 0f, 1.47f, 0f, -0.21f, -0.02f, 0.2f, 0.29f, 0.231f, 0.25f, black);
        part(u, z, du, dz, 0f, 1.47f, 0f, 0.02f, 0.21f, 0.2f, 0.29f, 0.231f, 0.25f, black);
        part(u, z, du, dz, 0f, 1.47f, 0f, -0.02f, 0.02f, 0.26f, 0.28f, 0.231f, 0.245f, black);
        for (int s = -1; s <= 1; s += 2)
            part(u, z, du, dz, s * 0.236f, 1.47f, 0f, -0.006f, 0.006f, 0.25f, 0.28f, -0.02f, 0.24f, black);
        part(u, z, du, dz, 0f, 1.47f, 0f, -0.035f, 0.035f, 0.13f, 0.21f, 0.231f, 0.27f, skin);
        part(u, z, du, dz, 0f, 1.47f, 0f, -0.08f, 0.08f, 0.07f, 0.095f, 0.231f, 0.24f, 0x6E3A35);
        if (boss) {                                    // kapelusz z czerwoną wstążką
            part(u, z, du, dz, 0f, 1.47f, 0f, -0.34f, 0.34f, 0.39f, 0.44f, -0.34f, 0.34f, black);
            part(u, z, du, dz, 0f, 1.47f, 0f, -0.245f, 0.245f, 0.44f, 0.51f, -0.245f, 0.245f, 0x9E1B22);
            part(u, z, du, dz, 0f, 1.47f, 0f, -0.235f, 0.235f, 0.51f, 0.67f, -0.235f, 0.235f, black);
        } else {                                       // broda, słuchawka z kablem
            part(u, z, du, dz, 0f, 1.47f, 0f, -0.17f, 0.17f, -0.01f, 0.065f, 0.2f, 0.245f, 0x1C130E);
            part(u, z, du, dz, 0.245f, 1.47f, 0f, -0.015f, 0.015f, 0.17f, 0.25f, -0.03f, 0.04f, black);
            part(u, z, du, dz, 0.245f, 1.47f, 0f, -0.008f, 0.008f, -0.05f, 0.17f, -0.03f, -0.015f, shirt);
        }
    }

    /**
     * Pudełko agenta: pivot (w bok o px, na wysokości py), obrót o swing (dodatni = do przodu), a potem zakresy
     * x (bok), y (góra), f (przód) względem pivotu.
     */
    private static void part(float u, float z, float du, float dz, float px, float py, float swing,
                             float x0, float x1, float y0, float y1, float f0, float f1, int rgb) {
        float c = (float) Math.cos(swing), s = (float) Math.sin(swing);
        // lokalne osie w układzie (z, y, u)
        float[] side = {du, 0, -dz};
        float[] up = {-s * dz, c, -s * du};
        float[] fwd = {c * dz, s, c * du};
        float[] o = new float[3];
        for (int d = 0; d < 3; d++) o[d] = side[d] * (px + x0) + up[d] * y0 + fwd[d] * f0;
        o[0] += z;
        o[1] += py;
        o[2] += u;
        solid(o, scale(side, x1 - x0), scale(up, y1 - y0), scale(fwd, f1 - f0), rgb);
    }

    private static float[] scale(float[] v, float k) {
        return new float[]{v[0] * k, v[1] * k, v[2] * k};
    }

    // ---------------- liny i kawałki ----------------

    private static void ropes(float t) {
        float tied = smooth((t - T_PINNED) / (T_TIED - T_PINNED));
        if (tied <= 0f || t > T_DROP) return;
        // kolejność jak RIP: prawa ręka, lewa noga, lewa ręka, prawa noga  (z, y)
        float[][] at = {{0.72f, LIFT + 1.72f}, {-0.38f, LIFT + 0.18f}, {-0.72f, LIFT + 1.72f}, {0.38f, LIFT + 0.18f}};
        for (int i = 0; i < 4; i++) {
            if (t > RIP[i]) continue;
            float z = at[i][0], y = at[i][1];
            // pętla wokół nadgarstka/kostki i sznur do kostki
            box(z - 0.17f * tied, y - 0.05f, PIN - 0.17f, 0.34f * tied, 0.1f, 0.04f, 0xC9A56A);
            box(z - 0.17f, y - 0.05f, PIN - 0.13f, 0.05f, 0.1f, FACE - PIN + 0.13f, 0xA8854F);
            box(z + 0.12f, y - 0.05f, PIN - 0.13f, 0.05f, 0.1f, FACE - PIN + 0.13f, 0xA8854F);
        }
    }

    /** Pył po upadku kostki i kolorowe kawałki przy odrywaniu. */
    private static void debris(float t) {
        float k = t - T_LAND;
        if (k > 0f && k < 0.7f) {
            for (int i = 0; i < 36; i++) {
                double a = i * 0.1745;
                float r = 1.9f + (1.2f + (i % 3) * 0.6f) * k, s = 0.14f * (1f - k / 0.7f);
                box((float) Math.cos(a) * r, 0.05f + 0.5f * k * (i % 4) * 0.3f, CENTER + (float) Math.sin(a) * r, s, s, s, 0xB9AE9A);
            }
        }
        float[][] at = {{0.42f, LIFT + 1.31f}, {-0.15f, LIFT + 0.7f}, {-0.42f, LIFT + 1.31f}, {0.15f, LIFT + 0.7f}};
        for (int n = 0; n < 4; n++) {
            float q = t - RIP[n];
            if (q <= 0f || q > 0.8f) continue;
            for (int i = 0; i < 16; i++) {
                double a = i * 2.4;
                float v = 0.8f + (i % 5) * 0.4f, s = 0.09f * (1f - q / 0.8f);
                box(at[n][0] + (float) Math.cos(a) * v * q, at[n][1] + (float) Math.sin(a) * v * q - 3f * q * q,
                        PIN - 0.2f - (i % 3) * 0.5f * q, s, s, s, RED[i % 3]);
            }
        }
    }

    // ---------------- geometria ----------------

    private static float[] world(float z, float y, float u) {
        return new float[]{wx * z + ex * u, y, wz * z + ez * u};
    }

    private static float[] point(float z, float y, float u) {
        float[] p = world(z, y, u);
        p[0] += ox;
        p[1] += oy;
        p[2] += oz;
        return p;
    }

    private static void box(float z, float y, float u, float dz, float dy, float du, int rgb) {
        solid(new float[]{z, y, u}, new float[]{dz, 0, 0}, new float[]{0, dy, 0}, new float[]{0, 0, du}, rgb);
    }

    /** Równoległościan: róg i 3 krawędzie w układzie (z, y, u). */
    private static void solid(float[] o, float[] ea, float[] eb, float[] ec, int rgb) {
        float[] p = point(o[0], o[1], o[2]);
        float[][] e = {world(ea[0], ea[1], ea[2]), world(eb[0], eb[1], eb[2]), world(ec[0], ec[1], ec[2])};
        for (int axis = 0; axis < 3; axis++) {
            float[] c = e[axis], a = e[(axis + 1) % 3], b = e[(axis + 2) % 3];
            float nx = a[1] * b[2] - a[2] * b[1], ny = a[2] * b[0] - a[0] * b[2], nz = a[0] * b[1] - a[1] * b[0];
            float nl = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (nl < 1e-7f) continue;
            if (nx * c[0] + ny * c[1] + nz * c[2] < 0) nl = -nl;
            nx /= nl;
            ny /= nl;
            nz /= nl;
            for (int far = 0; far < 2; far++) {
                float s = far == 1 ? 1f : -1f;
                float[] f = {p[0] + c[0] * far, p[1] + c[1] * far, p[2] + c[2] * far};
                float cx = f[0] + (a[0] + b[0]) / 2, cy = f[1] + (a[1] + b[1]) / 2, cz = f[2] + (a[2] + b[2]) / 2;
                if (s * (nx * cx + ny * cy + nz * cz) >= 0f) continue;
                float lit = 0.75f + 0.3f * Math.max(-0.4f, s * (nx * 0.35f + ny * 0.85f + nz * 0.4f));
                float[] v = new float[12];
                for (int d = 0; d < 3; d++) {
                    v[d] = f[d];
                    v[3 + d] = f[d] + a[d];
                    v[6 + d] = f[d] + a[d] + b[d];
                    v[9 + d] = f[d] + b[d];
                }
                add(v, argb(alpha, shade(rgb, Math.min(1f, lit))));
            }
        }
    }

    private static int shade(int rgb, float l) {
        return ((int) (((rgb >> 16) & 0xFF) * l) << 16) | ((int) (((rgb >> 8) & 0xFF) * l) << 8) | (int) ((rgb & 0xFF) * l);
    }

    private static float smooth(float u) {
        u = Math.max(0f, Math.min(1f, u));
        return u * u * (3f - 2f * u);
    }

    private static int argb(float a, int rgb) {
        return ((int) (Math.max(0f, Math.min(1f, a)) * 255f) << 24) | (rgb & 0xFFFFFF);
    }
}
