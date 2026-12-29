package pl.pvphud.cosmetic;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayer;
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

/** Warstwa na modelu gracza: kosmetyki przyczepione do tułowia i głowy. Tylko na naszej postaci. */
final class CosmeticsFeature extends FeatureRenderer<PlayerEntityRenderState, PlayerEntityModel> {
    private static final Identifier WHITE = Identifier.of("pvphud", "textures/cosmetic/white.png");
    private static final int GLOW = 0xF000F0;

    CosmeticsFeature(FeatureRendererContext<PlayerEntityRenderState, PlayerEntityModel> context) {
        super(context);
    }

    private interface Mesh {
        void draw(Quads q);
    }

    @Override
    public void render(MatrixStack matrices, OrderedRenderCommandQueue queue, int light, PlayerEntityRenderState state,
                       float limbAngle, float limbDistance) {
        ModConfig k = ModConfig.I;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!k.cosmeticsEnabled || mc.player == null || state.id != mc.player.getId() || state.invisible) return;

        ModConfig.Cosmetic wing = k.wings();
        Cosmetics.update(wing != null ? wing.speed : 1f);
        float age = state.age;
        boolean elytra = k.wingsHideElytra && state.equippedChestStack.isOf(Items.ELYTRA);
        boolean chest = !state.equippedChestStack.isEmpty();
        boolean helmet = !state.equippedHeadStack.isEmpty();

        // ---- tułów ----
        matrices.push();
        getContextModel().body.applyTransform(matrices);
        if (!elytra) {
            if (wing != null) {
                int style = k.wingStyle;
                boolean glow = style == 7 || style == 13 || style == 16;      // ogniste, feniks, neon
                boolean soft = style == 15 || style == 16 || style == 17;    // półprzezroczyste
                int wingLight = glow ? GLOW : light;
                if (soft) {
                    queue.submitCustom(matrices, RenderLayers.entityTranslucent(WHITE),
                            (entry, vc) -> WingMesh.draw(new Quads(vc, entry, wingLight, wing.alpha), wing, style, chest, age));
                } else {
                    submit(matrices, queue, wing, wingLight, q -> WingMesh.draw(q, wing, style, chest, age));
                }
                if (style == 6 || style == 10 || style == 11 || style == 12 || style == 14 || style == 15) submit(matrices, queue, wing, GLOW, q -> WingMesh.lights(q, wing, style, chest, age));
            }
            if (k.cosWorn.contains("cape")) {
                ModConfig.Cosmetic c = k.item("cape");
                submit(matrices, queue, c, light, q -> BackMesh.cape(q, c, chest, age));
            }
            if (k.cosWorn.contains("katana")) {
                ModConfig.Cosmetic c = k.item("katana");
                submit(matrices, queue, c, light, q -> BackMesh.katana(q, c, chest));
            }
            if (k.cosWorn.contains("jetpack")) {
                ModConfig.Cosmetic c = k.item("jetpack");
                submit(matrices, queue, c, light, q -> BackMesh.jetpack(q, c, chest));
                submit(matrices, queue, c, GLOW, q -> BackMesh.flames(q, c, chest, age));
            }
        }
        if (k.cosWorn.contains("tail")) {
            ModConfig.Cosmetic c = k.item("tail");
            submit(matrices, queue, c, light, q -> BackMesh.tail(q, c, age));
        }
        if (k.cosWorn.contains("pet")) {
            ModConfig.Cosmetic c = k.item("pet");
            submit(matrices, queue, c, GLOW, q -> BackMesh.pet(q, c, age));
        }
        matrices.pop();

        // ---- głowa ----
        matrices.push();
        getContextModel().head.applyTransform(matrices);
        if (k.haloEnabled) {
            ModConfig.Cosmetic c = k.halo;
            submit(matrices, queue, c, GLOW, q -> HaloMesh.ring(q, c, age));
            queue.submitCustom(matrices, RenderLayers.entityTranslucent(WHITE),
                    (entry, vc) -> HaloMesh.glow(new Quads(vc, entry, GLOW, c.alpha), c, age));
        }
        head(matrices, queue, light, "crown", helmet, HeadMesh::crown);
        head(matrices, queue, light, "horns", helmet, HeadMesh::horns);
        head(matrices, queue, light, "antlers", helmet, HeadMesh::antlers);
        head(matrices, queue, light, "ears", helmet, HeadMesh::ears);
        head(matrices, queue, light, "hat", helmet, HeadMesh::hat);
        matrices.pop();
    }

    private interface HeadDraw {
        void draw(Quads q, ModConfig.Cosmetic c, boolean helmet);
    }

    private void head(MatrixStack matrices, OrderedRenderCommandQueue queue, int light, String key, boolean helmet, HeadDraw d) {
        if (!ModConfig.I.cosWorn.contains(key)) return;
        ModConfig.Cosmetic c = ModConfig.I.item(key);
        submit(matrices, queue, c, light, q -> d.draw(q, c, helmet));
    }

    private void submit(MatrixStack matrices, OrderedRenderCommandQueue queue, ModConfig.Cosmetic c, int light, Mesh mesh) {
        RenderLayer layer = c.alpha >= 0.995f ? RenderLayers.entityCutoutNoCull(WHITE) : RenderLayers.entityTranslucent(WHITE);
        queue.submitCustom(matrices, layer, (entry, vc) -> mesh.draw(new Quads(vc, entry, light, c.alpha)));
    }
}
