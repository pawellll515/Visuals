package pl.pvphud.hud;

import net.minecraft.client.model.Model;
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
    private static int logged;

    /** @return true, jeśli wywołanie zostało obsłużone (oryginał ma być anulowany). */
    public static <S> boolean tint(RenderCommandQueue queue, Model<? super S> model, S state, MatrixStack matrices,
                                   RenderLayer layer, int light, int overlay, int color, Sprite sprite, int outline,
                                   ModelCommandRenderer.CrumblingOverlayCommand crumbling) {
        if (busy || !HitColor.armorTint()) return false;

        String name = String.valueOf(layer);
        if (logged < 4) {
            logged++;
            System.out.println("[PvpHUD] warstwa przy rannym bycie: " + name);
        }
        if (!name.contains("armor_cutout") && !name.contains("armor_translucent")) return false;
        if (ArmorLayers.isExcluded(layer)) return false;   // peleryny / elytry bez zmian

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
