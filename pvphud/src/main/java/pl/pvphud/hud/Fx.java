package pl.pvphud.hud;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import pl.pvphud.ModConfig;
import pl.pvphud.util.Gfx;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Efekty: kolorowe gwiazdki na panelu przeciwnika po trafieniu oraz efekt zabójstwa (gwiazdki + napis). */
public final class Fx {
    private Fx() {}

    private static final int[] PALETTE = {0xFFFF5C5C, 0xFFFFD166, 0xFF6BE675, 0xFF4DD2FF, 0xFFB78CFF, 0xFFFF8AD8};
    private static final Random RND = new Random();

    private static final class P {
        float x, y, vx, vy, life, max;
        int size, color;
    }

    private static final List<P> PARTS = new ArrayList<>();
    private static long lastNs;

    private static boolean attackPending;
    private static boolean killPending;
    private static int targetId = -1;
    private static String targetName = "";
    private static long hitMs;

    private static String killText;
    private static long killMs;

    // ------------------------------------------------------------ zdarzenia

    public static void onHit(PlayerEntity target) {
        targetId = target.getId();
        targetName = target.getName().getString();
        hitMs = System.currentTimeMillis();
        attackPending = ModConfig.I.attackFxEnabled;
    }

    public static void testAttack() {
        attackPending = true;
    }

    public static void testKill() {
        killPending = true;
        killText = "Test";
    }

    /** Wykrywa zabójstwo: trafiony przez nas gracz zginął (albo zniknął tuż po trafieniu). */
    public static void tick(MinecraftClient mc) {
        if (mc.world == null || targetId < 0) return;
        long since = System.currentTimeMillis() - hitMs;
        if (since > 5000) {
            targetId = -1;
            return;
        }
        Entity e = mc.world.getEntityById(targetId);
        boolean dead = e instanceof LivingEntity le && (le.isDead() || le.getHealth() <= 0f);
        boolean gone = e == null && since < 2000;
        if (dead || gone) {
            killPending = ModConfig.I.killFxEnabled;
            killText = targetName;
            targetId = -1;
        }
    }

    // ------------------------------------------------------------ rysowanie

    private static void burst(float cx, float cy, int count, boolean rainbow, int color, float speed) {
        for (int i = 0; i < count; i++) {
            P p = new P();
            double a = RND.nextDouble() * Math.PI * 2;
            float v = speed * (0.4f + RND.nextFloat() * 0.9f);
            p.x = cx;
            p.y = cy;
            p.vx = (float) Math.cos(a) * v;
            p.vy = (float) Math.sin(a) * v - speed * 0.25f;
            p.max = p.life = 0.55f + RND.nextFloat() * 0.5f;
            p.size = 2 + RND.nextInt(3);
            p.color = rainbow ? PALETTE[RND.nextInt(PALETTE.length)] : color;
            PARTS.add(p);
        }
    }

    public static void render(DrawContext c, MinecraftClient mc, ModConfig k) {
        long now = System.nanoTime();
        float dt = lastNs == 0 ? 0f : Math.min(0.1f, (now - lastNs) / 1e9f);
        lastNs = now;
        int w = c.getScaledWindowWidth(), h = c.getScaledWindowHeight();

        if (attackPending) {
            attackPending = false;
            int[] b = Hud.BOUNDS.get("target");
            float cx = b != null ? b[0] + b[2] / 2f : w / 2f;
            float cy = b != null ? b[1] + b[3] / 2f : h * 0.6f;
            burst(cx, cy, Math.max(1, k.attackFxCount), k.attackFxRainbow, k.attackFxColor, 70f);
        }
        if (killPending) {
            killPending = false;
            burst(w / 2f, h * 0.38f, 34, false, k.killFxColor, 130f);
            burst(w / 2f, h * 0.38f, 14, true, 0, 100f);
            killMs = System.currentTimeMillis();
        }

        for (int i = PARTS.size() - 1; i >= 0; i--) {
            P p = PARTS.get(i);
            p.life -= dt;
            if (p.life <= 0) {
                PARTS.remove(i);
                continue;
            }
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.vy += 90f * dt;
            star(c, (int) p.x, (int) p.y, p.size, Gfx.withAlpha(p.color, p.life / p.max));
        }

        if (killText != null && k.killFxText) {
            long age = System.currentTimeMillis() - killMs;
            if (age < 1600) {
                float a = age < 1100 ? 1f : 1f - (age - 1100) / 500f;
                float pop = age < 150 ? 1.4f - age / 150f * 0.4f : 1f;
                String t = "ZABITO  " + killText;
                var tr = mc.textRenderer;
                c.getMatrices().push();
                c.getMatrices().translate(w / 2f, h * 0.3f, 300f);
                c.getMatrices().scale(2f * pop, 2f * pop, 1f);
                c.drawText(tr, t, -tr.getWidth(t) / 2, 0, Gfx.withAlpha(k.killFxColor | 0xFF000000, a), true);
                c.getMatrices().pop();
            }
        }
    }

    private static void star(DrawContext c, int x, int y, int s, int color) {
        c.fill(x - s, y, x + s + 1, y + 1, color);
        c.fill(x, y - s, x + 1, y + s + 1, color);
        c.fill(x - 1, y - 1, x + 2, y + 2, color);
    }
}
