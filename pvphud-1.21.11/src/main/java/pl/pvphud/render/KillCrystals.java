package pl.pvphud.render;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.Model;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.command.ModelCommandRenderer;
import net.minecraft.client.render.command.RenderCommandQueue;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.state.ArmedEntityRenderState;
import net.minecraft.client.render.entity.state.BipedEntityRenderState;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.entity.EntityPose;
import net.minecraft.item.ItemStack;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.text.Text;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import pl.pvphud.hud.ArmorLayers;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Random;

/**
 * Efekt zabójstwa: 6 kryształów 3D przylatuje z nieba, ustawia się w półkole nad zabitym graczem i strzela w niego
 * laserami. Po chwili kryształy odlatują w niebo, coraz szybciej (bez teleportacji).
 *
 * Etap 1: kryształy, lasery, przylot i odlot. Etap 2: uniesienie ciała bez przechyłu śmierci.
 * Etap 3: ciało zostaje w świecie (po usunięciu przez serwer rysujemy jego ostatni stan), stopniowo robi się przezroczyste i rozpada się
 * na lecące w górę piksele.
 */
public final class KillCrystals {
    private KillCrystals() {}

    private static final int N = 6;
    // niebieski, zielony, żółty, pomarańczowy, czerwony, fioletowy
    private static final int[] COLORS = {0x3D8BFF, 0x3DDC6B, 0xFFE23D, 0xFF9A2E, 0xFF3D3D, 0xA855FF};

    // oś czasu (sekundy)
    private static final float STAGGER = 0.09f;       // opóźnienie między kolejnymi kryształami
    private static final float ARRIVE = 1.0f;         // przelot z nieba (hamowanie przy lądowaniu)
    private static final float LASER_DELAY = 0.15f;   // po przylocie zaczyna strzelać
    // lasery strzelają po kolei: żółty, niebieski, czerwony, zielony, fioletowy, pomarańczowy (indeksy w COLORS)
    private static final int[] FIRE_ORDER = {2, 0, 4, 1, 5, 3};
    private static final float[] FIRE_DUR = {0.75f, 0.5f, 0.75f, 0.75f, 0.75f, 0.75f};
    private static final float LASER_TIME = 4.25f;    // suma czasów strzelania
    private static final float LASER_FADE = 0.4f;    // jak długo laser gaśnie po końcu swojego slotu
    private static final float HOLD_AFTER = 1.0f;     // po laserach kryształy jeszcze chwilę wiszą
    private static final float DEPART = 1.2f;         // odlot z przyspieszeniem

    private static final float T_LASER_START = (N - 1) * STAGGER + ARRIVE + LASER_DELAY;   // wszystkie już wiszą
    private static final float T_LASER_END = T_LASER_START + LASER_TIME + LASER_FADE;
    private static final float[] FIRE_OFF = new float[N];      // początek strzału kryształu i (względem T_LASER_START)
    private static final float[] FIRE_LEN = new float[N];

    static {
        float acc = 0f;
        for (int k = 0; k < N; k++) {
            FIRE_OFF[FIRE_ORDER[k]] = acc;
            FIRE_LEN[FIRE_ORDER[k]] = FIRE_DUR[k];
            acc += FIRE_DUR[k];
        }
    }
    private static final float T_DEPART = T_LASER_END + HOLD_AFTER;
    private static final float T_TOTAL = T_DEPART + (N - 1) * STAGGER + DEPART;

    // rozpływanie ciała: od początku laserów do ich końca; ciało zostaje w świecie do T_RELEASE
    private static final float T_DISSOLVE_START = T_LASER_START;
    private static final float T_DISSOLVE_END = T_LASER_END;
    private static final float T_RELEASE = T_LASER_END + 0.15f;

    private static final float SKY = 34f;             // z jakiej wysokości przylatują
    private static final float ARC_RADIUS = 3.2f;
    private static final float ARC_BASE = 1.8f;       // wysokość środka łuku nad stopami
    private static final float ARC_HEIGHT = 2.4f;     // szczyt łuku = ARC_BASE + ARC_HEIGHT (ok. 4 bloki nad ziemią)

    private static final Random RNG = new Random();

    private static boolean registered;
    static final int CRYSTALS = 0, HAMMER = 1, RAY = 2, VAN = 3, CUBE = 4, KNIGHT = 5, HOLE = 6, ANVIL = 7, HANDS = 8, DRAGON = 9, UFO = 10, REAPER = 11;
    private static int mode;                                  // który efekt trwa
    private static boolean active;
    private static long startNs;
    private static double ox, oy, oz;                         // pozycja stóp zabitego
    private static final double[] HX = new double[N], HY = new double[N], HZ = new double[N];   // pozycje zawisu
    private static final float[] SX = new float[N], SZ = new float[N];                           // boczne przesunięcie startu
    private static final float[] PH = new float[N];                                              // faza (kołysanie, lasery)

    // bieżące pozycje kryształów (świat) w tej klatce
    private static final double[] CX = new double[N], CY = new double[N], CZ = new double[N];
    private static final boolean[] VIS = new boolean[N];

