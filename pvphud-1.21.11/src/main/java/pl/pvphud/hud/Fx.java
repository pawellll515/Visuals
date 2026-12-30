package pl.pvphud.hud;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.Ownable;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.world.GameMode;
import pl.pvphud.ModConfig;
import pl.pvphud.render.KillEffects;
import pl.pvphud.util.Gfx;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Efekty ekranowe: po trafieniu (na panelu przeciwnika) i po zabójstwie. Kilka rodzajów do wyboru w menu. */
public final class Fx {
    private Fx() {}

    private static final int[] PALETTE = {0xFFFF5C5C, 0xFFFFD166, 0xFF6BE675, 0xFF4DD2FF, 0xFFB78CFF, 0xFFFF8AD8};
    private static final Random RND = new Random();
    private static final long KILL_WINDOW_MS = 5000;   // jak długo po trafieniu śmierć celu liczy się jako nasze zabójstwo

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
    private static int targetId = -1;
    private static String targetName = "";
    private static long hitMs;
    private static net.minecraft.util.math.Vec3d lastPos;   // ostatnia pozycja trafionego (gdy serwer już go usunął)
    private static boolean checkHit;     // czekamy, czy trafienie faktycznie zadało obrażenia
    private static int hurtSnap;

    // Zabójstwo bez pakietu śmierci: serwer po prostu usuwa ofiarę, przenosi ją albo daje jej tryb widza.
    private static final float LOW_HP = 12f;              // 6 serc: próg dla "pełne życie i przeniesienie"
    private static final float VANISH_HP = 8f;            // 4 serca: tylko tak słaby cel mógł zginąć od ciosu i zniknąć
    private static final long VANISH_WAIT_MS = 500;       // tyle czekamy, czy cel albo jego perła jeszcze się pojawi
    private static long goneMs;                           // kiedy cel zniknął (0 = już rozstrzygnięte)
    private static long pearlMs;                          // ostatnio widziana perła celu
    private static java.util.UUID targetUuid;
    private static net.minecraft.util.math.Vec3d hitPos;  // gdzie stał w chwili ostatniego uderzenia
    private static net.minecraft.util.math.Vec3d myPos;
    private static Object hitWorld, hitPlayer;
    private static float lastHp, minHp;
    private static boolean gone;          // cel już usunięty (czekamy jeszcze na komunikat)
    private static boolean noGuess;       // sam się przeniosłem, więc znikanie graczy nic nie znaczy
    private static boolean hitSpectator;
    private static String title = "", subtitle = "";
    private static long titleMs, subtitleMs;

    // ------------------------------------------------------------ zdarzenia

    public static void onHit(PlayerEntity target) {
        System.out.println("[PvpHUD kill] trafiony gracz " + target.getName().getString() + " id=" + target.getId());
        targetId = target.getId();
        targetName = target.getName().getString();
        hitMs = System.currentTimeMillis();
        lastPos = new net.minecraft.util.math.Vec3d(target.getX(), target.getY(), target.getZ());
        hurtSnap = target.hurtTime;
        checkHit = ModConfig.I.attackFxEnabled;

        MinecraftClient mc = MinecraftClient.getInstance();
        targetUuid = target.getUuid();
        hitPos = lastPos;
        hitWorld = mc.world;
        hitPlayer = mc.player;
        myPos = null;
        lastHp = minHp = target.getHealth() + target.getAbsorptionAmount();
        gone = false;
        goneMs = 0;
        pearlMs = 0;
        noGuess = false;
        hitSpectator = isSpectator(mc);
    }

    /** Cel ma w tabie tryb widza. */
    private static boolean isSpectator(MinecraftClient mc) {
        PlayerListEntry entry = listEntry(mc);
        return entry != null && entry.getGameMode() == GameMode.SPECTATOR;
    }

    private static PlayerListEntry listEntry(MinecraftClient mc) {
        return mc.getNetworkHandler() == null || targetUuid == null ? null : mc.getNetworkHandler().getPlayerListEntry(targetUuid);
    }

