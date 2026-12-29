package pl.pvphud.cosmetic;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.Items;
import net.minecraft.util.Identifier;
import pl.pvphud.ModConfig;

/** Warstwa na modelu gracza: skrzydła (przyczepione do tułowia) i aureola (do głowy). Tylko na naszej postaci. */
final class CosmeticsFeature extends FeatureRenderer<PlayerEntityRenderState, PlayerEntityModel> {
    private static final Identifier WHITE = Identifier.of("pvphud", "textures/cosmetic/white.png");
    private static final int GLOW = 0xF000F0;

    CosmeticsFeature(FeatureRendererContext<PlayerEntityRenderState, PlayerEntityModel> context) {
        super(context);
    }

    @Override
    public void render(MatrixStack matrices, OrderedRenderCommandQueue queue, int light, PlayerEntityRenderState state,
                       float limbAngle, float limbDistance) {
        ModConfig k = ModConfig.I;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!k.cosmeticsEnabled || mc.player == null || state.id != mc.player.getId() || state.invisible) return;

        ModConfig.Cosmetic wing = k.wings();
        boolean elytra = k.wingsHideElytra && state.equippedChestStack.isOf(Items.ELYTRA);
        if (wing != null && !elytra) {
            Cosmetics.update(wing.speed);
            boolean demon = k.wingStyle == 2;
            boolean chest = !state.equippedChestStack.isEmpty();
            matrices.push();
            getContextModel().body.applyTransform(matrices);
            queue.submitCustom(matrices, layer(wing.alpha),
                    (entry, vc) -> WingMesh.draw(new Quads(vc, entry, light, wing.alpha), wing, demon, chest));
            matrices.pop();
        }

        if (k.haloEnabled) {
            ModConfig.Cosmetic halo = k.halo;
            float age = state.age;
            matrices.push();
            getContextModel().head.applyTransform(matrices);
            queue.submitCustom(matrices, layer(halo.alpha),
                    (entry, vc) -> HaloMesh.ring(new Quads(vc, entry, GLOW, halo.alpha), halo, age));
            queue.submitCustom(matrices, RenderLayers.entityTranslucent(WHITE),
                    (entry, vc) -> HaloMesh.glow(new Quads(vc, entry, GLOW, halo.alpha), halo, age));
            matrices.pop();
        }
    }

    private static net.minecraft.client.render.RenderLayer layer(float alpha) {
        return alpha >= 0.995f ? RenderLayers.entityCutoutNoCull(WHITE) : RenderLayers.entityTranslucent(WHITE);
    }
}
