package pl.pvphud.gui;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;
import pl.pvphud.render.KillCrystals;
import pl.pvphud.render.KillEffects;

/**
 * Podgląd kill efektu: na ziemi przed graczem pojawia się martwy "manekin" (twoja skórka), a kamera jest wolna:
 * WASD - lot, Spacja / Shift - góra / dół, Ctrl - szybciej, przeciągnięcie myszą - obrót, kółko - prędkość.
 * Po końcu efektu (albo po Esc) wracamy do GUI z kartami.
 */
public class KillPreviewScreen extends Screen {
    private static final int BODY_ID = Integer.MAX_VALUE - 4242;

    private final Screen parent;
    private final KillEffects.Effect effect;

    private ArmorStandEntity cam;
    private OtherClientPlayerEntity body;
    private Entity prevCamera;
    private boolean prevHud;
    private boolean cleaned;

    private double cx, cy, cz;        // pozycja kamery (oczy)
    private float yaw, pitch;
    private float speed = 6f;
    private long lastNs, startNs;

    public KillPreviewScreen(Screen parent, KillEffects.Effect effect) {
        super(Text.literal("Podgląd"));
        this.parent = parent;
        this.effect = effect;
    }

    @Override
    protected void init() {
        if (cam != null) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientWorld w = mc.world;
        if (w == null || mc.player == null) {
            client.setScreen(parent);
            return;
        }
        double py = Math.toRadians(mc.player.getYaw());
        double fx = -Math.sin(py), fz = Math.cos(py);                       // przód gracza (poziomo)
        double bx = mc.player.getX() + fx * 6.0, bz = mc.player.getZ() + fz * 6.0, by = mc.player.getY();

        GameProfile profile = mc.player.getGameProfile();
        body = new OtherClientPlayerEntity(w, profile);
        body.setId(BODY_ID);
        body.setNoGravity(true);
        body.refreshPositionAndAngles(bx, by, bz, mc.player.getYaw() + 180f, 0f);
        body.setHeadYaw(mc.player.getYaw() + 180f);
        body.setBodyYaw(mc.player.getYaw() + 180f);
        body.setHealth(0f);
        body.deathTime = 1;
        w.addEntity(body);

        cam = new ArmorStandEntity(EntityType.ARMOR_STAND, w);
        yaw = mc.player.getYaw();
        pitch = 12f;
        cx = mc.player.getX() - fx * 1.5;
        cy = mc.player.getEyeY() + 0.8;
        cz = mc.player.getZ() - fz * 1.5;
        prevCamera = mc.getCameraEntity();
        prevHud = mc.options.hudHidden;
        mc.options.hudHidden = true;
        applyCamera();
        mc.setCameraEntity(cam);

        KillCrystals.stop();
        effect.start().accept(new Vec3d(bx, by, bz));
        startNs = System.nanoTime();
        lastNs = startNs;
    }

    private void applyCamera() {
        cam.refreshPositionAndAngles(cx, cy, cz, yaw, pitch);
        double eye = cam.getEyeY() - cam.getY();
        cam.refreshPositionAndAngles(cx, cy - eye, cz, yaw, pitch);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void renderBackground(DrawContext c, int mx, int my, float d) {
    }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        if (cam == null) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null) {
            finish();
            return;
        }
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - lastNs) / 1e9f);
        lastNs = now;

        // lot kamerą
        var window = mc.getWindow();
        double sp = speed * dt * (InputUtil.isKeyPressed(window, GLFW.GLFW_KEY_LEFT_CONTROL) ? 3.0 : 1.0);
        double fx = -Math.sin(Math.toRadians(yaw)), fz = Math.cos(Math.toRadians(yaw));
        double rx = -fz, rz = fx;
        if (InputUtil.isKeyPressed(window, GLFW.GLFW_KEY_W)) { cx += fx * sp; cz += fz * sp; }
        if (InputUtil.isKeyPressed(window, GLFW.GLFW_KEY_S)) { cx -= fx * sp; cz -= fz * sp; }
        if (InputUtil.isKeyPressed(window, GLFW.GLFW_KEY_D)) { cx += rx * sp; cz += rz * sp; }
        if (InputUtil.isKeyPressed(window, GLFW.GLFW_KEY_A)) { cx -= rx * sp; cz -= rz * sp; }
        if (InputUtil.isKeyPressed(window, GLFW.GLFW_KEY_SPACE)) cy += sp;
        if (InputUtil.isKeyPressed(window, GLFW.GLFW_KEY_LEFT_SHIFT)) cy -= sp;
        applyCamera();

        String hint = "WASD - lot   Spacja / Shift - góra / dół   Ctrl - szybciej   mysz (przeciągnij) - kamera   Esc - wyjście";
        int tw = textRenderer.getWidth(hint);
        c.fill(width / 2 - tw / 2 - 6, height - 22, width / 2 + tw / 2 + 6, height - 6, 0x88000000);
        c.drawTextWithShadow(textRenderer, hint, width / 2 - tw / 2, height - 18, 0xFFE6E8EE);

        // koniec efektu: wracamy do GUI
        if (now - startNs > 600_000_000L && !KillCrystals.isActive()) finish();
    }

    @Override
    public boolean mouseDragged(Click click, double dx, double dy) {
        yaw += (float) dx * 0.35f;
        pitch = MathHelper.clamp(pitch + (float) dy * 0.35f, -90f, 90f);
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double h, double v) {
        speed = MathHelper.clamp(speed * (v > 0 ? 1.25f : 0.8f), 1f, 40f);
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
            finish();
            return true;
        }
        return true;     // reszta klawiszy nic nie robi (WASD obsługujemy w render)
    }

    private void finish() {
        cleanup();
        client.setScreen(parent);
    }

    private void cleanup() {
        if (cleaned) return;
        cleaned = true;
        MinecraftClient mc = MinecraftClient.getInstance();
        KillCrystals.stop();
        if (mc.options != null) mc.options.hudHidden = prevHud;
        mc.setCameraEntity(prevCamera != null ? prevCamera : mc.player);
        if (mc.world != null && body != null) {
            mc.world.removeEntity(BODY_ID, Entity.RemovalReason.DISCARDED);
        }
    }

    @Override
    public void removed() {
        cleanup();
    }

    @Override
    public void close() {
        finish();
    }
}
