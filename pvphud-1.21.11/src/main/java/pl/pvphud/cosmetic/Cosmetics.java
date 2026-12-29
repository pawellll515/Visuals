package pl.pvphud.cosmetic;

import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;

/** Kosmetyki widoczne tylko u nas: rejestracja warstwy na modelu gracza i stan animacji skrzydeł. */
public final class Cosmetics {
    private Cosmetics() {}

    /** Poza wymuszona w edytorze (podgląd): -1 = prawdziwa, 0 stanie, 1 bieg, 2 lot, 3 kucanie. */
    public static int previewPose = -1;

    private static float run, air, fold;           // wygładzone 0..1
    private static float flapPhase;                // faza machania (radiany)
    private static long lastNanos = System.nanoTime();
    private static double lastX, lastZ;
    private static float tickRun;

    @SuppressWarnings("unchecked")
    public static void init() {
        TrailFx.init();
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof PlayerEntityRenderer<?> player) {
                helper.register(new CosmeticsFeature(
                        (FeatureRendererContext<PlayerEntityRenderState, PlayerEntityModel>) (FeatureRendererContext<?, ?>) player));
            }
        });
    }

    /** Nasza peleryna zastępuje zwykłą. */
    public static void hideVanillaCape(net.minecraft.client.render.entity.state.LivingEntityRenderState state) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (state instanceof PlayerEntityRenderState p && mc.player != null && p.id == mc.player.getId()
                && pl.pvphud.ModConfig.I.cosmeticsEnabled && pl.pvphud.ModConfig.I.cosWorn.contains("cape")) {
            p.capeVisible = false;
        }
    }

    /** Raz na tick: jak szybko biegniemy. */
    public static void tick(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        if (p == null) {
            tickRun = 0f;
            return;
        }
        double dx = p.getX() - lastX, dz = p.getZ() - lastZ;
        lastX = p.getX();
        lastZ = p.getZ();
        tickRun = (float) Math.min(1.0, Math.sqrt(dx * dx + dz * dz) / 0.27);   // ok. 0.28 bloku/tick = sprint
    }

    /** Wywoływane przy rysowaniu: płynne przejścia między pozami, niezależne od FPS. */
    static void update(float speed) {
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - lastNanos) / 1.0e9f);
        if (dt <= 0f) return;
        lastNanos = now;

        float wantRun = 0f, wantAir = 0f, wantFold = 0f;
        ClientPlayerEntity p = MinecraftClient.getInstance().player;
        if (previewPose >= 0) {
            wantRun = previewPose == 1 ? 1f : 0f;
            wantAir = previewPose == 2 ? 1f : 0f;
            wantFold = previewPose == 3 ? 1f : 0f;
        } else if (p != null) {
            wantAir = !p.isOnGround() && !p.isTouchingWater() && !p.hasVehicle() ? 1f : 0f;
            wantFold = p.isSneaking() && wantAir == 0f ? 1f : 0f;
            wantRun = tickRun;
        }
        float k = 1f - (float) Math.exp(-dt * 7f);
        run += (wantRun - run) * k;
        air += (wantAir - air) * k;
        fold += (wantFold - fold) * k;

        // częstotliwość zależy od pozy; faza jest sumowana, więc zmiana tempa nie powoduje przeskoku
        float hz = (0.45f + 0.7f * run * (1f - air) + 1.5f * air) * (1f - 0.55f * fold) * speed;
        flapPhase = (float) ((flapPhase + dt * hz * Math.PI * 2) % (Math.PI * 200));
    }

    static float run() {
        return run;
    }

    static float air() {
        return air;
    }

    static float fold() {
        return fold;
    }

    static float phase() {
        return flapPhase;
    }
}
