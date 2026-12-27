package pl.pvphud.render;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.Camera;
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
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Arrays;
import java.util.Random;

/**
 * Efekt zabójstwa "Ban Hammer": obok zabitego pojawia się wielki młot i przewraca się na niego, najpierw powoli, potem
 * coraz szybciej. Ofiara obraca się, patrzy na młot, łapie go rękami i próbuje utrzymać, ale nie daje rady i zostaje
 * zmiażdżona. Młot leży chwilę i znika.
 *
 * Ciało (czysty model, "duch" po usunięciu przez serwer, zanikanie) obsługuje KillCrystals; tu jest tylko młot i poza.
 *
 * Układ młota: oś obrotu (pivot) obok ofiary; e = poziomo od pivotu do ofiary, w = bok, prostopadle do płaszczyzny
 * upadku. Punkt młota (s, t, z): s wzdłuż trzonka od pivotu, t w kierunku uderzenia, z w bok. Kąt th: 0 = młot stoi
 * pionowo, 90 = leży na ofierze.
 */
public final class KillHammer {
    private KillHammer() {}

    // ---------------- oś czasu (sekundy) - tu można stroić tempo ----------------
    private static final float T_APPEAR = 0.35f;                  // młot się pojawia
    private static final float T_CONTACT = T_APPEAR + 1.8f;       // spada i dotyka rąk
    private static final float T_BREAK = T_CONTACT + 1.1f;        // siłowanie się
    static final float T_HIT = T_BREAK + 0.18f;                   // ręce puszczają, uderzenie
    private static final float T_FADE = T_HIT + 2.0f;             // tyle leży
    static final float T_END = T_FADE + 0.5f;                     // zanika

    // ---------------- wymiary (bloki) ----------------
    private static final float L = 2.7f;          // od pivotu do środka głowicy
    private static final float HT = 0.9f;         // pół długości głowicy (od środka do powierzchni uderzającej)
    private static final float HS = 0.55f;        // pół grubości głowicy
    private static final float HR = 0.13f;        // pół grubości trzonka
    private static final float PIVOT_Y = 1.0f;    // wysokość pivotu nad ziemią
    private static final float HAND_Y = 2.05f;    // na tej wysokości ofiara łapie młot
    private static final float TH_CONTACT = (float) Math.toDegrees(
            Math.acos((HAND_Y - PIVOT_Y) / Math.sqrt(L * L + HT * HT)) - Math.atan2(HT, L));
    private static final float TH_GIVE = 61f;     // kąt, przy którym ręce puszczają

    private static final Random RNG = new Random();

    private static float vx, vz;                  // ofiara (x, z)
    private static float feetY, groundY;          // wysokość śmierci i podłoże pod nią (jako przesunięcia od vy0)
    private static double baseX, baseY, baseZ;    // baza w świecie: pod ofiarą, na ziemi
    private static float ex, ez, wx, wz;          // kierunek upadku i bok
    private static boolean boomed;

    // obrót ofiary w stronę młota
    private static Object yawState;
    private static float yaw0;

    // poza w tej klatce (dla mixina modelu)
    private static float armRaise, strain, buckle, poseT;

    public static void start(Vec3d feet) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (feet == null || mc.world == null || mc.player == null || mc.gameRenderer == null) return;

        // ziemia pod ofiarą (żeby młot nie wisiał w powietrzu po zabójstwie w skoku)
        double gy = feet.y;
        BlockHitResult down = mc.world.raycast(new RaycastContext(feet.add(0, 0.5, 0), feet.add(0, -12, 0),
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player));
        if (down.getType() != HitResult.Type.MISS) gy = down.getPos().y;
        baseX = feet.x;
        baseY = gy;
        baseZ = feet.z;

        Vec3d cam = mc.gameRenderer.getCamera().getCameraPos();
        double dx = cam.x - feet.x, dz = cam.z - feet.z;
        double dl = Math.sqrt(dx * dx + dz * dz);
        if (dl < 1e-3) {
            dx = 0;
            dz = 1;
        } else {
            dx /= dl;
            dz /= dl;
        }
        // młot stoi z boku patrząc z kamery, a gdy tam ściana to po drugiej stronie albo za ofiarą
        double[][] sides = {{-dz, dx}, {dz, -dx}, {-dx, -dz}};
        double[] side = sides[0];
        for (double[] s : sides) {
            if (free(mc, s[0], s[1], 1.2) && free(mc, s[0], s[1], 3.2)) {
                side = s;
                break;
            }
        }
        ex = (float) -side[0];
        ez = (float) -side[1];
        wx = ez;                                   // w = up x e
        wz = -ex;