    /** Uruchamia efekt na pozycji zabitego gracza (stopy). Null = nic. */
    public static void start(Vec3d feet) {
        MinecraftClient mc = MinecraftClient.getInstance();
        System.out.println("[PvpHUD kill] KillCrystals.start feet=" + feet);
        if (feet == null || mc.world == null) return;
        register();
        mode = CRYSTALS;
        ox = feet.x;
        oy = feet.y;
        oz = feet.z;

        // półkole w pionowej płaszczyźnie zwróconej do kamery
        double dx = 0, dz = 1;
        if (mc.gameRenderer != null && mc.gameRenderer.getCamera() != null) {
            Vec3d cp = mc.gameRenderer.getCamera().getCameraPos();
            dx = cp.x - ox;
            dz = cp.z - oz;
        }
        double dl = Math.sqrt(dx * dx + dz * dz);
        if (dl < 1e-3) {
            dx = 0;
            dz = 1;
        } else {
            dx /= dl;
            dz /= dl;
        }
        double rx = -dz, rz = dx;                 // poziomy wektor w prawo od kamery
        for (int i = 0; i < N; i++) {
            double th = Math.toRadians(25 + 130.0 * i / (N - 1));
            double x = Math.cos(th) * ARC_RADIUS;
            double y = ARC_BASE + Math.sin(th) * ARC_HEIGHT;
            HX[i] = ox + rx * x + dx * 0.3;
            HY[i] = oy + y;
            HZ[i] = oz + rz * x + dz * 0.3;
            double a = RNG.nextDouble() * Math.PI * 2;
            SX[i] = (float) Math.cos(a) * 5f;
            SZ[i] = (float) Math.sin(a) * 5f;
            PH[i] = RNG.nextFloat() * 6.2832f;
        }
        startNs = System.nanoTime();
        lastNs = 0L;
        emitAcc = 0f;
        pn = 0;
        bodyAlpha = 1f;
        active = true;
        adoptCandidate();
    }

    private static void register() {
        if (registered) return;
        registered = true;
        WorldRenderEvents.AFTER_ENTITIES.register(KillCrystals::render);
        WorldRenderEvents.BEFORE_ENTITIES.register(KillCrystals::renderGhost);
    }

    /** Start obsługi ciała dla pozostałych efektów (rysują je KillHammer / KillRay). */
    static void beginBody(Vec3d feet, int effect) {
        register();
        mode = effect;
        ox = feet.x;
        oy = feet.y;
        oz = feet.z;
        startNs = System.nanoTime();
        lastNs = 0L;
        pn = 0;
        bodyAlpha = 1f;
        active = true;
        adoptCandidate();
    }

    public static boolean isHammer() { return mode == HAMMER; }
    public static boolean isRay() { return mode == RAY; }
    public static boolean isVan() { return mode == VAN; }
    public static boolean isCube() { return mode == CUBE; }
    public static boolean isKnight() { return mode == KNIGHT; }
    public static boolean isHole() { return mode == HOLE; }
    public static boolean isAnvil() { return mode == ANVIL; }
    public static boolean isHands() { return mode == HANDS; }
    public static boolean isDragon() { return mode == DRAGON; }
    public static boolean isUfo() { return mode == UFO; }
    public static boolean isReaper() { return mode == REAPER; }

    /** Poza zależna od efektu (po cleanBody): przy młocie ofiara obraca się i patrzy na niego. */
    public static void aimBody(LivingEntityRenderState st) {
        if (mode == HAMMER) KillHammer.aimBody(st);
        else if (mode == RAY) KillRay.aimBody(st);
        else if (mode == VAN) KillVan.aimBody(st);
        else if (mode == CUBE) KillCube.aimBody(st);
        else if (mode == KNIGHT) KillKnight.aimBody(st);
        else if (mode == HOLE) KillHole.aimBody(st);
        else if (mode == ANVIL) KillAnvil.aimBody(st);
        else if (mode == HANDS) KillHands.aimBody(st);
        else if (mode == DRAGON) KillDragon.aimBody(st);
        else if (mode == UFO) KillUfo.aimBody(st);
        else if (mode == REAPER) KillReaper.aimBody(st);
    }

    // ---------------- ciało zabitego (wołane z mixina renderera gracza) ----------------

    private static final float LIFT = 0.5f;           // o ile unosi się ciało
    private static boolean bodyPushed;

