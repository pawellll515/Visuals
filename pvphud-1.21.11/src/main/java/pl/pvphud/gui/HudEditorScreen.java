package pl.pvphud.gui;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import pl.pvphud.ModConfig;
import pl.pvphud.hud.Hud;
import pl.pvphud.util.Gfx;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Edytor HUD: przeciągasz elementy myszką, kółkiem zmieniasz skalę.
 * Sam HUD rysuje się normalnie pod spodem, a edytor tylko nakłada ramki na ostatnio narysowane elementy.
 */
public class HudEditorScreen extends Screen {

    private final Screen parent;
    private String drag;

    public HudEditorScreen(Screen parent) {
        super(Text.literal("Edytor HUD"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        Hud.editing = true;
        addDrawableChild(ButtonWidget.builder(Text.literal("Gotowe"), b -> close())
                .dimensions(width / 2 - 84, height - 34, 80, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Reset pozycji"), b -> resetAll())
                .dimensions(width / 2 + 4, height - 34, 80, 20).build());
    }

    @Override
    public void removed() {
        Hud.editing = false;
        ModConfig.save();
    }

    @Override
    public void renderBackground(DrawContext c, int mx, int my, float d) {
        // własne lekkie przyciemnienie rysujemy w render()
    }

    private static String title(String key) {
        return switch (key) {
            case "target" -> "Panel przeciwnika";
            case "effects" -> "Efekty";
            case "armor" -> "Zbroja";
            case "items" -> "Itemy w rękach";
            case "coords" -> "Koordynaty";
            case "ping" -> "Ping i CPS";
            case "keys" -> "Keystrokes";
            case "cooldowns" -> "Cooldowny";
            case "combo" -> "Combo i dystans";
            case "counter" -> "Licznik itemów";
            default -> key;
        };
    }

    private static float scaleOf(String key) {
        ModConfig k = ModConfig.I;
        return switch (key) {
            case "target" -> k.targetScale;
            case "effects" -> k.effectsHud.scale;
            case "armor" -> k.armorHud.scale;
            case "items" -> k.itemHud.scale;
            default -> k.elem(key) != null ? k.elem(key).scale : 1f;
        };
    }

    private List<Map.Entry<String, int[]>> entriesTopFirst() {
        List<Map.Entry<String, int[]>> l = new ArrayList<>(Hud.BOUNDS.entrySet());
        java.util.Collections.reverse(l);
        return l;
    }

    private String hit(double mx, double my) {
        for (Map.Entry<String, int[]> e : entriesTopFirst()) {
            int[] b = e.getValue();
            if (mx >= b[0] - 3 && mx < b[0] + b[2] + 3 && my >= b[1] - 3 && my < b[1] + b[3] + 3) return e.getKey();
        }
        return null;
    }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        ModConfig k = ModConfig.I;
        TextRenderer tr = textRenderer;
        c.fill(0, 0, width, height, 0x38000000);

        String over = drag != null ? drag : hit(mx, my);
        for (Map.Entry<String, int[]> e : Hud.BOUNDS.entrySet()) {
            int[] b = e.getValue();
            boolean on = e.getKey().equals(over);
            // blade tło nieaktywnych ramek (12% krycia) pomijamy: to połowa kosztu rysowania ramki, a prawie nic nie widać
            if (on) Gfx.rounded(c, b[0] - 3, b[1] - 3, b[2] + 6, b[3] + 6, 6, Gfx.withAlpha(k.accent, 0.30f));
            Gfx.ring(c, b[0] - 3, b[1] - 3, b[2] + 6, b[3] + 6, 6, Gfx.withAlpha(k.accent, on ? 1f : 0.65f));
            String label = title(e.getKey());
            int lw = tr.getWidth(label) + 10;
            int ly = Math.max(2, b[1] - 18);
            Gfx.rounded(c, b[0] - 3, ly, lw, 13, 5, k.accent);
            c.drawTextWithShadow(tr, label, b[0] + 2, ly + 3, 0xFFFFFFFF);
            if (on) {
                String sc = String.format("x%.2f", scaleOf(e.getKey()));
                c.drawTextWithShadow(tr, sc, b[0] - 3, b[1] + b[3] + 6, 0xFFFFFFFF);
            }
        }

        String hint = "Przeciągnij element · Kółko myszy: skala · Prawy Shift / Esc: zapisz i wyjdź";
        int hw = tr.getWidth(hint) + 16;
        Gfx.rounded(c, width / 2 - hw / 2, 8, hw, 18, 7, 0xB0101420);
        Gfx.ring(c, width / 2 - hw / 2, 8, hw, 18, 7, Gfx.withAlpha(k.accent, 0.7f));
        c.drawCenteredTextWithShadow(tr, hint, width / 2, 13, 0xFFFFFFFF);

        super.render(c, mx, my, delta);
    }

    // ----------------------------------------------------------------- input

    @Override
    public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubled) {
        double mx = click.x(), my = click.y();
        int button = click.button();
        if (super.mouseClicked(click, doubled)) return true;
        if (button == 0) {
            drag = hit(mx, my);
            return drag != null;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(net.minecraft.client.gui.Click click, double dx, double dy) {
        double mx = click.x(), my = click.y();
        int button = click.button();
        if (drag == null) return super.mouseDragged(click, dx, dy);
        ModConfig k = ModConfig.I;
        float fx = (float) (dx / width);
        float fy = (float) (dy / height);
        switch (drag) {
            case "target" -> {
                k.targetX = MathHelper.clamp(k.targetX + fx, 0f, 1f);
                k.targetY = MathHelper.clamp(k.targetY + fy, 0f, 1f);
            }
            case "effects" -> move(k.effectsHud, fx, fy);
            case "armor" -> move(k.armorHud, fx, fy);
            case "items" -> move(k.itemHud, fx, fy);
            default -> {
                if (k.elem(drag) != null) move(k.elem(drag), fx, fy);
            }
        }
        return true;
    }

    private static void move(ModConfig.Elem e, float fx, float fy) {
        e.x = MathHelper.clamp(e.x + fx, 0f, 1f);
        e.y = MathHelper.clamp(e.y + fy, 0f, 1f);
    }

    @Override
    public boolean mouseReleased(net.minecraft.client.gui.Click click) {
        double mx = click.x(), my = click.y();
        int button = click.button();
        drag = null;
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double h, double v) {
        String key = drag != null ? drag : hit(mx, my);
        if (key == null) return super.mouseScrolled(mx, my, h, v);
        float d = v > 0 ? 0.05f : -0.05f;
        ModConfig k = ModConfig.I;
        switch (key) {
            case "target" -> k.targetScale = MathHelper.clamp(k.targetScale + d, 0.5f, 3f);
            case "effects" -> k.effectsHud.scale = MathHelper.clamp(k.effectsHud.scale + d, 0.5f, 3f);
            case "armor" -> k.armorHud.scale = MathHelper.clamp(k.armorHud.scale + d, 0.5f, 3f);
            case "items" -> k.itemHud.scale = MathHelper.clamp(k.itemHud.scale + d, 0.5f, 3f);
            default -> {
                ModConfig.Elem e = k.elem(key);
                if (e != null) e.scale = MathHelper.clamp(e.scale + d, 0.5f, 3f);
            }
        }
        return true;
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyInput input) {
        int keyCode = input.key(), scanCode = input.scancode(), modifiers = input.modifiers();
        if (keyCode == 344 /* prawy Shift */) {
            close();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }

    private static void resetAll() {
        ModConfig k = ModConfig.I;
        ModConfig d = new ModConfig();
        k.targetX = d.targetX;
        k.targetY = d.targetY;
        k.targetScale = d.targetScale;
        copy(k.effectsHud, d.effectsHud);
        copy(k.armorHud, d.armorHud);
        copy(k.itemHud, d.itemHud);
        for (String key : ModConfig.ELEM_KEYS) copy(k.elem(key), d.elem(key));
    }

    private static void copy(ModConfig.Elem to, ModConfig.Elem from) {
        to.x = from.x;
        to.y = from.y;
        to.scale = from.scale;
    }
}
