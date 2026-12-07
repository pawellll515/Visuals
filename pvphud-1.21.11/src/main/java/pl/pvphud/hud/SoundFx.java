package pl.pvphud.hud;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.LineEvent;

/** Własny, syntetyczny dźwięk alarmu (nie jest to żaden dźwięk Minecrafta). Odtwarzany poza silnikiem dźwięku gry. */
public final class SoundFx {
    private SoundFx() {}

    private static byte[] data;
    private static final float RATE = 44100f;

    /** Metaliczny "brzdęk": nieharmoniczne składowe (jak blacha/dzwon) z szybkim zanikiem i krótkim stuknięciem na początku. */
    private static byte[] build() {
        double[] ratio = {1.0, 2.76, 5.40, 8.93, 13.34};
        double[] amp = {1.0, 0.75, 0.5, 0.32, 0.18};
        double[] decay = {7.0, 9.0, 12.0, 16.0, 22.0};   // im większe, tym szybciej cichnie
        double[] base = {430.0, 365.0};                  // dwa uderzenia, drugie niżej
        double[] start = {0.0, 0.17};
        double total = 0.17 + 0.55;
        int n = (int) (total * RATE);
        double[] mix = new double[n];
        java.util.Random rnd = new java.util.Random(7);
        for (int h = 0; h < base.length; h++) {
            int off = (int) (start[h] * RATE);
            for (int i = 0; off + i < n; i++) {
                double t = i / RATE;
                double v = 0;
                for (int k = 0; k < ratio.length; k++) {
                    v += amp[k] * Math.exp(-decay[k] * t) * Math.sin(2 * Math.PI * base[h] * ratio[k] * t);
                }
                // krótki szum "stuk" w pierwszych milisekundach
                if (t < 0.012) v += (rnd.nextDouble() * 2 - 1) * 2.2 * (1 - t / 0.012);
                mix[off + i] += v * Math.min(1.0, t / 0.0008);
            }
        }
        double peak = 0;
        for (double v : mix) peak = Math.max(peak, Math.abs(v));
        byte[] out = new byte[n * 2];
        for (int i = 0; i < n; i++) {
            short sv = (short) (mix[i] / Math.max(peak, 1e-9) * 0.8 * Short.MAX_VALUE);
            out[i * 2] = (byte) (sv & 0xFF);
            out[i * 2 + 1] = (byte) ((sv >> 8) & 0xFF);
        }
        return out;
    }

    public static void play(float volume) {
        Thread th = new Thread(() -> {
            try {
                if (data == null) data = build();
                AudioFormat fmt = new AudioFormat(RATE, 16, 1, true, false);
                Clip clip = AudioSystem.getClip();
                clip.open(fmt, data, 0, data.length);
                try {
                    var ctl = (javax.sound.sampled.FloatControl) clip.getControl(javax.sound.sampled.FloatControl.Type.MASTER_GAIN);
                    float v = Math.max(0.0001f, Math.min(1f, volume));
                    ctl.setValue(Math.max(ctl.getMinimum(), Math.min(ctl.getMaximum(), (float) (20.0 * Math.log10(v)))));
                } catch (Throwable ignored) {
                }
                clip.addLineListener(ev -> {
                    if (ev.getType() == LineEvent.Type.STOP) clip.close();
                });
                clip.start();
            } catch (Throwable ignored) {
            }
        }, "pvphud-sound");
        th.setDaemon(true);
        th.start();
    }
}