    /**
     * Unosi umierającego gracza o 0.5 bloku i nadaje mu luźną pozycję "bez grawitacji". Zwraca true, gdy to ten gracz
     * (wtedy mixin zeruje też przechył śmierci). Po rysowaniu trzeba wywołać endBody.
     */
    public static boolean applyBody(float deathTime, double x, double y, double z, MatrixStack ms) {
        bodyPushed = false;
        if (!active) return false;
        if (!ghostRendering) {
            if (deathTime <= 0f) return false;
            double dx = x - ox, dz = z - oz, dy = y - oy;
            if (dx * dx + dz * dz > 9.0 || Math.abs(dy) > 2.0) return false;     // to nie ten gracz
        }
        float t = (System.nanoTime() - startNs) / 1.0e9f;
        bodyT = t;
        bodyAlpha = mode == HAMMER ? KillHammer.bodyAlpha(t) : mode == RAY ? KillRay.bodyAlpha(t) : mode == VAN ? KillVan.bodyAlpha(t) : mode == CUBE ? KillCube.bodyAlpha(t) : mode == KNIGHT ? KillKnight.bodyAlpha(t) : mode == HOLE ? KillHole.bodyAlpha(t) : mode == ANVIL ? KillAnvil.bodyAlpha(t) : mode == HANDS ? KillHands.bodyAlpha(t) : mode == DRAGON ? KillDragon.bodyAlpha(t) : mode == UFO ? KillUfo.bodyAlpha(t) : mode == REAPER ? KillReaper.bodyAlpha(t) : alphaAt(t);
        bodyHide = bodyAlpha < 0.995f && (bodyAlpha <= 0.02f || RNG.nextFloat() > (float) Math.pow(bodyAlpha, 0.7));
        if (mode != CRYSTALS) {
            bodyU = 1f;
            limbPh = 0f;
            limbAm = 0f;
            ms.push();
            bodyPushed = true;
            if (mode == HAMMER) KillHammer.transformBody(ms, x, y, z, t);
            else if (mode == RAY) KillRay.transformBody(ms, x, y, z, t);
            else if (mode == VAN) KillVan.transformBody(ms, x, y, z, t);
            else if (mode == CUBE) KillCube.transformBody(ms, x, y, z, t);
            else if (mode == KNIGHT) KillKnight.transformBody(ms, x, y, z, t);
            else if (mode == HOLE) KillHole.transformBody(ms, x, y, z, t);
            else if (mode == ANVIL) KillAnvil.transformBody(ms, x, y, z, t);
            else if (mode == HANDS) KillHands.transformBody(ms, x, y, z, t);
            else if (mode == DRAGON) KillDragon.transformBody(ms, x, y, z, t);
            else if (mode == UFO) KillUfo.transformBody(ms, x, y, z, t);
            else KillReaper.transformBody(ms, x, y, z, t);
            return true;
        }
        float u = smooth(t / 0.5f);                                          // płynne wznoszenie
        bodyU = u;
        float bob = 0.07f * (float) Math.sin(t * 1.5f) * u;
        limbPh = t * 1.6f;
        limbAm = u * (0.8f + 0.25f * (float) Math.sin(t * 0.8f));
        ms.push();
        bodyPushed = true;
        ms.translate(0.0, LIFT * u + bob, 0.0);
        // ciało zostaje w pionie; tylko ledwo zauważalne kołysanie wokół środka tułowia
        ms.translate(0.0, 0.9, 0.0);
        ms.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(u * 28f * (float) Math.sin(t * 0.45f)));      // powolny obrót
        ms.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(u * 6f * (float) Math.sin(t * 0.7f + 1f)));
        ms.multiply(RotationAxis.POSITIVE_X.rotationDegrees(u * (-9f + 5f * (float) Math.sin(t * 0.9f))));  // lekko odchylony do tyłu
        ms.translate(0.0, -0.9, 0.0);
        return true;
    }

    /**
     * Czysty model zabitego gracza: bez zbroi, elytry, peleryny i przedmiotów (w rękach, na głowie, luneta, strzały,
     * papuga), zawsze w pozie stojącej (bez lotu na elytrze, pływania, skradania, jazdy) i patrzący prosto przed siebie.
     */
    public static void cleanBody(LivingEntityRenderState st) {
        try {
            st.pitch = 0f;
            st.relativeHeadYaw = 0f;
            st.pose = EntityPose.STANDING;
            st.flipUpsideDown = false;
            st.shaking = false;
            st.usingRiptide = false;
            st.sleepingDirection = null;
            st.wearingSkullType = null;
            st.wearingSkullProfile = null;
            if (st.headItemRenderState != null) st.headItemRenderState.clear();
            if (st instanceof ArmedEntityRenderState a) {
                if (a.rightHandItemState != null) a.rightHandItemState.clear();
                if (a.leftHandItemState != null) a.leftHandItemState.clear();
                a.rightHandItem = ItemStack.EMPTY;
                a.leftHandItem = ItemStack.EMPTY;
                a.rightArmPose = BipedEntityModel.ArmPose.EMPTY;
                a.leftArmPose = BipedEntityModel.ArmPose.EMPTY;
            }
            if (st instanceof BipedEntityRenderState b) {
                b.leaningPitch = 0f;
                b.isGliding = false;
                b.isSwimming = false;
                b.isInSneakingPose = false;
                b.hasVehicle = false;
                b.isUsingItem = false;
                b.itemUseTime = 0f;
                b.crossbowPullTime = 0f;
                b.equippedHeadStack = ItemStack.EMPTY;
                b.equippedChestStack = ItemStack.EMPTY;
                b.equippedLegsStack = ItemStack.EMPTY;
                b.equippedFeetStack = ItemStack.EMPTY;
            }
            if (st instanceof PlayerEntityRenderState p) {
                p.applyFlyingRotation = false;
                p.flyingRotation = 0f;
                p.glidingTicks = 0f;
                p.capeVisible = false;
                p.stuckArrowCount = 0;
                p.stingerCount = 0;
                p.leftShoulderParrotVariant = null;
                p.rightShoulderParrotVariant = null;
                if (p.spyglassState != null) p.spyglassState.clear();
            }
        } catch (Throwable ignored) {
        }
    }

    /** Czy efekt jeszcze trwa (dla podglądu). */
    public static boolean isActive() { return active; }

    /** Przerywa efekt natychmiast (zamknięcie podglądu). */
    public static void stop() { active = false; }

    public static void endBody(MatrixStack ms) {
        if (bodyPushed) {
            bodyPushed = false;
            ms.pop();
        }
    }

    /** Po wzniesieniu ciała czerwony błysk "rannego" by wisiał do końca - wyłączamy go. */
    public static boolean bodyCalm() {
        return bodyPushed && bodyT > 0.5f;
    }

    // ---------------- ciało zostaje w świecie + rozpływanie ----------------

    private static boolean bodyHide;
    private static boolean resubmitting;
    private static float bodyAlpha = 1f;
    private static float bodyT;
    private static float limbPh, limbAm, bodyU;

    // Kąty modelu są ustawiane dopiero przy wykonaniu kolejki renderu (po zakończeniu render()), więc zamiast flagi
    // "teraz rysujemy ciało" zapamiętujemy sam obiekt stanu renderu ciała oraz czas i siłę z tej klatki.
    private static Object markedState;
    private static float markedT, markedU;

    public static void markState(Object st) {
        markedState = st;
        markedT = bodyT;
        markedU = bodyU;
    }

    public static boolean isMarked(Object st) { return st != null && st == markedState; }
    public static float floatTime() { return markedT; }
    public static float floatStrength() { return markedU; }

    private static java.lang.reflect.Field[] labelFields;
    private static java.lang.reflect.Field limbA, limbB;
    private static boolean limbInit;

    /** Usuwa nick nad ciałem (pola typu Text w stanie renderu bytu - bez zgadywania nazw). */
    public static void hideLabel(EntityRenderState st) {
        try {
            if (labelFields == null) {
                java.util.ArrayList<java.lang.reflect.Field> l = new java.util.ArrayList<>();
                for (java.lang.reflect.Field f : EntityRenderState.class.getDeclaredFields()) {
                    if (f.getType() == Text.class && !java.lang.reflect.Modifier.isStatic(f.getModifiers())
                            && !java.lang.reflect.Modifier.isFinal(f.getModifiers())) {
                        f.setAccessible(true);
                        l.add(f);
                    }
                }
                labelFields = l.toArray(new java.lang.reflect.Field[0]);
            }
            for (java.lang.reflect.Field f : labelFields) f.set(st, null);
        } catch (Throwable ignored) {
        }
    }

    /**
     * Ustawia machanie kończynami. Pola faza/amplituda są dwoma floatami zaraz po deathTime w LivingEntityRenderState;
     * znajdujemy je po położeniu (nazwy różnią się między wersjami) i sprawdzamy, że oba mają domyślnie 0.
     */
    public static void applyLimbs(LivingEntityRenderState st) {
        try {
            if (!limbInit) {
                limbInit = true;
                LivingEntityRenderState probe = new LivingEntityRenderState();
                probe.deathTime = 1234.5f;
                java.util.ArrayList<java.lang.reflect.Field> fl = new java.util.ArrayList<>();
                for (java.lang.reflect.Field f : LivingEntityRenderState.class.getDeclaredFields()) {
                    if (f.getType() == float.class && !java.lang.reflect.Modifier.isStatic(f.getModifiers())
                            && !java.lang.reflect.Modifier.isFinal(f.getModifiers())) {
                        f.setAccessible(true);
                        fl.add(f);
                    }
                }
                int d = -1;
                for (int i = 0; i < fl.size(); i++) if (fl.get(i).getFloat(probe) == 1234.5f) d = i;
                if (d >= 0 && d + 2 < fl.size()) {
                    LivingEntityRenderState fresh = new LivingEntityRenderState();
                    if (fl.get(d + 1).getFloat(fresh) == 0f && fl.get(d + 2).getFloat(fresh) == 0f) {
                        limbA = fl.get(d + 1);
                        limbB = fl.get(d + 2);
                    }
                }
                System.out.println("[PvpHUD] kończyny: " + (limbA != null));
            }
            if (limbA != null) {
                limbA.setFloat(st, limbPh);
                limbB.setFloat(st, limbAm);
            }
        } catch (Throwable ignored) {
        }
    }

    /** Faza i amplituda machania kończynami: luźne, powolne ruchy jak w stanie nieważkości. */
    public static float limbPhase() { return limbPh; }
    public static float limbAmp() { return limbAm; }

    private static float alphaAt(float t) {
        float u = clamp01((t - T_DISSOLVE_START) / (T_DISSOLVE_END - T_DISSOLVE_START));
        return 1f - smooth(u);
    }

    // ---------------- duch ciała: rysujemy zapamiętany stan renderu, gdy serwer już usunął gracza ----------------

    private static Object ghostRenderer;
    private static LivingEntityRenderState ghostState;
    private static CameraRenderState ghostCamera;
    private static long lastRealNs;
    private static boolean ghostRendering;
    private static boolean ghostFailed;
    private static boolean ghostShown;

    // ostatnie widziane stany graczy (żeby ciało dało się pokazać, nawet gdy serwer usunął gracza natychmiast po śmierci)
    private static final int SN = 16;
    private static final Object[] SR = new Object[SN];
    private static final LivingEntityRenderState[] SS = new LivingEntityRenderState[SN];
    private static final CameraRenderState[] SC = new CameraRenderState[SN];
    private static final long[] SNS = new long[SN];
    private static final double[] SNX = new double[SN], SNY = new double[SN], SNZ = new double[SN];

    private static void record(Object renderer, LivingEntityRenderState st, CameraRenderState cam, long now) {
        int slot = -1, oldest = 0;
        long oldestNs = Long.MAX_VALUE;
        for (int i = 0; i < SN; i++) {
            if (SS[i] != null && now - SNS[i] < 1_000_000_000L
                    && Math.abs(SNX[i] - st.x) < 1.5 && Math.abs(SNZ[i] - st.z) < 1.5 && Math.abs(SNY[i] - st.y) < 2.0) {
                slot = i;
                break;
            }
            if (SNS[i] < oldestNs) {
                oldestNs = SNS[i];
                oldest = i;
            }
        }
        if (slot < 0) slot = oldest;
        SR[slot] = renderer;
        SS[slot] = st;
        SC[slot] = cam;
        SNS[slot] = now;
        SNX[slot] = st.x;
        SNY[slot] = st.y;
        SNZ[slot] = st.z;
    }

    /** Wołane z mixina dla każdego rysowanego bytu żywego (gracze są zapamiętywane) przed jego rysowaniem. */
    public static void observe(Object renderer, LivingEntityRenderState st, CameraRenderState cam) {
        if (ghostRendering) return;
        long now = System.nanoTime();
        if (st instanceof PlayerEntityRenderState) record(renderer, st, cam, now);
        if (!active || Math.abs(st.y - oy) > 2.0) return;
        double dx = st.x - ox, dz = st.z - oz;
        double d2 = dx * dx + dz * dz;
        if (st.deathTime > 0f && d2 <= 9.0) {          // prawdziwe, umierające ciało nadal jest w świecie
            ghostRenderer = renderer;
            ghostState = st;
            ghostCamera = cam;
            lastRealNs = now;
        } else if (d2 <= 1.0) {                        // ktoś żywy stoi na miejscu ciała
            lastRealNs = now;
            if (ghostShown) ghostFailed = true;        // odrodzony gracz (natychmiastowy respawn): ciało znika
        }
    }

    /** Wybiera zapamiętany stan gracza najbliżej miejsca zabicia. */
    private static void adoptCandidate() {
        ghostRenderer = null;
        ghostState = null;
        ghostCamera = null;
        ghostFailed = false;
        ghostShown = false;
        long now = System.nanoTime();
        lastRealNs = now;
        int best = -1;
        for (int i = 0; i < SN; i++) {
            if (SS[i] == null || now - SNS[i] > 5_000_000_000L) continue;
            if (SS[i].x != SNX[i] || SS[i].z != SNZ[i]) continue;             // stan został nadpisany przez innego gracza
            double dx = SNX[i] - ox, dz = SNZ[i] - oz;
            if (dx * dx + dz * dz > 9.0 || Math.abs(SNY[i] - oy) > 2.0) continue;
            if (best < 0 || SNS[i] > SNS[best]) best = i;
        }
        if (best < 0) return;
        ghostRenderer = SR[best];
        ghostState = SS[best];
        ghostCamera = SC[best];
        lastRealNs = SNS[best];
    }

    /** Gdy prawdziwy byt już nie jest rysowany (serwer go usunął), rysujemy jego ostatni stan sami. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void renderGhost(WorldRenderContext ctx) {
        if (!active || ghostFailed || ghostRenderer == null || ghostState == null || ghostCamera == null) return;
        long now = System.nanoTime();
        if ((now - startNs) / 1.0e9f >= (mode == HAMMER ? KillHammer.T_END : mode == RAY ? KillRay.T_END : mode == VAN ? KillVan.T_END : mode == CUBE ? KillCube.T_END : mode == KNIGHT ? KillKnight.T_END : mode == HOLE ? KillHole.T_END : mode == ANVIL ? KillAnvil.T_END : mode == HANDS ? KillHands.T_END : mode == DRAGON ? KillDragon.T_GONE_BODY : mode == UFO ? KillUfo.T_GONE_BODY : mode == REAPER ? KillReaper.T_GONE_BODY : T_RELEASE) || now - lastRealNs < 80_000_000L) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        MatrixStack ms = ctx.matrices();
        OrderedRenderCommandQueue q = ctx.commandQueue();
        if (ms == null || q == null || mc.gameRenderer == null || mc.gameRenderer.getCamera() == null) return;
        Vec3d cam = mc.gameRenderer.getCamera().getCameraPos();
        ghostRendering = true;
        ghostShown = true;
        ms.push();
        try {
            ms.translate(ghostState.x - cam.x, ghostState.y - cam.y, ghostState.z - cam.z);
            ((LivingEntityRenderer) ghostRenderer).render(ghostState, ms, q, ghostCamera);
        } catch (Throwable th) {
            ghostFailed = true;
            System.err.println("[PvpHUD] duch ciala: " + th);
        } finally {
            ms.pop();
            ghostRendering = false;
        }
    }

    /** Czy ciało jest już w fazie zanikania (mixin wtedy każe grze użyć własnej, przezroczystej warstwy jak dla niewidzialnych). */
    public static boolean fading() {
        return bodyPushed && (bodyAlpha < 0.995f || (mode == REAPER && KillReaper.paleShade() < 0.99f));
    }

    /**
     * Zanikanie ciała: gra rysuje ciało "niewidzialnego" gracza przezroczystą warstwą ze stałym, słabym alfa.
     * Podmieniamy to alfa na malejące (wołane z ArmorTint, oba mixiny kolejki). Zbroja ma własne, nieprzezroczyste
     * warstwy, więc ona znika przez mruganie. @return true = oryginał ma być anulowany.
     */
    public static <S> boolean fade(RenderCommandQueue queue, Model<? super S> model, S state, MatrixStack matrices,
                                   RenderLayer layer, int light, int overlay, int color, Sprite sprite, int outline,
                                   ModelCommandRenderer.CrumblingOverlayCommand crumbling) {
        if (!bodyPushed || resubmitting || (bodyAlpha >= 0.995f && !(mode == REAPER && KillReaper.paleShade() < 0.99f))) return false;
        if (bodyAlpha <= 0.02f) return true;
        if (((color >>> 24) & 0xFF) < 0xFF) {                 // ciało: tint z alfa od gry
            int rgb = color & 0xFFFFFF;
            if (mode == DRAGON || mode == REAPER) {               // zwęglanie w ogniu / bladość po cięciu
                float s = mode == DRAGON ? KillDragon.charShade() : KillReaper.paleShade();
                rgb = ((int) (((rgb >> 16) & 0xFF) * s) << 16) | ((int) (((rgb >> 8) & 0xFF) * s) << 8) | (int) ((rgb & 0xFF) * s);
            }
            int c = ((int) (bodyAlpha * 255f) << 24) | rgb;
            resubmitting = true;
            try {
                queue.submitModel(model, state, matrices, layer, light, overlay, c, sprite, outline, crumbling);
            } finally {
                resubmitting = false;
            }
            return true;
        }
        return bodyHide;                                      // zbroja i reszta: mruganie
    }

    // ---------------- piksele rozpadającego się ciała ----------------

    private static final int MAXP = 700;
    private static final double[] PX = new double[MAXP], PY = new double[MAXP], PZ = new double[MAXP];
    private static final float[] PVX = new float[MAXP], PVY = new float[MAXP], PVZ = new float[MAXP];
    private static final float[] PLIFE = new float[MAXP], PMAX = new float[MAXP], PSIZE = new float[MAXP];
    private static final int[] PCOL = new int[MAXP];
    private static int pn;
    private static float emitAcc;
    private static long lastNs;

    /** Kolor kryształu, który właśnie strzela w ciało (po ostatnim strzale zostaje kolor ostatniego). */
    private static int firingColor(float t) {
        for (int i = 0; i < N; i++) {
            float s0 = T_LASER_START + FIRE_OFF[i];
            if (t >= s0 && t < s0 + FIRE_LEN[i]) return COLORS[i];
        }
        return t < T_LASER_START ? COLORS[FIRE_ORDER[0]] : COLORS[FIRE_ORDER[N - 1]];
    }

    private static void spawnPixel(float u, float t) {
        if (pn >= MAXP) return;
        int i = pn++;
        double a = RNG.nextDouble() * Math.PI * 2;
        double r = Math.sqrt(RNG.nextDouble()) * 0.27;
        // 60% pikseli powstaje w pasie, który przesuwa się od stóp do głowy, reszta w całym ciele
        float hf = RNG.nextFloat() < 0.6f ? clamp01(u + (RNG.nextFloat() - 0.5f) * 0.5f) : RNG.nextFloat();
        PX[i] = ox + Math.cos(a) * r;
        PY[i] = oy + LIFT + 0.05 + hf * 1.7;
        PZ[i] = oz + Math.sin(a) * r;
        PVX[i] = (RNG.nextFloat() - 0.5f) * 0.25f;
        PVZ[i] = (RNG.nextFloat() - 0.5f) * 0.25f;
        PVY[i] = 0.25f + RNG.nextFloat() * 0.7f;
        PMAX[i] = PLIFE[i] = 0.8f + RNG.nextFloat() * 0.9f;
        PSIZE[i] = 0.02f + RNG.nextFloat() * 0.03f;
        int base = firingColor(t);
        float r3 = RNG.nextFloat();
        if (r3 < 0.3f) base = mix(base, 0x000000, 0.25f + RNG.nextFloat() * 0.3f);          // ciemniejsze
        else if (r3 < 0.6f) base = mix(base, 0xFFFFFF, 0.3f + RNG.nextFloat() * 0.3f);      // jaśniejsze
        PCOL[i] = base;
    }

    private static void stepPixels(float t, float dt) {
        if (t >= T_DISSOLVE_START && t <= T_DISSOLVE_END + 0.3f) {
            float u = clamp01((t - T_DISSOLVE_START) / (T_DISSOLVE_END - T_DISSOLVE_START));
            emitAcc += (40f + 150f * (float) Math.sin(Math.PI * u)) * dt;
            while (emitAcc >= 1f && pn < MAXP) {
                emitAcc -= 1f;
                spawnPixel(u, t);
            }
            if (pn >= MAXP) emitAcc = 0f;
        }
        for (int i = 0; i < pn; ) {
            PLIFE[i] -= dt;
            if (PLIFE[i] <= 0f) {          // usuń: na jego miejsce ostatni
                int l = --pn;
                PX[i] = PX[l]; PY[i] = PY[l]; PZ[i] = PZ[l];
                PVX[i] = PVX[l]; PVY[i] = PVY[l]; PVZ[i] = PVZ[l];
                PLIFE[i] = PLIFE[l]; PMAX[i] = PMAX[l]; PSIZE[i] = PSIZE[l]; PCOL[i] = PCOL[l];
                continue;
            }
            PX[i] += PVX[i] * dt;
            PY[i] += PVY[i] * dt;
            PZ[i] += PVZ[i] * dt;
            PVY[i] *= 1f + 0.4f * dt;
            i++;
        }
    }

    // ---------------- ruch ----------------

    private static float smooth(float u) {
        u = clamp01(u);
        return u * u * (3f - 2f * u);
    }

    private static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    /** Pozycja kryształu i w chwili t; zwraca false, gdy go jeszcze/już nie ma. */
    private static boolean place(int i, float t) {
        float tIn = i * STAGGER;
        if (t < tIn) return false;
        float tOut = T_DEPART + i * STAGGER;
        double sx = HX[i] + SX[i], sy = HY[i] + SKY, sz = HZ[i] + SZ[i];
        if (t < tOut) {
            float u = clamp01((t - tIn) / ARRIVE);
            float s = 1f - (1f - u) * (1f - u) * (1f - u);              // zwalnia przy lądowaniu
            float bob = 0.08f * (float) Math.sin(t * 2.2f + PH[i]) * s;
            CX[i] = sx + (HX[i] - sx) * s;
            CY[i] = sy + (HY[i] - sy) * s + bob;
            CZ[i] = sz + (HZ[i] - sz) * s;
            return true;
        }
        float v = (t - tOut) / DEPART;
        if (v >= 1f) return false;
        float q = v * v * 1.25f;                                         // coraz szybciej, bez skoku
        CX[i] = HX[i] + (sx - HX[i]) * q;
        CY[i] = HY[i] + (sy - HY[i]) * q;
        CZ[i] = HZ[i] + (sz - HZ[i]) * q;
        return true;
    }

    // ---------------- render ----------------

    private static void render(WorldRenderContext ctx) {
        if (!active) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null) {
            active = false;
            return;
        }
        long now = System.nanoTime();
        float t = (now - startNs) / 1.0e9f;
        float dt = lastNs == 0L ? 0f : Math.min(0.1f, (now - lastNs) / 1.0e9f);
        lastNs = now;
        if (mode == UFO) {
            if (t > KillUfo.T_END) active = false;
            else KillUfo.render(ctx, t);
            return;
        }
        if (mode == REAPER) {
            if (t > KillReaper.T_END) active = false;
            else KillReaper.render(ctx, t);
            return;
        }
        if (mode == DRAGON) {
            if (t > KillDragon.T_END) active = false;
            else KillDragon.render(ctx, t);
            return;
        }
        if (mode == HANDS) {
            if (t > KillHands.T_END) active = false;
            else KillHands.render(ctx, t);
            return;
        }
        if (mode == ANVIL) {
            if (t > KillAnvil.T_END) active = false;
            else KillAnvil.render(ctx, t);
            return;
        }
        if (mode == HOLE) {
            if (t > KillHole.T_END) active = false;
            else KillHole.render(ctx, t);
            return;
        }
        if (mode == KNIGHT) {
            if (t > KillKnight.T_END) active = false;
            else KillKnight.render(ctx, t);
            return;
        }
        if (mode == CUBE) {
            if (t > KillCube.T_END) active = false;
            else KillCube.render(ctx, t);
            return;
        }
        if (mode == VAN) {
            if (t > KillVan.T_END) active = false;
            else KillVan.render(ctx, t);
            return;
        }
        if (mode == RAY) {
            if (t > KillRay.T_END) active = false;
            else KillRay.render(ctx, t);
            return;
        }
        if (mode == HAMMER) {
            if (t > KillHammer.T_END) active = false;
            else KillHammer.render(ctx, t, dt);
            return;
        }
        if (t > T_TOTAL) {
            active = false;
            return;
        }
        stepPixels(t, dt);
        MatrixStack ms = ctx.matrices();
        VertexConsumerProvider vcp = ctx.consumers();
        if (ms == null || vcp == null) return;

        Camera camera = mc.gameRenderer.getCamera();
        Vec3d cam = camera.getCameraPos();
        VertexConsumer vc = vcp.getBuffer(RenderLayers.debugQuads());
        Matrix4f m = ms.peek().getPositionMatrix();
        Vector3f right = new Vector3f(1, 0, 0).rotate(camera.getRotation());
        Vector3f up = new Vector3f(0, 1, 0).rotate(camera.getRotation());

        for (int i = 0; i < N; i++) VIS[i] = place(i, t);

        // 1) kryształy
        for (int i = 0; i < N; i++) {
            if (!VIS[i]) continue;
            float x = (float) (CX[i] - cam.x), y = (float) (CY[i] - cam.y), z = (float) (CZ[i] - cam.z);
            float ang = t * 1.6f + PH[i];
            crystal(vc, m, x, y, z, ang, 0.55f, 0.38f, 0.58f, 0.46f, mix(COLORS[i], 0xFFFFFF, 0.55f), 1f);   // jasny rdzeń
            crystal(vc, m, x, y, z, ang, 1f, 0.38f, 0.58f, 0.46f, COLORS[i], 0.80f);                         // ściany
        }

        // 2) lasery
        for (int i = 0; i < N; i++) {
            if (!VIS[i]) continue;
            float s0 = T_LASER_START + FIRE_OFF[i], s1 = s0 + FIRE_LEN[i];
            if (t < s0 || t > s1 + LASER_FADE) continue;
            float fin = clamp01((t - s0) / 0.12f);
            float fout = 1f - clamp01((t - s1) / LASER_FADE);
            float a = smooth(fin) * smooth(fout);
            if (a <= 0.01f) continue;
            // punkt trafienia przesuwa się wzdłuż ciała
            float frac = 0.5f + 0.5f * (float) Math.sin(t * 9f + PH[i] * 3f);
            double bx = ox + 0.08 * Math.sin(t * 23f + PH[i]);
            double by = oy + 0.15 + frac * 1.45;
            double bz = oz + 0.08 * Math.cos(t * 19f + PH[i]);
            float ax = (float) (CX[i] - cam.x), ay = (float) (CY[i] - 0.46 - cam.y), az = (float) (CZ[i] - cam.z);
            float ex = (float) (bx - cam.x), ey = (float) (by - cam.y), ez = (float) (bz - cam.z);
            float pulse = 0.85f + 0.15f * (float) Math.sin(t * 40f + PH[i]);
            float wk = 0.45f + 0.55f * a;      // wiązka przy gaśnięciu też się zwęża
            beam(vc, m, ax, ay, az, ex, ey, ez, 0.12f * pulse * wk, argb(0.30f * a, COLORS[i]), 1f);
            beam(vc, m, ax, ay, az, ex, ey, ez, 0.035f * pulse * wk, argb(0.95f * a, mix(COLORS[i], 0xFFFFFF, 0.8f)), 0.999f);
            // iskra w miejscu trafienia
            float h = 0.12f * pulse;
            billboard(vc, m, ex, ey, ez, h * 2f, argb(0.25f * a, COLORS[i]), right, up);
            billboard(vc, m, ex, ey, ez, h, argb(0.7f * a, mix(COLORS[i], 0xFFFFFF, 0.7f)), right, up);
        }

        // 3) piksele rozpadającego się ciała
        for (int i = 0; i < pn; i++) {
            float f = PLIFE[i] / PMAX[i];                                   // 1 -> 0
            float a = smooth((PMAX[i] - PLIFE[i]) / 0.08f) * (float) Math.pow(f, 1.1) * 0.9f;
            if (a <= 0.01f) continue;
            float h = PSIZE[i] * (0.4f + 0.6f * f);
            billboard(vc, m, (float) (PX[i] - cam.x), (float) (PY[i] - cam.y), (float) (PZ[i] - cam.z), h,
                    argb(a, PCOL[i]), right, up);
        }
    }

    // ---------------- geometria ----------------

    private static int mix(int c1, int c2, float t) {
        t = clamp01(t);
        int r = (int) (((c1 >> 16) & 0xFF) * (1 - t) + ((c2 >> 16) & 0xFF) * t);
        int g = (int) (((c1 >> 8) & 0xFF) * (1 - t) + ((c2 >> 8) & 0xFF) * t);
        int b = (int) ((c1 & 0xFF) * (1 - t) + (c2 & 0xFF) * t);
        return (r << 16) | (g << 8) | b;
    }

    private static int argb(float a, int rgb) {
        return ((int) (clamp01(a) * 255f) << 24) | (rgb & 0xFFFFFF);
    }

    /** Kryształ: podwójna piramida o sześciokątnym przekroju, z prostym cieniowaniem ścian. */
    private static void crystal(VertexConsumer vc, Matrix4f m, float cx, float cy, float cz, float ang,
                                float scale, float s, float ht, float hb, int rgb, float alpha) {
        float r = s * scale, top = ht * scale, bot = hb * scale;
        final float lx = 0.4f, ly = 0.8f, lz = 0.45f;
        float[] ex = new float[7], ez = new float[7];
        for (int j = 0; j <= 6; j++) {
            double a = ang + j * Math.PI / 3.0;
            ex[j] = cx + (float) Math.cos(a) * r;
            ez[j] = cz + (float) Math.sin(a) * r;
        }
        for (int j = 0; j < 6; j++) {
            double am = ang + (j + 0.5) * Math.PI / 3.0;
            float cs = (float) Math.cos(am), sn = (float) Math.sin(am);
            // górna ściana
            float nl = (float) Math.sqrt(top * top + r * r);
            float dTop = (cs * top * lx + r * ly + sn * top * lz) / nl / 1.1f;
            int cTop = faceColor(rgb, dTop);
            tri(vc, m, argb(alpha, cTop), cx, cy + top, cz, ex[j], cy, ez[j], ex[j + 1], cy, ez[j + 1]);
            // dolna ściana
            float nb = (float) Math.sqrt(bot * bot + r * r);
            float dBot = (cs * bot * lx - r * ly + sn * bot * lz) / nb / 1.1f;
            int cBot = faceColor(rgb, dBot);
            tri(vc, m, argb(alpha, cBot), cx, cy - bot, cz, ex[j + 1], cy, ez[j + 1], ex[j], cy, ez[j]);
        }
    }

    private static int faceColor(int rgb, float d) {
        float lit = clamp01(0.5f + 0.6f * d);
        int c = mix(0x000000, rgb, lit);
        if (d > 0.7f) c = mix(c, 0xFFFFFF, (d - 0.7f) * 0.9f);
        return c;
    }

    /** Wiązka: pas zwrócony do kamery między dwoma punktami (współrzędne względem kamery). */
    private static void beam(VertexConsumer vc, Matrix4f m, float ax, float ay, float az,
                             float bx, float by, float bz, float width, int col, float pull) {
        float dx = bx - ax, dy = by - ay, dz = bz - az;
        float mx = (ax + bx) * 0.5f, my = (ay + by) * 0.5f, mz = (az + bz) * 0.5f;
        float sx = dy * mz - dz * my, sy = dz * mx - dx * mz, sz = dx * my - dy * mx;
        float sl = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
        if (sl < 1e-6f) return;
        sx = sx / sl * width;
        sy = sy / sl * width;
        sz = sz / sl * width;
        quad(vc, m, col, (ax - sx) * pull, (ay - sy) * pull, (az - sz) * pull,
                (ax + sx) * pull, (ay + sy) * pull, (az + sz) * pull,
                (bx + sx) * pull, (by + sy) * pull, (bz + sz) * pull,
                (bx - sx) * pull, (by - sy) * pull, (bz - sz) * pull);
    }

    private static void billboard(VertexConsumer vc, Matrix4f m, float x, float y, float z, float h, int col,
                                  Vector3f right, Vector3f up) {
        quad(vc, m, col,
                x - right.x * h - up.x * h, y - right.y * h - up.y * h, z - right.z * h - up.z * h,
                x + right.x * h - up.x * h, y + right.y * h - up.y * h, z + right.z * h - up.z * h,
                x + right.x * h + up.x * h, y + right.y * h + up.y * h, z + right.z * h + up.z * h,
                x - right.x * h + up.x * h, y - right.y * h + up.y * h, z - right.z * h + up.z * h);
    }

    private static void tri(VertexConsumer v, Matrix4f m, int c,
                            float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz) {
        quad(v, m, c, ax, ay, az, bx, by, bz, cx, cy, cz, ax, ay, az);
    }

    /** Quad rysowany z obu stron (nie mamy pewności co do cullingu). */
    private static void quad(VertexConsumer v, Matrix4f m, int c,
                             float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz) {
        v.vertex(m, ax, ay, az).color(c);
        v.vertex(m, bx, by, bz).color(c);
        v.vertex(m, cx, cy, cz).color(c);
        v.vertex(m, dx, dy, dz).color(c);
        v.vertex(m, dx, dy, dz).color(c);
        v.vertex(m, cx, cy, cz).color(c);
        v.vertex(m, bx, by, bz).color(c);
        v.vertex(m, ax, ay, az).color(c);
    }
}
