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
