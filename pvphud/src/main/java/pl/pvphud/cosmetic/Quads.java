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
    /** true = połysk (metal, złoto, klejnoty). */
    boolean metal;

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
        float k = light == 0xF000F0 ? 1f : 0.86f + 0.20f * Math.abs(nx * LX + ny * LY + nz * LZ);
        v(a, shade(ca, k), al, nx, ny, nz);
        v(b, shade(cb, k), al, nx, ny, nz);
        v(c, shade(cc, k), al, nx, ny, nz);
        v(d, shade(cd, k), al, nx, ny, nz);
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
        int col = lit(color, nx, ny, nz);
        v(a, col, al, nx, ny, nz);
        v(b, col, al, nx, ny, nz);
        v(c, col, al, nx, ny, nz);
        v(d, col, al, nx, ny, nz);
    }

    /** Rura o zmiennej grubości przez punkty {x, y, z, promień}; kolor przechodzi od c0 do c1. */
    void tube(float[][] p, int sides, int c0, int c1) {
        float[][] prev = null, prevN = null;
        int prevColor = c0;
        float px = 0, py = 0, pz = 0;
        for (int i = 0; i < p.length; i++) {
            float[] a = p[Math.max(0, i - 1)], b = p[Math.min(p.length - 1, i + 1)];
            float tx = b[0] - a[0], ty = b[1] - a[1], tz = b[2] - a[2];
            float tl = (float) Math.sqrt(tx * tx + ty * ty + tz * tz);
            if (tl < 1e-6f) continue;
            tx /= tl;
            ty /= tl;
            tz /= tl;
            // wektor boczny przenoszony z poprzedniego przekroju, żeby rura się nie skręcała
            float ux = px, uy = py, uz = pz;
            if (prev == null) {
                ux = Math.abs(tx) < 0.9f ? 1f : 0f;
                uy = 0f;
                uz = 1f - ux;
            }
            float dot = ux * tx + uy * ty + uz * tz;
            ux -= tx * dot;
            uy -= ty * dot;
            uz -= tz * dot;
            float ul = (float) Math.sqrt(ux * ux + uy * uy + uz * uz);
            if (ul < 1e-6f) continue;
            px = ux /= ul;
            py = uy /= ul;
            pz = uz /= ul;
            float vx = ty * uz - tz * uy, vy = tz * ux - tx * uz, vz = tx * uy - ty * ux;
            float[][] ring = new float[sides][], normal = new float[sides][];
            for (int j = 0; j < sides; j++) {
                double an = j * Math.PI * 2 / sides;
                float cs = (float) Math.cos(an), sn = (float) Math.sin(an);
                normal[j] = new float[]{ux * cs + vx * sn, uy * cs + vy * sn, uz * cs + vz * sn};
                ring[j] = new float[]{p[i][0] + normal[j][0] * p[i][3], p[i][1] + normal[j][1] * p[i][3],
                        p[i][2] + normal[j][2] * p[i][3]};
            }
            int color = mix(c0, c1, i / (float) (p.length - 1));
            if (prev != null) {
                for (int j = 0; j < sides; j++) {
                    int k = (j + 1) % sides;
                    smooth(prev[j], prev[k], ring[k], ring[j], prevN[j], prevN[k], normal[k], normal[j], prevColor, color);
                }
            }
            if ((i == 0 || i == p.length - 1) && p[i][3] > 0.012f) {
                float[] center = {p[i][0], p[i][1], p[i][2]};
                float s = i == 0 ? -1f : 1f;
                float[] in = {p[i][0] - tx * s * 0.05f, p[i][1] - ty * s * 0.05f, p[i][2] - tz * s * 0.05f};
                for (int j = 0; j < sides; j += 2) {
                    face(center, ring[j], ring[(j + 1) % sides], ring[(j + 2) % sides], in, color);
                }
            }
            prev = ring;
            prevN = normal;
            prevColor = color;
        }
    }

    /** Elipsoida o środku (x, y, z) i półosiach (rx, ry, rz). */
    void ball(float x, float y, float z, float rx, float ry, float rz, int color) {
        float[] in = {x, y, z};
        boolean tiny = Math.max(rx, Math.max(ry, rz)) < 0.022f;          // drobne kulki: mniej ścian, lepszy FPS
        final int n = tiny ? 6 : 12, m = tiny ? 4 : 8;
        for (int j = 0; j < m; j++) {
            double a0 = -Math.PI / 2 + Math.PI * j / m, a1 = -Math.PI / 2 + Math.PI * (j + 1) / m;
            for (int i = 0; i < n; i++) {
                double b0 = Math.PI * 2 * i / n, b1 = Math.PI * 2 * (i + 1) / n;
                float[] p0 = on(in, rx, ry, rz, a0, b0), p1 = on(in, rx, ry, rz, a0, b1),
                        p2 = on(in, rx, ry, rz, a1, b1), p3 = on(in, rx, ry, rz, a1, b0);
                smooth(p0, p1, p2, p3, out(p0, in, rx, ry, rz), out(p1, in, rx, ry, rz),
                        out(p2, in, rx, ry, rz), out(p3, in, rx, ry, rz), color, color);
            }
        }
    }

    private static float[] out(float[] p, float[] c, float rx, float ry, float rz) {
        float x = (p[0] - c[0]) / (rx * rx), y = (p[1] - c[1]) / (ry * ry), z = (p[2] - c[2]) / (rz * rz);
        float l = (float) Math.sqrt(x * x + y * y + z * z);
        return new float[]{x / l, y / l, z / l};
    }

    private static float[] on(float[] c, float rx, float ry, float rz, double a, double b) {
        return new float[]{c[0] + rx * (float) (Math.cos(a) * Math.cos(b)), c[1] + ry * (float) Math.sin(a),
                c[2] + rz * (float) (Math.cos(a) * Math.sin(b))};
    }

    // światło z góry, lekko z boku i od tyłu (układ modelu: y w dół, z do tyłu)
    private static final float LX = 0.35f, LY = -0.75f, LZ = 0.56f;

    private int lit(int color, float nx, float ny, float nz) {
        if (light == 0xF000F0) return color;
        float d = nx * LX + ny * LY + nz * LZ;
        int out = shade(color, 0.74f + 0.34f * Math.max(-0.35f, d));
        if (metal && d > 0f) {
            float spec = (float) Math.pow(d, 10);
            out = mix(out, 0xFFFFFF, 0.65f * spec);
        }
        return out;
    }

    static int shade(int rgb, float k) {
        int r = Math.min(255, (int) (((rgb >> 16) & 255) * k)), g = Math.min(255, (int) (((rgb >> 8) & 255) * k)),
                b = Math.min(255, (int) ((rgb & 255) * k));
        return (r << 16) | (g << 8) | b;
    }

    /** Czworokąt z osobną normalną w każdym rogu = gładkie przejście światła. */
    private void smooth(float[] a, float[] b, float[] c, float[] d, float[] na, float[] nb, float[] nc, float[] nd,
                        int colorAb, int colorCd) {
        int al = (int) (alpha * 255f);
        if (al <= 2) return;
        v(a, lit(colorAb, na[0], na[1], na[2]), al, na[0], na[1], na[2]);
        v(b, lit(colorAb, nb[0], nb[1], nb[2]), al, nb[0], nb[1], nb[2]);
        v(c, lit(colorCd, nc[0], nc[1], nc[2]), al, nc[0], nc[1], nc[2]);
        v(d, lit(colorCd, nd[0], nd[1], nd[2]), al, nd[0], nd[1], nd[2]);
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
