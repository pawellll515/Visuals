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

/** Efekty ekranowe: po trafieniu (na panelu przeciwnika) i po zabójstwie. Kilka rodzajów do wyboru w menu. */
public final class Fx {
    private Fx() {}

    private static final int[] PALETTE = {0xFFFF5C5C, 0xFFFFD166, 0xFF6BE675, 0xFF4DD2FF, 0xFFB78CFF, 0xFFFF8AD8};
    private static final Random RND = new Random();

    private static final int STAR = 0, SPARK = 1, SQUARE = 2;

    private static final class P {
        float x, y, vx, vy, life, max, grav;
        int size, color, shape;
    }

    private static final class Ring {
        float cx, cy, age, dur, maxR;
        int color;
    }

    private static final class Flash {
        int x, y, w, h, radius, color;
        float age, dur, strength;
    }

    private static final class Later {
        long at;
        Runnable run;
    }

    private static final List<P> PARTS = new ArrayList<>();
    private static final List<Ring> RINGS = new ArrayList<>();
    private static final List<Flash> FLASHES = new ArrayList<>();
    private static final List<Later> LATER = new ArrayList<>();
    private static long lastNs;

    private static boolean attackPending;
    private static boolean killPending;
    private static int targetId = -1;
    private static String targetName = "";
    private static long hitMs;
    private static boolean checkHit;     // czekamy, czy trafienie faktycznie zadało obrażenia
    private static int hurtSnap;
    private static float lastDist = 99f;
    private static net.minecraft.util.math.Vec3d lastPos;

    private static String killText;
    private static long killMs;
    private static net.minecraft.util.math.Vec3d killPos;   // gdzie zginął cel (stopy), dla efektu z kryształami

    // ------------------------------------------------------------ zdarzenia

    public static void onHit(PlayerEntity target) {
        targetId = target.getId();
        targetName = target.getName().getString();
        hitMs = System.currentTimeMillis();
        hurtSnap = target.hurtTime;
        lastPos = null;
        checkHit = ModConfig.I.attackFxEnabled;
    }

    /** Wiadomość na czacie (np. komunikat o śmierci): zawiera nick trafionego i twój nick = zabójstwo. */
    public static void onChat(MinecraftClient mc, String msg) {
        if (ModConfig.I.killFxMode != 1 || targetId < 0 || mc.player == null) return;
        if (System.currentTimeMillis() - hitMs > 5000) return;
        if (mc.player.isDead() || mc.player.getHealth() <= 0f) return;   // to ciebie zabito, nie ty zabiłeś
        String me = mc.player.getName().getString();
        if (targetName.isEmpty() || !msg.contains(targetName) || !msg.contains(me)) return;
        int iMe = msg.indexOf(me), iTarget = msg.indexOf(targetName);
        int order = ModConfig.I.killChatOrder;     // 1: "ja zabiłem ofiarę", 2: "ofiara ... przez mnie"
        if (order == 1 && iMe > iTarget) return;
        if (order == 2 && iTarget > iMe) return;
        Entity victim = mc.world == null ? null : mc.world.getEntityById(targetId);
        killPos = victim != null ? new net.minecraft.util.math.Vec3d(victim.getX(), victim.getY(), victim.getZ()) : lastPos;
        killPending = ModConfig.I.killFxEnabled;
        killText = targetName;
        targetId = -1;
        checkHit = false;
    }

    public static void testAttack() {
        attackPending = true;
    }

