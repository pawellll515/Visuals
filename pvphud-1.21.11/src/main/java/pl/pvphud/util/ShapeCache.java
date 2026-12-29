package pl.pvphud.util;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;

/**
 * Gotowa geometria zaokrąglonych prostokątów i ramek, liczona RAZ dla danego rozmiaru (w fizycznych pikselach)
 * i zapamiętywana. Wcześniej każda klatka liczyła pierwiastki dla każdego wiersza rogu i wysyłała setki jednopikselowych
 * prostokątów; teraz powtarzające się wiersze są scalone w większe prostokąty, a rysowanie to samo odtwarzanie listy.
 * Wygląd jest taki sam (te same pokrycia krawędzi), tylko mniej wywołań rysowania.
 * Klasa nie zależy od Minecrafta.
 */
public final class ShapeCache {
    private ShapeCache() {}

    /** Prostokąty względem lewego górnego rogu kształtu. a = mnożnik alfa koloru (1 = pełny). */
    public static final class Shape {
        public int n;
        public int[] x0, y0, x1, y1;
        public float[] a;
    }

    private static final HashMap<Long, Shape> CACHE = new HashMap<>();
    private static final int MAX_ENTRIES = 1024;

    public static Shape rounded(int W, int H, int R) {
        long key = key(0, W, H, R, 0);
        Shape s = CACHE.get(key);
        if (s == null) {
            s = buildRounded(W, H, R);
            put(key, s);
        }
        return s;
    }

    public static Shape ring(int W, int H, int R, int T) {
        long key = key(1, W, H, R, T);
        Shape s = CACHE.get(key);
        if (s == null) {
            s = buildRing(W, H, R, T);
            put(key, s);
        }
        return s;
    }

    private static long key(int kind, int W, int H, int R, int T) {
        return ((long) (W & 0xFFFF) << 44) | ((long) (H & 0xFFFF) << 28) | ((long) (R & 0xFFFF) << 12)
                | ((long) (T & 0xFF) << 4) | kind;
    }

    private static void put(long key, Shape s) {
        if (CACHE.size() >= MAX_ENTRIES) CACHE.clear();   // rozmiary rzadko się zmieniają; to tylko bezpiecznik
        CACHE.put(key, s);
    }

    // ------------------------------------------------------------------ budowanie

    private static final class Builder {
        final List<float[]> rows = new ArrayList<>();   // {x0, x1, y, alfa}: wiersze wysokości 1
        final List<float[]> rects = new ArrayList<>();  // {x0, y0, x1, y1, alfa}: gotowe prostokąty

        void seg(int x0, int x1, int y, float alpha) {
            rows.add(new float[]{x0, x1, y, alpha});
        }

        /** Dokładnie ta sama logika co dawne Gfx.hspan, tylko względem (0,0). */
        void hspan(float x0, float x1, int y) {
            if (x1 <= x0) return;
            int ia = (int) Math.floor(x0);
            int ib = (int) Math.floor(x1);
            if (ia == ib) {
                seg(ia, ia + 1, y, clamp(x1 - x0));
                return;
            }
            seg(ia, ia + 1, y, clamp(ia + 1 - x0));
            if (ib > ia + 1) seg(ia + 1, ib, y, 1f);
            float fb = x1 - ib;
            if (fb > 0.01f) seg(ib, ib + 1, y, clamp(fb));
        }

        void rect(int x0, int y0, int x1, int y1) {
            if (x1 > x0 && y1 > y0) rects.add(new float[]{x0, y0, x1, y1, 1f});
        }

        /** Scala sąsiednie wiersze o identycznym zakresie i alfie w jeden prostokąt. */
        Shape finish() {
            rows.sort(Comparator
                    .<float[]>comparingDouble(r -> r[0])
                    .thenComparingDouble(r -> r[1])
                    .thenComparingDouble(r -> r[3])
                    .thenComparingDouble(r -> r[2]));
            List<float[]> out = new ArrayList<>(rects);
            float[] cur = null;
            for (float[] r : rows) {
                if (cur != null && cur[0] == r[0] && cur[1] == r[1] && cur[4] == r[3] && cur[3] == r[2]) {
                    cur[3] = r[2] + 1;
                } else {
                    cur = new float[]{r[0], r[2], r[1], r[2] + 1, r[3]};
                    out.add(cur);
                }
            }
            Shape s = new Shape();
            s.n = out.size();
            s.x0 = new int[s.n];
            s.y0 = new int[s.n];
            s.x1 = new int[s.n];
            s.y1 = new int[s.n];
            s.a = new float[s.n];
            for (int i = 0; i < s.n; i++) {
                float[] q = out.get(i);
                s.x0[i] = (int) q[0];
                s.y0[i] = (int) q[1];
                s.x1[i] = (int) q[2];
                s.y1[i] = (int) q[3];
                s.a[i] = q[4];
            }
            return s;
        }
    }

    private static float clamp(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    private static Shape buildRounded(int W, int H, int R) {
        Builder b = new Builder();
        for (int j = 0; j < R; j++) {
            float dy = R - j - 0.5f;
            float xe = R - (float) Math.sqrt(Math.max(0.0, (double) R * R - (double) dy * dy));
            b.hspan(xe, W - xe, j);
            b.hspan(xe, W - xe, H - 1 - j);
        }
        b.rect(0, R, W, H - R);
        return b.finish();
    }

    private static Shape buildRing(int W, int H, int R, int T) {
        Builder b = new Builder();
        float Ri = Math.max(0, R - T);
        for (int j = 0; j < R; j++) {
            float dy = R - j - 0.5f;
            float xo = R - (float) Math.sqrt(Math.max(0.0, (double) R * R - (double) dy * dy));
            if (j < T) {
                b.hspan(xo, W - xo, j);
                b.hspan(xo, W - xo, H - 1 - j);
                continue;
            }
            float xi = dy < Ri ? R - (float) Math.sqrt(Math.max(0.0, (double) Ri * Ri - (double) dy * dy)) : R;
            if (xi < xo) xi = xo;
            b.hspan(xo, xi, j);
            b.hspan(W - xi, W - xo, j);
            b.hspan(xo, xi, H - 1 - j);
            b.hspan(W - xi, W - xo, H - 1 - j);
        }
        b.rect(0, R, T, H - R);
        b.rect(W - T, R, W, H - R);
        return b.finish();
    }
}