    /**
     * Multiplayer: serwer wysyła pakiet śmierci (status 3) każdemu graczowi, który widzi umierającego. Jeśli to ten,
     * kogo przed chwilą uderzyliśmy, liczymy to jako nasze zabójstwo. Wołane z mixina na ClientPlayNetworkHandler.
     */
    public static void onDeathPacket(Entity dead) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (dead == null || mc.player == null) return;
        String why = null;
        if (targetId < 0) why = "brak ostatnio trafionego gracza (lub już obsłużone)";
        else if (dead.getId() != targetId) why = "zginął inny byt niż ostatnio trafiony (id " + dead.getId() + " vs " + targetId + ")";
        else if (System.currentTimeMillis() - hitMs > KILL_WINDOW_MS) why = "trafienie starsze niż 5 s";
        else if (mc.player.isDead() || mc.player.getHealth() <= 0f) why = "to ty zginąłeś";
        if (dead instanceof PlayerEntity) {
            System.out.println("[PvpHUD kill] pakiet śmierci gracza " + dead.getName().getString()
                    + (why == null ? " -> ZABÓJSTWO" : " -> pominięto: " + why));
        }
        if (why != null) return;
        startKill(new net.minecraft.util.math.Vec3d(dead.getX(), dead.getY(), dead.getZ()));
    }

    /**
     * Serwery z własnymi pojedynkami anulują prawdziwą śmierć, więc zostaje komunikat (czat, pasek nad hotbarem lub
     * napis na ekranie). Liczy się tylko komunikat z nickiem ostatnio trafionego, który mówi, że to TY go zabiłeś.
     */
    public static void onChat(MinecraftClient mc, String msg, boolean overlay) {
        if (targetId < 0 || mc.player == null || msg == null) return;
        if (System.currentTimeMillis() - hitMs > KILL_WINDOW_MS) return;
        if (mc.player.isDead() || mc.player.getHealth() <= 0f) return;
        if (mc.world == null || mc.world != hitWorld) return;
        String me = mc.player.getName().getString();
        if (targetName.isEmpty() || me.isEmpty() || targetName.equals(me)) return;
        if (!msg.contains(targetName)) return;
        int result = KillText.read(msg, me, targetName, overlay);
        System.out.println("[PvpHUD kill] komunikat o celu" + (result == KillText.KILL ? " -> ZABÓJSTWO: "
                : result == KillText.LOSS ? " -> PRZEGRANA: " : " (pominięty): ") + msg);
        if (result == KillText.LOSS) {       // koniec walki: znikanie przeciwnika czy tryb widza nic już nie znaczą
            targetId = -1;
            checkHit = false;
            return;
        }
        if (result != KillText.KILL) return;
        Entity victim = mc.world.getEntityById(targetId);
        net.minecraft.util.math.Vec3d pos = victim != null
                ? new net.minecraft.util.math.Vec3d(victim.getX(), victim.getY(), victim.getZ()) : lastPos;
        if (pos != null) startKill(pos);
    }

    /** Duży napis na środku ekranu (tytuł / podtytuł), np. "ZABÓJSTWO" + nick ofiary. */
    public static void onTitle(String text, boolean sub) {
        long now = System.currentTimeMillis();
        if (sub) {
            subtitle = text;
            subtitleMs = now;
        } else {
            title = text;
            titleMs = now;
        }
        String both = (now - titleMs < 1000 ? title : "") + " " + (now - subtitleMs < 1000 ? subtitle : "");
        onChat(MinecraftClient.getInstance(), both, true);
    }

    private static void startKill(net.minecraft.util.math.Vec3d feet) {
        targetId = -1;
        checkHit = false;
        System.out.println("[PvpHUD kill] start efektu " + ModConfig.I.killFx + ", włączony=" + ModConfig.I.killFxEnabled);
        if (ModConfig.I.killFxEnabled) KillEffects.play(feet);
    }

    private static void guessKill(String why, net.minecraft.util.math.Vec3d pos) {
        System.out.println("[PvpHUD kill] " + why + " -> ZABÓJSTWO");
        startKill(pos);
    }

    public static void testAttack() {
        attackPending = true;
    }

    /**
     * Efekt ataku oraz zabójstwo po życiu trafionego gracza. Drugie źródło to pakiet śmierci (onDeathPacket),
     * więc nie trzeba niczego ustawiać pod konkretny serwer.
     */
    public static void tick(MinecraftClient mc) {
        if (mc.world == null || targetId < 0) return;
        long since = System.currentTimeMillis() - hitMs;
        // po mojej śmierci, respawnie albo zmianie świata znikający gracze to nie zabójstwa
        if (since > KILL_WINDOW_MS || mc.world != hitWorld || mc.player == null || mc.player != hitPlayer
                || mc.player.isDead() || mc.player.getHealth() <= 0f) {
            targetId = -1;
            checkHit = false;
            return;
        }
        net.minecraft.util.math.Vec3d mine = new net.minecraft.util.math.Vec3d(mc.player.getX(), mc.player.getY(), mc.player.getZ());
        if (myPos != null && mine.distanceTo(myPos) > 8) noGuess = true;
        myPos = mine;

        // cel dostał tryb widza tuż po trafieniu (nadal jest w tabie, więc nie wyszedł z serwera)
        if (!noGuess && !hitSpectator && since < 3000 && isSpectator(mc)) {
            guessKill("tryb widza", lastPos);
            return;
        }

        watchPearls(mc);
        boolean pearl = pearlMs != 0 && System.currentTimeMillis() - pearlMs < 3000;

        Entity e = mc.world.getEntityById(targetId);
        if (e == null || e.isRemoved()) {
            checkHit = false;
            if (!gone) {
                gone = true;
                goneMs = System.currentTimeMillis();
            } else if (goneMs != 0 && System.currentTimeMillis() - goneMs >= VANISH_WAIT_MS) {
                // samo zniknięcie to za mało (perła, teleport): potrzebne mało życia albo wypadnięte itemy
                boolean near = lastPos != null && mine.distanceTo(lastPos) < 32;
                boolean quick = goneMs - hitMs < 1200;
                int drops = lastPos == null ? 0 : freshDrops(mc, lastPos);
                boolean kill = !noGuess && !pearl && near && quick && listEntry(mc) != null
                        && (lastHp <= VANISH_HP || drops >= 3);
                System.out.println("[PvpHUD kill] cel zniknął: " + (goneMs - hitMs) + " ms po trafieniu, hp=" + lastHp
                        + ", itemy=" + drops + ", perła=" + pearl + ", blisko=" + near
                        + " -> " + (kill ? "ZABÓJSTWO" : "czekam na komunikat"));
                goneMs = 0;
                if (kill) startKill(lastPos);
            }
            return;   // targetId zostaje: komunikat o zabójstwie może przyjść chwilę później
        }
        gone = false;
        lastPos = new net.minecraft.util.math.Vec3d(e.getX(), e.getY(), e.getZ());
        if (!(e instanceof LivingEntity le)) return;
        lastHp = le.getHealth() + le.getAbsorptionAmount();
        minHp = Math.min(minHp, lastHp);

        // "respawn" bez śmierci: cel miał mało życia, nagle ma pełne i jest daleko (perła życia nie odnawia)
        if (!noGuess && !pearl && since < 1500 && minHp <= LOW_HP && le.getHealth() >= le.getMaxHealth() - 0.5f
                && lastPos.distanceTo(hitPos) > 14) {
            guessKill("pełne życie i przeniesienie", hitPos);
            return;
        }

        // efekt ataku tylko wtedy, gdy cel FAKTYCZNIE dostał obrażenia (słabe uderzenie / iframe'y nie liczą się)
        if (checkHit) {
            if (le.hurtTime > hurtSnap) {
                attackPending = true;
                checkHit = false;
            } else if (since > 800) {
                checkHit = false;
            }
        }

        // zabójstwo po życiu celu (singleplayer, a w multiplayerze serwery, które aktualizują życie, ale nie wysyłają pakietu)
        if ((le.isDead() || le.getHealth() <= 0f || le.deathTime > 0)) {
            startKill(new net.minecraft.util.math.Vec3d(e.getX(), e.getY(), e.getZ()));
        }
    }

    /** Perła rzucona przez cel (po właścicielu, a gdy serwer go nie podaje: świeża perła tuż przy celu). */
    private static void watchPearls(MinecraftClient mc) {
        Entity target = mc.world.getEntityById(targetId);
        for (Entity e : mc.world.getEntities()) {
            if (e.getType() != EntityType.ENDER_PEARL) continue;
            Entity owner = e instanceof Ownable o ? o.getOwner() : null;
            boolean his = owner != null ? targetUuid.equals(owner.getUuid())
                    : e.age < 10 && lastPos != null && e.squaredDistanceTo(target != null ? target.getX() : lastPos.x,
                            target != null ? target.getY() + 1.5 : lastPos.y + 1.5,
                            target != null ? target.getZ() : lastPos.z) < 9;
            if (his) pearlMs = System.currentTimeMillis();
        }
    }

    /** Ile świeżych itemów leży tam, gdzie zniknął cel (ekwipunek wypada przy śmierci). */
    private static int freshDrops(MinecraftClient mc, net.minecraft.util.math.Vec3d pos) {
        int n = 0;
        for (Entity e : mc.world.getEntities()) {
            if (e.getType() == EntityType.ITEM && e.age < 30 && e.squaredDistanceTo(pos.x, pos.y + 0.8, pos.z) < 9) n++;
        }
        return n;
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

    }

    private static void star(DrawContext c, int x, int y, int s, int color) {
        c.fill(x - s, y, x + s + 1, y + 1, color);
        c.fill(x, y - s, x + 1, y + s + 1, color);
        c.fill(x - 1, y - 1, x + 2, y + 2, color);
    }
}