    public static void testKill() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player != null) {
            // podgląd: 4 bloki przed tobą
            double yaw = Math.toRadians(mc.player.getYaw());
            killPos = new net.minecraft.util.math.Vec3d(mc.player.getX() - Math.sin(yaw) * 4.0,
                    mc.player.getY(), mc.player.getZ() + Math.cos(yaw) * 4.0);
        }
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
        // gdy ustawiono kolejność nicków, zabójstwo liczy się TYLKO z czatu (tylko on mówi, kto zabił: nie dobił go ktoś inny)
        boolean chatOnly = ModConfig.I.killChatOrder != 0;
        if (e == null || e.isRemoved()) {
            if (chatOnly) return;
            // serwery blokujące pakiety życia/śmierci: cel po prostu znika. Traktujemy to jako zabójstwo tylko w trybie 1,
            // gdy zniknął zaraz po trafieniu i był blisko (nie teleport ani wyjście z zasięgu).
            if (ModConfig.I.killFxMode == 1 && since < 5000 && lastDist <= 12f) {
                killPos = lastPos;
                killPending = ModConfig.I.killFxEnabled;
                killText = targetName;
            }
            targetId = -1;
            checkHit = false;
            return;
        }
        // serwery zamiast usuwać zabitego gracza często teleportują go na spawn: nagły skok pozycji zaraz po trafieniu
        net.minecraft.util.math.Vec3d pos = new net.minecraft.util.math.Vec3d(e.getX(), e.getY(), e.getZ());
        if (!chatOnly && lastPos != null && ModConfig.I.killFxMode == 1 && lastDist <= 12f && pos.distanceTo(lastPos) > 12.0) {
            killPos = lastPos;
            killPending = ModConfig.I.killFxEnabled;
            killText = targetName;
            targetId = -1;
            checkHit = false;
            lastPos = null;
            return;
        }
        lastPos = pos;
        lastDist = mc.player == null ? 99f : (float) mc.player.distanceTo(e);
        if (!(e instanceof LivingEntity le)) return;

        // efekt ataku tylko wtedy, gdy cel FAKTYCZNIE dostał obrażenia (słabe uderzenie / iframe'y nie liczą się)
        if (checkHit) {
            if (le.hurtTime > hurtSnap) {
                attackPending = true;
                checkHit = false;
            } else if (since > 800) {
                checkHit = false;
            }
        }

        // efekt zabójstwa tylko po faktycznej śmierci gracza
        if (!chatOnly && (le.isDead() || le.getHealth() <= 0f || le.deathTime > 0)) {
            killPos = pos;
            killPending = ModConfig.I.killFxEnabled;
            killText = targetName;
            targetId = -1;
            checkHit = false;
        }
    }

    // ------------------------------------------------------------ tworzenie

    private static int pick(boolean rainbow, int color) {
        return rainbow ? PALETTE[RND.nextInt(PALETTE.length)] : color;
    }

    private static void burst(float cx, float cy, int count, boolean rainbow, int color, float speed, int shape,
                              float grav, float life) {
        for (int i = 0; i < count; i++) {
            P p = new P();
            double a = RND.nextDouble() * Math.PI * 2;
            float v = speed * (0.4f + RND.nextFloat() * 0.9f);
            p.x = cx;
            p.y = cy;
            p.vx = (float) Math.cos(a) * v;
            p.vy = (float) Math.sin(a) * v - speed * 0.25f;
            p.max = p.life = life * (0.7f + RND.nextFloat() * 0.6f);
            p.size = shape == SPARK ? 2 : 2 + RND.nextInt(3);
            p.color = pick(rainbow, color);
            p.shape = shape;
            p.grav = grav;
            PARTS.add(p);
        }
    }

    private static void ring(float cx, float cy, float maxR, int color, float dur, long delayMs) {
        Runnable r = () -> {
            Ring g = new Ring();
            g.cx = cx;
            g.cy = cy;
            g.maxR = maxR;
            g.color = color;
            g.dur = dur;
            RINGS.add(g);
        };
        later(delayMs, r);
    }

    private static void later(long delayMs, Runnable r) {
        if (delayMs <= 0) {
            r.run();
            return;
        }
        Later l = new Later();
        l.at = System.currentTimeMillis() + delayMs;
        l.run = r;
        LATER.add(l);
    }

    private static void flash(int x, int y, int w, int h, int radius, int color, float dur, float strength) {
        Flash f = new Flash();
        f.x = x;
        f.y = y;
        f.w = w;
        f.h = h;
        f.radius = radius;
        f.color = color;
        f.dur = dur;
        f.strength = strength;
        FLASHES.add(f);
    }

    private static void spawnAttack(ModConfig k, int w, int h) {
        int[] b = Hud.BOUNDS.get("target");
        float cx = b != null ? b[0] + b[2] / 2f : w / 2f;
        float cy = b != null ? b[1] + b[3] / 2f : h * 0.6f;
        int n = Math.max(1, k.attackFxCount);
        boolean rb = k.attackFxRainbow;
        int col = k.attackFxColor;
        float rad = b != null ? Math.max(b[2], b[3]) * 0.55f : 40f;
        switch (k.attackFxStyle) {
            case 1 -> burst(cx, cy, n * 2, rb, col, 190f, SPARK, 0f, 0.4f);
            case 2 -> burst(cx, cy, n * 2, rb, col, 85f, SQUARE, 150f, 1.0f);
            case 3 -> {
                ring(cx, cy, rad, pick(rb, col), 0.45f, 0);
                ring(cx, cy, rad * 1.25f, pick(rb, col), 0.5f, 110);
                ring(cx, cy, rad * 1.5f, pick(rb, col), 0.55f, 220);
            }
            case 4 -> {
                if (b != null) flash(b[0] - 3, b[1] - 3, b[2] + 6, b[3] + 6, k.targetRadius, pick(rb, col), 0.35f, 0.75f);
                else flash((int) cx - 40, (int) cy - 20, 80, 40, 6, pick(rb, col), 0.35f, 0.75f);
                burst(cx, cy, Math.max(2, n / 2), rb, col, 70f, STAR, 90f, 0.7f);
            }
            case 5 -> {
                burst(cx, cy, n, rb, col, 70f, STAR, 90f, 0.8f);
                burst(cx, cy, n, rb, col, 170f, SPARK, 0f, 0.35f);
                ring(cx, cy, rad, pick(rb, col), 0.45f, 0);
            }
            default -> burst(cx, cy, n, rb, col, 70f, STAR, 90f, 0.8f);
        }
    }

    private static void spawnKill(ModConfig k, int w, int h) {
        if (k.killFxStyle == 5) {   // kryształy 3D w świecie: zamiast napisu i cząsteczek na ekranie
            killText = null;
            pl.pvphud.render.KillCrystals.start(killPos);
            return;
        }
        float cx = w / 2f, cy = h * 0.38f;
        int col = k.killFxColor;
        switch (k.killFxStyle) {
            case 1 -> {   // fajerwerki
                for (int i = 0; i < 5; i++) {
                    float fx = w * (0.22f + RND.nextFloat() * 0.56f);
                    float fy = h * (0.18f + RND.nextFloat() * 0.3f);
                    later(i * 170L, () -> burst(fx, fy, 26, true, 0, 105f, STAR, 70f, 1.0f));
                }
            }
            case 2 -> {   // fala uderzeniowa
                float r = Math.min(w, h) * 0.45f;
                ring(cx, cy, r, col, 0.8f, 0);
                ring(cx, cy, r * 0.8f, col, 0.8f, 140);
                ring(cx, cy, r * 0.6f, col, 0.8f, 280);
                burst(cx, cy, 16, false, col, 90f, SPARK, 0f, 0.5f);
            }
            case 3 -> {   // błysk ekranu
                flash(0, 0, w, h, 0, col, 0.45f, 0.35f);
                burst(cx, cy, 30, true, 0, 170f, SPARK, 0f, 0.5f);
            }
            case 4 -> {   // deszcz konfetti
                for (int i = 0; i < 70; i++) {
                    P p = new P();
                    p.x = RND.nextFloat() * w;
                    p.y = -4f - RND.nextFloat() * 40f;
                    p.vx = (RND.nextFloat() - 0.5f) * 30f;
                    p.vy = 40f + RND.nextFloat() * 60f;
                    p.max = p.life = 1.6f + RND.nextFloat() * 0.8f;
                    p.size = 2 + RND.nextInt(2);
                    p.color = PALETTE[RND.nextInt(PALETTE.length)];
                    p.shape = SQUARE;
                    p.grav = 25f;
                    PARTS.add(p);
                }
            }
            default -> {  // wybuch gwiazdek
                burst(cx, cy, 34, false, col, 130f, STAR, 90f, 0.8f);
                burst(cx, cy, 14, true, 0, 100f, STAR, 90f, 0.8f);
            }
        }
        killMs = System.currentTimeMillis();
    }

    // ------------------------------------------------------------ rysowanie

    public static void render(DrawContext c, MinecraftClient mc, ModConfig k) {
        long now = System.nanoTime();
        float dt = lastNs == 0 ? 0f : Math.min(0.1f, (now - lastNs) / 1e9f);
        lastNs = now;
        int w = c.getScaledWindowWidth(), h = c.getScaledWindowHeight();

        if (attackPending) {
            attackPending = false;
            spawnAttack(k, w, h);
        }
        if (killPending) {
            killPending = false;
            spawnKill(k, w, h);
        }
        long ms = System.currentTimeMillis();
        for (int i = LATER.size() - 1; i >= 0; i--) {
            Later l = LATER.get(i);
            if (ms >= l.at) {
                LATER.remove(i);
                l.run.run();
            }
        }

        for (int i = FLASHES.size() - 1; i >= 0; i--) {
            Flash f = FLASHES.get(i);
            f.age += dt;
            if (f.age >= f.dur) {
                FLASHES.remove(i);
                continue;
            }
            float a = f.strength * (1f - f.age / f.dur);
            int col = Gfx.withAlpha(f.color | 0xFF000000, a);
            if (f.radius > 0) Gfx.rounded(c, f.x, f.y, f.w, f.h, f.radius, col);
            else c.fill(f.x, f.y, f.x + f.w, f.y + f.h, col);
        }

        for (int i = RINGS.size() - 1; i >= 0; i--) {
            Ring g = RINGS.get(i);
            g.age += dt;
            if (g.age >= g.dur) {
                RINGS.remove(i);
                continue;
            }
            float t = g.age / g.dur;
            int r = Math.max(2, (int) (g.maxR * (1f - (1f - t) * (1f - t))));
            int col = Gfx.withAlpha(g.color | 0xFF000000, 1f - t);
            Gfx.ring(c, (int) g.cx - r, (int) g.cy - r, r * 2, r * 2, r, col);
            if (r > 3) Gfx.ring(c, (int) g.cx - r + 1, (int) g.cy - r + 1, r * 2 - 2, r * 2 - 2, r - 1, Gfx.withAlpha(col, 0.6f));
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
            p.vy += p.grav * dt;
            int col = Gfx.withAlpha(p.color, Math.min(1f, p.life / p.max * 1.5f));
            switch (p.shape) {
                case SPARK -> {
                    for (int j = 0; j < 5; j++) {
                        int px = (int) (p.x - p.vx * 0.012f * j);
                        int py = (int) (p.y - p.vy * 0.012f * j);
                        c.fill(px, py, px + 2, py + 2, Gfx.withAlpha(col, 1f - j / 5f));
                    }
                }
                case SQUARE -> c.fill((int) p.x, (int) p.y, (int) p.x + p.size, (int) p.y + p.size, col);
                default -> star(c, (int) p.x, (int) p.y, p.size, col);
            }
        }

        if (killText != null && k.killFxText) {
            long age = System.currentTimeMillis() - killMs;
            if (age < 1600) {
                float a = age < 1100 ? 1f : 1f - (age - 1100) / 500f;
                float pop = age < 150 ? 1.4f - age / 150f * 0.4f : 1f;
                String t = "ZABITO  " + killText;
                var tr = mc.textRenderer;
                c.getMatrices().pushMatrix();
                c.getMatrices().translate(w / 2f, h * 0.3f);
                c.getMatrices().scale(2f * pop, 2f * pop);
                c.drawText(tr, t, -tr.getWidth(t) / 2, 0, Gfx.withAlpha(k.killFxColor | 0xFF000000, a), true);
                c.getMatrices().popMatrix();
            }
        }
    }

    private static void star(DrawContext c, int x, int y, int s, int color) {
        c.fill(x - s, y, x + s + 1, y + 1, color);
        c.fill(x, y - s, x + 1, y + s + 1, color);
        c.fill(x - 1, y - 1, x + 2, y + 2, color);
    }
}