        boomed = false;
        yawState = null;
        armRaise = strain = buckle = poseT = 0f;
        dn = 0;
        KillCrystals.beginBody(feet, KillCrystals.HAMMER);
    }

    private static boolean free(MinecraftClient mc, double sx, double sz, double h) {
        Vec3d a = new Vec3d(baseX, baseY + h, baseZ);
        Vec3d b = a.add(sx * (L + 0.6), 0, sz * (L + 0.6));
        return mc.world.raycast(new RaycastContext(a, b, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, mc.player)).getType() == HitResult.Type.MISS;
    }

    // ---------------- kąt młota ----------------

    private static float theta(float t) {
        if (t < T_APPEAR) return 0f;
        if (t < T_CONTACT) {
            float u = (t - T_APPEAR) / (T_CONTACT - T_APPEAR);
            return TH_CONTACT * (float) Math.pow(u, 2.6);                     // powoli, coraz szybciej
        }
        if (t < T_BREAK) {
            float u = (t - T_CONTACT) / (T_BREAK - T_CONTACT);
            float push = 2.6f * (float) Math.sin(u * Math.PI * 3.0) * (1f - u);   // ofiara odpycha, młot wraca
            float shake = 0.45f * (float) Math.sin(t * 38f) * (float) Math.sin(u * Math.PI);
            return TH_CONTACT + (TH_GIVE - TH_CONTACT) * (float) Math.pow(u, 1.6) - push + shake;
        }
        if (t < T_HIT) {
            float u = (t - T_BREAK) / (T_HIT - T_BREAK);
            return TH_GIVE + (90f - TH_GIVE) * u * u;
        }
        float k = t - T_HIT;
        return 90f - 5f * (float) (Math.exp(-7.0 * k) * Math.abs(Math.sin(15.0 * k)));   // małe odbicie
    }

    /** Wysokość powierzchni uderzającej nad miejscem ofiary. */
    private static float faceY(float thDeg) {
        double r = Math.toRadians(thDeg);
        float sn = (float) Math.sin(r), cs = (float) Math.cos(r);
        if (sn < 0.2f) return 10f;
        float s = Math.max(-HS, Math.min(HS, (L - L * sn - HT * cs) / sn));
        return PIVOT_Y + (L + s) * cs - HT * sn;
    }

    // ---------------- ciało ofiary (wołane z KillCrystals) ----------------

    static float bodyAlpha(float t) {
        return 1f - smooth((t - T_FADE) / (T_END - T_FADE));
    }

    /** Przekształcenia świata wokół stóp ofiary: przypięcie do ziemi, zgniatanie i odchylenie pod ciężarem. */
    static void transformBody(MatrixStack ms, double x, double y, double z, float t) {
        float fall = smooth(t / 0.3f);
        ms.translate((baseX - x) * fall, (baseY - y) * fall, (baseZ - z) * fall);

        float sy = 1f;
        if (t >= T_HIT) sy = 0.05f;
        else if (t >= T_CONTACT) sy = Math.max(0.05f, Math.min(1f, faceY(theta(t)) / faceY(TH_CONTACT)));
        float wide = 1f + 0.7f * (1f - sy) * (1f - sy);
        ms.scale(wide, sy, wide);

        float st = smooth((t - T_CONTACT) / 0.25f) * (t < T_HIT ? 1f : 0f);
        if (st > 0f) ms.multiply(new Quaternionf().rotationAxis((float) Math.toRadians(8f * st), wx, 0f, wz));

        poseT = t;
        armRaise = smooth((t - (T_CONTACT - 0.6f)) / 0.55f);
        strain = smooth((t - T_CONTACT) / 0.2f);
        buckle = smooth((t - (T_CONTACT + 0.65f)) / 0.5f);
    }

    /** Obrót ciała w stronę młota i głowa śledząca głowicę. */
    static void aimBody(LivingEntityRenderState st) {
        if (yawState != st) {
            yawState = st;
            yaw0 = st.bodyYaw;
        }
        float t = poseT;
        float q = smooth((t - 0.2f) / 0.5f);
        float want = (float) Math.toDegrees(Math.atan2(ex, -ez));          // twarzą do pivotu
        float diff = ((want - yaw0) % 360f + 540f) % 360f - 180f;
        st.bodyYaw = yaw0 + diff * q;

        double r = Math.toRadians(theta(t));
        double dist = Math.max(0.05, L - L * Math.sin(r));
        double dy = PIVOT_Y + L * Math.cos(r) - 1.62;
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, dist));
        st.pitch = Math.max(-70f, Math.min(10f, pitch)) * q;
        st.relativeHeadYaw = 0f;
    }

    /** Ręce w górę na młot, drżenie, uginanie; nogi w rozkroku. Wołane z BipedFloatMixin po setAngles. */
    public static void limbs(ModelPart rightArm, ModelPart leftArm, ModelPart rightLeg, ModelPart leftLeg) {
        float t = poseT;
        float tremble = strain * 0.07f * (float) Math.sin(t * 47f);
        float up = -2.75f + 0.55f * buckle;                                 // -PI = pionowo w górę
        rightArm.pitch += (up + tremble - rightArm.pitch) * armRaise;
        leftArm.pitch += (up - tremble - leftArm.pitch) * armRaise;
        rightArm.yaw *= 1f - armRaise;
        leftArm.yaw *= 1f - armRaise;
        rightArm.roll += armRaise * (0.08f + 0.45f * buckle);
        leftArm.roll -= armRaise * (0.08f + 0.45f * buckle);
        rightLeg.roll += strain * (0.14f + 0.25f * buckle);
        leftLeg.roll -= strain * (0.14f + 0.25f * buckle);
        rightLeg.pitch += strain * (-0.35f - tremble);
        leftLeg.pitch += strain * (0.35f + tremble);
    }

    // ---------------- młot ----------------

    private static final int MAXF = 1600;
    private static final float[] V = new float[MAXF * 12];
    private static final int[] C = new int[MAXF];
    private static final long[] KEY = new long[MAXF];
    private static int fn;

    private static float px, py, pz;              // pivot względem kamery
    private static float ax, ay, az, nx, ny, nz;  // oś trzonka i kierunek uderzenia

    private static final String[] BAN = {
            "###.###.#...#",
            "#.#.#.#.##..#",
            "###.###.#.#.#",
            "#.#.#.#.#..##",
            "###.#.#.#...#",
    };

    static void render(WorldRenderContext ctx, float t, float dt) {
        MatrixStack ms = ctx.matrices();
        VertexConsumerProvider vcp = ctx.consumers();
        if (ms == null || vcp == null) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        Camera camera = mc.gameRenderer.getCamera();
        Vec3d cam = camera.getCameraPos();
        VertexConsumer vc = vcp.getBuffer(RenderLayers.debugQuads());
        Matrix4f m = ms.peek().getPositionMatrix();

        if (!boomed && t >= T_HIT) {
            boomed = true;
            boom();
        }
        float ox = (float) (baseX - cam.x), oy = (float) (baseY - cam.y), oz = (float) (baseZ - cam.z);
        float fade = 1f - smooth((t - T_FADE) / (T_END - T_FADE));
        if (boomed) ground(vc, m, ox, oy, oz, t - T_HIT, fade);

        float alpha = smooth(t / T_APPEAR) * fade;
        if (alpha > 0.01f) {
            double r = Math.toRadians(theta(t));
            float sn = (float) Math.sin(r), cs = (float) Math.cos(r);
            ax = ex * sn;
            ay = cs;
            az = ez * sn;
            nx = ex * cs;
            ny = -sn;
            nz = ez * cs;
            float drop = (1f - smooth(t / T_APPEAR)) * 0.8f;              // lekko opada przy pojawieniu
            px = ox - ex * L;
            py = oy + PIVOT_Y + drop;
            pz = oz - ez * L;

            fn = 0;
            // trzonek
            box(0, -0.15f, L - HS, -HR, HR, -HR, HR, 20, 2, 2, alpha);
            // głowica: piksele 0.1 bloku
            box(1, L - HS, L + HS, -HT, HT, -HS, HS, 11, 18, 11, alpha);
            // od najdalszych do najbliższych
            Arrays.sort(KEY, 0, fn);
            for (int i = fn - 1; i >= 0; i--) {
                int f = (int) KEY[i], o = f * 12;
                quad(vc, m, C[f], V[o], V[o + 1], V[o + 2], V[o + 3], V[o + 4], V[o + 5],
                        V[o + 6], V[o + 7], V[o + 8], V[o + 9], V[o + 10], V[o + 11]);
            }
        }
        dust(vc, m, cam, camera, dt);
    }

    /** Prostopadłościan w układzie młota, ściany pocięte na "piksele"; ns/nt/nz = liczba pikseli na osi. */
    private static void box(int part, float s0, float s1, float t0, float t1, float z0, float z1,
                            int ns, int nt, int nzz, float alpha) {
        float[] lo = {s0, t0, z0}, hi = {s1, t1, z1};
        int[] n = {ns, nt, nzz};
        for (int axis = 0; axis < 3; axis++) {
            for (int sign = -1; sign <= 1; sign += 2) {
                int u = axis == 0 ? 1 : 0, v = axis == 2 ? 1 : 2;
                float fx = axis == 0 ? ax : axis == 1 ? nx : wx;
                float fy = axis == 0 ? ay : axis == 1 ? ny : 0f;
                float fz = axis == 0 ? az : axis == 1 ? nz : wz;
                fx *= sign;
                fy *= sign;
                fz *= sign;
                // ściana odwrócona od kamery - pomijamy
                float[] c = {(s0 + s1) / 2, (t0 + t1) / 2, (z0 + z1) / 2};
                c[axis] = sign < 0 ? lo[axis] : hi[axis];
                float cx = px + ax * c[0] + nx * c[1] + wx * c[2];
                float cy = py + ay * c[0] + ny * c[1];
                float cz = pz + az * c[0] + nz * c[1] + wz * c[2];
                if (fx * cx + fy * cy + fz * cz >= 0f) continue;
                float lit = 0.68f + 0.36f * Math.max(-0.5f, fx * 0.35f + fy * 0.85f + fz * 0.4f);
                float du = (hi[u] - lo[u]) / n[u], dv = (hi[v] - lo[v]) / n[v];
                for (int i = 0; i < n[u]; i++) {
                    for (int j = 0; j < n[v]; j++) {
                        if (fn >= MAXF) return;
                        int rgb = part == 0 ? handleColor(axis, u == 0 ? i : j, i + j)
                                : headColor(axis, sign, i, j, n[u], n[v]);
                        float[] p = new float[3];
                        p[axis] = c[axis];
                        int o = fn * 12;
                        float mx = 0, my = 0, mz = 0;
                        for (int k = 0; k < 4; k++) {
                            p[u] = lo[u] + du * (i + (k == 1 || k == 2 ? 1 : 0));
                            p[v] = lo[v] + dv * (j + (k >= 2 ? 1 : 0));
                            float qx = px + ax * p[0] + nx * p[1] + wx * p[2];
                            float qy = py + ay * p[0] + ny * p[1];
                            float qz = pz + az * p[0] + nz * p[1] + wz * p[2];
                            V[o + k * 3] = qx;
                            V[o + k * 3 + 1] = qy;
                            V[o + k * 3 + 2] = qz;
                            mx += qx / 4;
                            my += qy / 4;
                            mz += qz / 4;
                        }
                        C[fn] = argb(alpha, mix(0x000000, rgb, lit));
                        KEY[fn] = ((long) Float.floatToIntBits(mx * mx + my * my + mz * mz) << 32) | fn;
                        fn++;
                    }
                }
            }
        }
    }

    private static int noise(int a, int b, int c) {
        int h = a * 374761393 + b * 668265263 + c * 982451653;
        h = (h ^ (h >>> 13)) * 1274126177;
        return (h >>> 16) & 0xFF;
    }

    /** s = numer piksela wzdłuż trzonka (0 przy pivocie). */
    private static int handleColor(int axis, int s, int k) {
        if (axis == 0) return 0xE0B23A;
        if (s < 2) return 0xE0B23A;                                        // gałka
        if (s < 8) return (s + k) % 2 == 0 ? 0x2A2D36 : 0x454A57;          // owijka uchwytu
        return mix(0x5A3A22, 0x7A5232, noise(s, k, 3) / 255f);             // drewno
    }

    /** Osie ściany: 0 = góra/dół (i = t, j = z), 1 = końce uderzające (i = s, j = z), 2 = boki (i = s, j = t). */
    private static int headColor(int axis, int sign, int i, int j, int nu, int nv) {
        float g = noise(i, j, axis * 2 + sign) / 255f;
        if (axis == 1) {                                                   // powierzchnie uderzające: stal i złota ramka
            int ring = Math.min(Math.min(i, nu - 1 - i), Math.min(j, nv - 1 - j));
            if (ring == 2) return 0xE0B23A;
            return mix(ring == 0 ? 0x2C303A : 0x5B6170, 0x767D8D, g * 0.5f);
        }
        int along = axis == 2 ? j : i;                                     // piksel wzdłuż długości głowicy
        int len = axis == 2 ? nv : nu;
        boolean across = axis == 2 ? (i == 0 || i == nu - 1) : (j == 0 || j == nv - 1);
        if (axis == 2) {                                                   // napis BAN, czytelny z obu stron
            int c = (sign > 0 ? nv - 1 - j : j) - 2;
            int r = nu - 1 - i - 3;
            if (r >= 0 && r < BAN.length && c >= 0 && c < BAN[0].length() && BAN[r].charAt(c) == '#') return 0xFFF4DC;
        }
        int fromEnd = Math.min(along, len - 1 - along);
        if (fromEnd == 0) return mix(0x2C303A, 0x3A3F4B, g);               // stalowe obręcze
        if (fromEnd == 1) return across ? 0xB98F2A : mix(0xE0B23A, 0xF5CF62, g);
        return mix(across ? 0x7E1016 : 0xB3161F, across ? 0x8F151C : 0xD12530, g);
    }

    // ---------------- uderzenie: pęknięcia, fala, pył ----------------

    private static final int MAXD = 140;
    private static final float[] DX = new float[MAXD], DY = new float[MAXD], DZ = new float[MAXD];
    private static final float[] DVX = new float[MAXD], DVY = new float[MAXD], DVZ = new float[MAXD];
    private static final float[] DL = new float[MAXD], DS = new float[MAXD];
    private static final int[] DC = new int[MAXD];
    private static int dn;
    private static final float[] CRACK = new float[9];

    private static void boom() {
        for (int i = 0; i < CRACK.length; i++) CRACK[i] = (i + RNG.nextFloat() * 0.6f) * 6.2832f / CRACK.length;
        dn = MAXD;
        for (int i = 0; i < MAXD; i++) {
            double a = RNG.nextDouble() * Math.PI * 2;
            float r = 0.4f + RNG.nextFloat() * 0.5f, v = 1.2f + RNG.nextFloat() * 2.8f;
            DX[i] = (float) Math.cos(a) * r;
            DY[i] = 0.05f;
            DZ[i] = (float) Math.sin(a) * r;
            DVX[i] = (float) Math.cos(a) * v;
            DVZ[i] = (float) Math.sin(a) * v;
            DVY[i] = 0.5f + RNG.nextFloat() * 3f;
            DL[i] = 0.5f + RNG.nextFloat() * 0.8f;
            DS[i] = 0.03f + RNG.nextFloat() * 0.06f;
            DC[i] = i % 6 == 0 ? 0xD12530 : mix(0x6B6257, 0xC9BFB0, RNG.nextFloat());
        }
    }

    private static void dust(VertexConsumer vc, Matrix4f m, Vec3d cam, Camera camera, float dt) {
        if (dn == 0) return;
        Vector3f r = new Vector3f(1, 0, 0).rotate(camera.getRotation());
        Vector3f u = new Vector3f(0, 1, 0).rotate(camera.getRotation());
        float ox = (float) (baseX - cam.x), oy = (float) (baseY - cam.y), oz = (float) (baseZ - cam.z);
        for (int i = 0; i < dn; i++) {
            if (DL[i] <= 0f) continue;
            DL[i] -= dt;
            DX[i] += DVX[i] * dt;
            DY[i] = Math.max(0.03f, DY[i] + DVY[i] * dt);
            DZ[i] += DVZ[i] * dt;
            DVY[i] -= 9f * dt;
            float drag = Math.max(0f, 1f - 2.5f * dt);
            DVX[i] *= drag;
            DVZ[i] *= drag;
            float a = smooth(DL[i] / 0.4f), h = DS[i];
            float x = ox + DX[i], y = oy + DY[i], z = oz + DZ[i];
            quad(vc, m, argb(a, DC[i]),
                    x - (r.x + u.x) * h, y - (r.y + u.y) * h, z - (r.z + u.z) * h,
                    x + (r.x - u.x) * h, y + (r.y - u.y) * h, z + (r.z - u.z) * h,
                    x + (r.x + u.x) * h, y + (r.y + u.y) * h, z + (r.z + u.z) * h,
                    x - (r.x - u.x) * h, y - (r.y - u.y) * h, z - (r.z - u.z) * h);
        }
    }

    /** Pęknięcia w ziemi i rozchodząca się fala uderzeniowa. k = czas od uderzenia. */
    private static void ground(VertexConsumer vc, Matrix4f m, float ox, float oy, float oz, float k, float fade) {
        float y = oy + 0.012f;
        float grow = smooth(k / 0.15f);
        for (int i = 0; i < CRACK.length; i++) {
            float a = CRACK[i], x = ox, z = oz, width = 0.07f;
            for (int s = 0; s < 4; s++) {
                float ang = a + ((noise(i, s, 7) / 255f) - 0.5f) * 1.1f;
                float len = (0.35f + noise(i, s, 9) / 255f * 0.3f) * grow;
                float x2 = x + (float) Math.cos(ang) * len, z2 = z + (float) Math.sin(ang) * len;
                line(vc, m, argb(0.75f * fade, 0x111014), x, y, z, x2, z2, width);
                x = x2;
                z = z2;
                width *= 0.7f;
            }
        }
        float u = k / 0.45f;
        if (u < 1f) {
            float rad = 0.6f + 3f * (1f - (1f - u) * (1f - u));
            int col = argb(0.6f * (1f - u), 0xFFFFFF);
            for (int i = 0; i < 32; i++) {
                double a0 = i * Math.PI / 16, a1 = (i + 1) * Math.PI / 16;
                float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
                float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
                float in = rad - 0.25f * (1f - u);
                quad(vc, m, col, ox + c0 * in, y, oz + s0 * in, ox + c0 * rad, y, oz + s0 * rad,
                        ox + c1 * rad, y, oz + s1 * rad, ox + c1 * in, y, oz + s1 * in);
            }
        }
    }

    private static void line(VertexConsumer vc, Matrix4f m, int col, float x0, float y, float z0, float x1, float z1,
                             float width) {
        float dx = x1 - x0, dz = z1 - z0, d = (float) Math.sqrt(dx * dx + dz * dz);
        if (d < 1e-4f) return;
        float sx = -dz / d * width / 2, sz = dx / d * width / 2;
        quad(vc, m, col, x0 - sx, y, z0 - sz, x0 + sx, y, z0 + sz, x1 + sx, y, z1 + sz, x1 - sx, y, z1 - sz);
    }

    // ---------------- pomocnicze ----------------

    private static float smooth(float u) {
        u = Math.max(0f, Math.min(1f, u));
        return u * u * (3f - 2f * u);
    }

    private static int mix(int c1, int c2, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int r = (int) (((c1 >> 16) & 0xFF) * (1 - t) + ((c2 >> 16) & 0xFF) * t);
        int g = (int) (((c1 >> 8) & 0xFF) * (1 - t) + ((c2 >> 8) & 0xFF) * t);
        int b = (int) ((c1 & 0xFF) * (1 - t) + (c2 & 0xFF) * t);
        return (r << 16) | (g << 8) | b;
    }

    private static int argb(float a, int rgb) {
        return ((int) (Math.max(0f, Math.min(1f, a)) * 255f) << 24) | (rgb & 0xFFFFFF);
    }

    /** Quad z obu stron. */
    private static void quad(VertexConsumer v, Matrix4f m, int c,
                             float x0, float y0, float z0, float x1, float y1, float z1,
                             float x2, float y2, float z2, float x3, float y3, float z3) {
        v.vertex(m, x0, y0, z0).color(c);
        v.vertex(m, x1, y1, z1).color(c);
        v.vertex(m, x2, y2, z2).color(c);
        v.vertex(m, x3, y3, z3).color(c);
        v.vertex(m, x3, y3, z3).color(c);
        v.vertex(m, x2, y2, z2).color(c);
        v.vertex(m, x1, y1, z1).color(c);
        v.vertex(m, x0, y0, z0).color(c);
    }
}
