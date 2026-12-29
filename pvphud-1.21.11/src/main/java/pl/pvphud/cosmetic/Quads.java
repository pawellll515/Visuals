package pl.pvphud.cosmetic;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;

/** Pomocnik do rysowania czworokątów w układzie modelu (x w bok, y w dół, z do tyłu). Obie strony są widoczne. */
final class Quads {
    private final VertexConsumer vc;
    private final MatrixStack.Entry entry;
    private final int light;
    private final float alpha;

    Quads(VertexConsumer vc, MatrixStack.Entry entry, int light, float alpha) {
        this.vc = vc;
        this.entry = entry;
        this.light = light;
        this.alpha = Math.max(0f, Math.min(1f, alpha));
    }

    /** Punkty po kolei dookoła: a, b, c, d; każdy ma własny kolor RGB. */
    void quad(float[] a, float[] b, float[] c, float[] d, int ca, int cb, int cc, int cd, float opacity) {
        int al = (int) (alpha * opacity * 255f);
        if (al <= 2) return;
        float ux = c[0] - a[0], uy = c[1] - a[1], uz = c[2] - a[2];
        float vx = d[0] - b[0], vy = d[1] - b[1], vz = d[2] - b[2];
        float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
        float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (len < 1e-9f) return;
        // normalna zawsze "na zewnątrz i w górę", żeby cieniowanie obu skrzydeł było takie samo
        float s = (nz - ny < 0 ? -1f : 1f) / len;
        nx *= s;
        ny *= s;
        nz *= s;
        v(a, ca, al, nx, ny, nz);
        v(b, cb, al, nx, ny, nz);
        v(c, cc, al, nx, ny, nz);
        v(d, cd, al, nx, ny, nz);
    }

    void quad(float[] a, float[] b, float[] c, float[] d, int color) {
        quad(a, b, c, d, color, color, color, color, 1f);
    }

    /** Ściana bryły: normalna skierowana od punktu "in" (środka bryły), żeby cieniowanie było poprawne. */
    void face(float[] a, float[] b, float[] c, float[] d, float[] in, int color) {
        int al = (int) (alpha * 255f);
        if (al <= 2) return;
        float ux = c[0] - a[0], uy = c[1] - a[1], uz = c[2] - a[2];
        float vx = d[0] - b[0], vy = d[1] - b[1], vz = d[2] - b[2];
        float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
        float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (len < 1e-9f) return;
        float out = nx * ((a[0] + c[0]) / 2 - in[0]) + ny * ((a[1] + c[1]) / 2 - in[1]) + nz * ((a[2] + c[2]) / 2 - in[2]);
        float s = (out < 0 ? -1f : 1f) / len;
        nx *= s;
        ny *= s;
        nz *= s;
        v(a, color, al, nx, ny, nz);
        v(b, color, al, nx, ny, nz);
        v(c, color, al, nx, ny, nz);
        v(d, color, al, nx, ny, nz);
    }

    /** Rura o zmiennej grubości przez punkty {x, y, z, promień}; kolor przechodzi od c0 do c1. */
    void tube(float[][] p, int sides, int c0, int c1) {
        float[][] prev = null;
        for (int i = 0; i < p.length; i++) {
            float[] a = p[Math.max(0, i - 1)], b = p[Math.min(p.length - 1, i + 1)];
            float tx = b[0] - a[0], ty = b[1] - a[1], tz = b[2] - a[2];
            float tl = (float) Math.sqrt(tx * tx + ty * ty + tz * tz);
            if (tl < 1e-6f) continue;
            tx /= tl;
            ty /= tl;
            tz /= tl;
            float hx = Math.abs(tx) < 0.9f ? 1f : 0f, hz = 1f - hx;          // wektor pomocniczy
            float ux = ty * hz, uy = tz * hx - tx * hz, uz = -ty * hx;
            float ul = (float) Math.sqrt(ux * ux + uy * uy + uz * uz);
            ux /= ul;
            uy /= ul;
            uz /= ul;
            float vx = ty * uz - tz * uy, vy = tz * ux - tx * uz, vz = tx * uy - ty * ux;
            float[][] ring = new float[sides][];
            for (int j = 0; j < sides; j++) {
                double an = j * Math.PI * 2 / sides;
                float cs = (float) Math.cos(an) * p[i][3], sn = (float) Math.sin(an) * p[i][3];
                ring[j] = new float[]{p[i][0] + ux * cs + vx * sn, p[i][1] + uy * cs + vy * sn, p[i][2] + uz * cs + vz * sn};
            }
            int color = mix(c0, c1, i / (float) (p.length - 1));
            if (prev != null) {
                float[] in = {(p[i][0] + p[i - 1][0]) / 2, (p[i][1] + p[i - 1][1]) / 2, (p[i][2] + p[i - 1][2]) / 2};
                for (int j = 0; j < sides; j++) {
                    int k = (j + 1) % sides;
                    face(prev[j], prev[k], ring[k], ring[j], in, color);
                }
            }
            prev = ring;
        }
    }

    /** Elipsoida o środku (x, y, z) i półosiach (rx, ry, rz). */
    void ball(float x, float y, float z, float rx, float ry, float rz, int color) {
        float[] in = {x, y, z};
        final int n = 10, m = 6;
        for (int j = 0; j < m; j++) {
            double a0 = -Math.PI / 2 + Math.PI * j / m, a1 = -Math.PI / 2 + Math.PI * (j + 1) / m;
            for (int i = 0; i < n; i++) {
                double b0 = Math.PI * 2 * i / n, b1 = Math.PI * 2 * (i + 1) / n;
                face(on(in, rx, ry, rz, a0, b0), on(in, rx, ry, rz, a0, b1), on(in, rx, ry, rz, a1, b1), on(in, rx, ry, rz, a1, b0),
                        in, color);
            }
        }
    }

    private static float[] on(float[] c, float rx, float ry, float rz, double a, double b) {
        return new float[]{c[0] + rx * (float) (Math.cos(a) * Math.cos(b)), c[1] + ry * (float) Math.sin(a),
                c[2] + rz * (float) (Math.cos(a) * Math.sin(b))};
    }

    private void v(float[] p, int rgb, int a, float nx, float ny, float nz) {
        vc.vertex(entry.getPositionMatrix(), p[0], p[1], p[2])
                .color((a << 24) | (rgb & 0xFFFFFF))
                .texture(0.5f, 0.5f)
                .overlay(OverlayTexture.DEFAULT_UV)
                .light(light)
                .normal(entry, nx, ny, nz);
    }

    static int mix(int a, int b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int r = (int) (((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
        int g = (int) (((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        int bl = (int) ((a & 255) + ((b & 255) - (a & 255)) * t);
        return (r << 16) | (g << 8) | bl;
    }
}
