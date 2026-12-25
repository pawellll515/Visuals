package pl.pvphud.render;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Arrays;

/**
 * Wspólne rysowanie brył dla efektów "Kosiarz" i "UFO": lista ścian sortowana od najdalszej.
 * Układ sceny: f = w prawo z kamery, y = w górę (0 = ziemia pod ofiarą), z = od kamery.
 */
final class KillMesh {
    private static final int MAXQ = 3600;
    private final float[] v = new float[MAXQ * 12];
    private final int[] c = new int[MAXQ];
    private final long[] key = new long[MAXQ];
    private final float[] w = new float[12];
    private int n;

    double baseX, baseY, baseZ;
    float sx, sz, ax, az;                 // s = w prawo z kamery, a = od kamery
    private float ox, oy, oz;             // początek sceny względem kamery
    private final Vector3f right = new Vector3f(1, 0, 0), up = new Vector3f(0, 1, 0);

    /** Ustawia scenę pod ofiarą (na ziemi), zwróconą do kamery. Zwraca false, gdy nie ma świata. */
    boolean anchor(Vec3d feet) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (feet == null || mc.world == null || mc.player == null || mc.gameRenderer == null) return false;
        double gy = feet.y;
        BlockHitResult down = mc.world.raycast(new RaycastContext(feet.add(0, 0.5, 0), feet.add(0, -12, 0),
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player));
        if (down.getType() != HitResult.Type.MISS) gy = down.getPos().y;
        baseX = feet.x;
        baseY = gy;
        baseZ = feet.z;
        Vec3d cam = mc.gameRenderer.getCamera().getCameraPos();
        double dx = feet.x - cam.x, dz = feet.z - cam.z;
        double dl = Math.sqrt(dx * dx + dz * dz);
        if (dl < 1e-3) {
            dx = 0;
            dz = -1;
        } else {
            dx /= dl;
            dz /= dl;
        }
        ax = (float) dx;
        az = (float) dz;
        sx = -az;
        sz = ax;
        return true;
    }

    /** Kąt tułowia (yaw), przy którym model patrzy w kierunku (f, z) sceny. */
    float yawTo(float f, float z) {
        float dx = sx * f + ax * z, dz = sz * f + az * z;
        return (float) Math.toDegrees(Math.atan2(-dx, dz));
    }

    void begin() {
        Camera camera = MinecraftClient.getInstance().gameRenderer.getCamera();
        Vec3d cam = camera.getCameraPos();
        ox = (float) (baseX - cam.x);
        oy = (float) (baseY - cam.y);
        oz = (float) (baseZ - cam.z);
        right.x = 1; right.y = 0; right.z = 0;
        up.x = 0; up.y = 1; up.z = 0;
        right.rotate(camera.getRotation());
        up.rotate(camera.getRotation());
        n = 0;
    }

    void flush(VertexConsumer vc, Matrix4f m) {
        Arrays.sort(key, 0, n);
        for (int i = n - 1; i >= 0; i--) {
            int q = (int) key[i], o = q * 12;
            for (int k = 0; k < 4; k++) vc.vertex(m, v[o + k * 3], v[o + k * 3 + 1], v[o + k * 3 + 2]).color(c[q]);
            for (int k = 3; k >= 0; k--) vc.vertex(m, v[o + k * 3], v[o + k * 3 + 1], v[o + k * 3 + 2]).color(c[q]);
        }
    }

    private void put(int k, float[] p) {
        w[k * 3] = ox + sx * p[0] + ax * p[2];
        w[k * 3 + 1] = oy + p[1];
        w[k * 3 + 2] = oz + sz * p[0] + az * p[2];
    }

    private void push(int argb) {
        if (n >= MAXQ || (argb >>> 24) == 0) return;
        float cx = (w[0] + w[3] + w[6] + w[9]) / 4, cy = (w[1] + w[4] + w[7] + w[10]) / 4, cz = (w[2] + w[5] + w[8] + w[11]) / 4;
        System.arraycopy(w, 0, v, n * 12, 12);
        c[n] = argb;
        key[n] = ((long) Float.floatToIntBits(cx * cx + cy * cy + cz * cz) << 32) | n;
        n++;
    }

    /**
     * Ściana w układzie sceny. in = punkt wewnątrz bryły (ściany tylne są pomijane) albo null (widoczna z obu stron).
     * glow = bez cieniowania (świecące elementy, światło, mgła).
     */
    void face(float[] a, float[] b, float[] cc, float[] d, float[] in, int rgb, float alpha, boolean glow) {
        float ux = cc[0] - a[0], uy = cc[1] - a[1], uz = cc[2] - a[2];
        float vx = d[0] - b[0], vy = d[1] - b[1], vz = d[2] - b[2];
        float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
        float nl = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (nl < 1e-9f) return;
        nx /= nl;
        ny /= nl;
        nz /= nl;
        put(0, a);
        put(1, b);
        put(2, cc);
        put(3, d);
        float cx = (w[0] + w[3] + w[6] + w[9]) / 4, cy = (w[1] + w[4] + w[7] + w[10]) / 4, cz = (w[2] + w[5] + w[8] + w[11]) / 4;
        float view = nx * (cx * sx + cz * sz) + ny * cy + nz * (cx * ax + cz * az);
        if (in != null) {
            float mx = (a[0] + b[0] + cc[0] + d[0]) / 4 - in[0], my = (a[1] + b[1] + cc[1] + d[1]) / 4 - in[1],
                    mz = (a[2] + b[2] + cc[2] + d[2]) / 4 - in[2];
            if (nx * mx + ny * my + nz * mz < 0) {
                nx = -nx;
                ny = -ny;
                nz = -nz;
                view = -view;
            }
            if (view >= 0f) return;
        } else if (view > 0f) {
            nx = -nx;
            ny = -ny;
            nz = -nz;
        }
        float lit = 1f;
        if (!glow) lit = 0.66f + 0.42f * Math.max(-0.3f, Math.min(1f, nx * 0.35f + ny * 0.75f - nz * 0.55f));
        push(argb(alpha, shade(rgb, lit)));
    }

    /** Kwadracik zwrócony do kamery (iskry, mgła). */
    void puff(float f, float y, float z, float h, int rgb, float alpha) {
        float x = ox + sx * f + ax * z, yy = oy + y, zz = oz + sz * f + az * z;
        Vector3f r = right, u = up;
        w[0] = x - (r.x + u.x) * h; w[1] = yy - (r.y + u.y) * h; w[2] = zz - (r.z + u.z) * h;
        w[3] = x + (r.x - u.x) * h; w[4] = yy + (r.y - u.y) * h; w[5] = zz + (r.z - u.z) * h;
        w[6] = x + (r.x + u.x) * h; w[7] = yy + (r.y + u.y) * h; w[8] = zz + (r.z + u.z) * h;
        w[9] = x - (r.x - u.x) * h; w[10] = yy - (r.y - u.y) * h; w[11] = zz - (r.z - u.z) * h;
        push(argb(alpha, rgb));
    }

    /** Okrągła, miękka plama (dwie warstwy ośmiokątów) zwrócona do kamery. */
    void orb(float f, float y, float z, float h, int rgb, float alpha) {
        float x = ox + sx * f + ax * z, yy = oy + y, zz = oz + sz * f + az * z;
        for (int layer = 0; layer < 2; layer++) {
            float rad = layer == 0 ? h : h * 0.6f;
            for (int i = 0; i < 8; i += 2) {
                for (int k = 0; k < 4; k++) {
                    double an = (i + k - 1) * Math.PI / 4;
                    float cr = k == 0 ? 0f : (float) Math.cos(an) * rad, su = k == 0 ? 0f : (float) Math.sin(an) * rad;
                    w[k * 3] = x + right.x * cr + up.x * su;
                    w[k * 3 + 1] = yy + right.y * cr + up.y * su;
                    w[k * 3 + 2] = zz + right.z * cr + up.z * su;
                }
                push(argb(alpha, rgb));
            }
        }
    }

    /** Rura o przekroju wielokąta wzdłuż punktów sceny {f, y, z, promień}. */
    void tube(float[][] p, int sides, int rgb, float alpha, boolean glow) {
        float[][] prev = null;
        float[] prevC = null;
        float px = 0, py = 0, pz = 0;
        for (int i = 0; i < p.length; i++) {
            float[] a = p[Math.max(0, i - 1)], b = p[Math.min(p.length - 1, i + 1)];
            float tx = b[0] - a[0], ty = b[1] - a[1], tz = b[2] - a[2];
            float tl = (float) Math.sqrt(tx * tx + ty * ty + tz * tz);
            if (tl < 1e-6f) {
                ty = 1f;
                tl = 1f;
            }
            tx /= tl;
            ty /= tl;
            tz /= tl;
            // pierwszy bok dowolny prostopadły, kolejne przenoszone z poprzedniego przekroju (bez skręcania)
            float ux = px, uy = py, uz = pz;
            if (i == 0) {
                ux = Math.abs(tx) < 0.8f ? 1f : 0f;
                uy = 0f;
                uz = 1f - ux;
            }
            float dot = ux * tx + uy * ty + uz * tz;
            ux -= tx * dot;
            uy -= ty * dot;
            uz -= tz * dot;
            float ul = (float) Math.sqrt(ux * ux + uy * uy + uz * uz);
            if (ul < 1e-6f) {
                ux = 0f;
                uy = 1f;
                uz = 0f;
                ul = 1f;
            }
            px = ux /= ul;
            py = uy /= ul;
            pz = uz /= ul;
            float vx = ty * uz - tz * uy, vy = tz * ux - tx * uz, vz = tx * uy - ty * ux;
            float[][] ring = new float[sides][];
            for (int j = 0; j < sides; j++) {
                double an = (j + 0.5) * Math.PI * 2 / sides;
                float cs = (float) Math.cos(an) * p[i][3], sn = (float) Math.sin(an) * p[i][3];
                ring[j] = new float[]{p[i][0] + ux * cs + vx * sn, p[i][1] + uy * cs + vy * sn, p[i][2] + uz * cs + vz * sn};
            }
            float[] center = {p[i][0], p[i][1], p[i][2]};
            if (prev != null) {
                float[] in = mid(center, prevC);
                for (int j = 0; j < sides; j++) {
                    int k = (j + 1) % sides;
                    face(prev[j], prev[k], ring[k], ring[j], in, rgb, alpha, glow);
                }
            }
            if ((i == 0 || i == p.length - 1) && p[i][3] > 0.02f) {
                float[] in = i == 0 ? new float[]{p[1][0], p[1][1], p[1][2]} : prevC;
                for (int j = 0; j < sides; j += 2) {
                    face(center, ring[j], ring[(j + 1) % sides], ring[(j + 2) % sides], in, rgb, alpha, glow);
                }
            }
            prev = ring;
            prevC = center;
        }
    }

    static float[] mid(float[] a, float[] b) {
        return new float[]{(a[0] + b[0]) / 2, (a[1] + b[1]) / 2, (a[2] + b[2]) / 2};
    }

    static float[] p(float f, float y, float z) {
        return new float[]{f, y, z};
    }

    static int shade(int rgb, float k) {
        int r = Math.min(255, (int) (((rgb >> 16) & 0xFF) * k)), g = Math.min(255, (int) (((rgb >> 8) & 0xFF) * k)),
                b = Math.min(255, (int) ((rgb & 0xFF) * k));
        return (r << 16) | (g << 8) | b;
    }

    static int argb(float a, int rgb) {
        return ((int) (clamp01(a) * 255f) << 24) | (rgb & 0xFFFFFF);
    }

    static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    static float smooth(float u) {
        u = clamp01(u);
        return u * u * (3f - 2f * u);
    }
}
