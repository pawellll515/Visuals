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

    private static byte[] build() {
        // trzy opadające "bipy": 1320 Hz, 990 Hz, 660 Hz, mieszanka sinusa i fali prostokątnej
        double[] freq = {1320, 990, 660};
        double[] len = {0.08, 0.08, 0.16};
        double gap = 0.03;
        int total = 0;
        for (double l : len) total += (int) ((l + gap) * RATE);
        byte[] out = new byte[total * 2];
        int pos = 0;
        for (int n = 0; n < freq.length; n++) {
            int samples = (int) (len[n] * RATE);
            for (int i = 0; i < samples; i++) {
                double t = i / RATE;
                double ph = 2 * Math.PI * freq[n] * t;
                double v = 0.65 * Math.sin(ph) + 0.35 * Math.signum(Math.sin(ph));
                double env = Math.min(1.0, i / (0.004 * RATE)) * Math.min(1.0, (samples - i) / (0.02 * RATE));
                short sv = (short) (v * env * 0.5 * Short.MAX_VALUE);
                out[pos * 2] = (byte) (sv & 0xFF);
                out[pos * 2 + 1] = (byte) ((sv >> 8) & 0xFF);
                pos++;
            }
            pos += (int) (gap * RATE);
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
