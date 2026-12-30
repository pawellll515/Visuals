package pl.pvphud;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.ActionResult;
import org.lwjgl.glfw.GLFW;
import pl.pvphud.cosmetic.Cosmetics;
import pl.pvphud.gui.ConfigScreen;
import pl.pvphud.hud.ClickStats;
import pl.pvphud.hud.Combat;
import pl.pvphud.hud.Cooldowns;
import pl.pvphud.hud.Extras;
import pl.pvphud.hud.Fx;
import pl.pvphud.hud.HitColor;
import pl.pvphud.hud.Hud;
import pl.pvphud.hud.TargetTracker;
import pl.pvphud.hud.Warnings;
import pl.pvphud.render.CubeFx;
import pl.pvphud.render.WorldVisuals;

public class PvpHudClient implements ClientModInitializer {
    private static KeyBinding openMenu;

    @Override
    public void onInitializeClient() {
        ModConfig.load();

        openMenu = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.pvphud.menu", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT,
                KeyBinding.Category.create(net.minecraft.util.Identifier.of("pvphud", "main"))));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (openMenu.wasPressed()) {
                if (mc.currentScreen == null) mc.setScreen(new ConfigScreen(null));
            }
            // Kontrola dźwięku ostrzeżenia raz na tick, a nie przy każdej klatce renderowania HUD-u.
            Warnings.tick(mc);
            Combat.tick(mc);
            Fx.tick(mc);
            HitColor.apply(mc);
            Extras.tick();
            Extras.tick(mc);
            Hud.tick();
            Cosmetics.tick(mc);
        });

        HudRenderCallback.EVENT.register((ctx, tickCounter) -> Hud.render(ctx));

        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (world.isClient() && entity instanceof PlayerEntity p && p != MinecraftClient.getInstance().player) {
                TargetTracker.hit(p);
                Combat.onHit(player, p);
                Fx.onHit(p);
                CubeFx.noteHit(p);
            }
            return ActionResult.PASS;
        });

        UseItemCallback.EVENT.register((player, world, hand) -> {
            if (world.isClient()) Cooldowns.noteUse(player, hand);
            return ActionResult.PASS;
        });

        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            Fx.onChat(MinecraftClient.getInstance(), message.getString(), overlay);
        });

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> ServerProfiles.onJoin(client));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ServerProfiles.onLeave());

        WorldVisuals.init();
        Cosmetics.init();
    }
}
