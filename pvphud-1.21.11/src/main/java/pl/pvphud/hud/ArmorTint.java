package pl.pvphud.hud;

import net.minecraft.client.model.Model;
import net.minecraft.client.render.block.entity.SkullBlockEntityModel;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.command.ModelCommandRenderer;
import net.minecraft.client.render.command.RenderCommandQueue;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.math.MatrixStack;

/** Podświetlanie zbroi po trafieniu: podmienia kolor modelu zbroi w momencie zgłaszania do kolejki renderu. */
public final class ArmorTint {
    private ArmorTint() {}

    private static boolean busy;

    /** @return true, jeśli wywołanie zostało obsłużone (oryginał ma być anulowany). */
    public static <S> boolean tint(RenderCommandQueue queue, Model<? super S> model, S state, MatrixStack matrices,
                                   RenderLayer layer, int light, int overlay, int color, Sprite sprite, int outline,
                                   ModelCommandRenderer.CrumblingOverlayCommand crumbling) {
        // ciało zabitego przez nas gracza rozpływa się: przezroczystość ma pierwszeństwo
        if (pl.pvphud.render.KillCrystals.fade(queue, model, state, matrices, layer, light, overlay, color, sprite,
                outline, crumbling)) {
            return true;
        }
        if (busy || !HitColor.armorTint()) return false;

        // Wszystkie główki i czaszki (w tym PLAYER_HEAD oraz główki mobów) dziedziczą
        // po SkullBlockEntityModel. Nie polegamy na nazwie RenderLayer, która zależy od tekstury.
        boolean headModel = model instanceof SkullBlockEntityModel;
        if (headModel) {
            busy = true;
            try {
                queue.submitModel(model, state, matrices, layer, light, overlay,
                        HitColor.armorColor(color), sprite, outline, crumbling);
            } finally {
                busy = false;
            }
            return true;
        }

        // Dla pozostałych modeli sprawdzamy tylko warstwy zbroi.
        if (!ArmorLayers.isArmorLayer(layer) || ArmorLayers.isExcluded(layer)) return false;

        // Preferowane: warstwa z nakładką obrażeń (identycznie jak ciało gracza, 0.1 = sam kolor).
        RenderLayer withOverlay = ArmorLayers.map(layer);
        boolean overlayWorks = withOverlay != layer;

        busy = true;
        try {
            if (overlayWorks) {
                queue.submitModel(model, state, matrices, withOverlay, light,
                        OverlayTexture.getUv(0.0F, true), color, sprite, outline, crumbling);
            } else {
                // Awaryjnie: mnożenie koloru wierzchołków.
                queue.submitModel(model, state, matrices, layer, light, overlay, HitColor.armorColor(color),
                        sprite, outline, crumbling);
            }
        } finally {
            busy = false;
        }
        return true;
    }
}
