package pl.pvphud.render;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import pl.pvphud.ModConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Rejestr kill efektów. Żeby dodać nowy efekt, dopisz wpis w ALL: id, nazwa, funkcja startująca efekt w świecie
 * (pozycja stóp zabitego) oraz obrazek ikony (assets/pvphud/textures/gui/kill/<id>.png, 256x256).
 */
public final class KillEffects {
    private KillEffects() {}

    /** icon = prerenderowany obrazek 256x256 (szary model gracza 3D z efektem), jak zrzut ekranu. */
    public record Effect(String id, String name, Consumer<Vec3d> start, Identifier icon) {}

    public static final List<Effect> ALL = new ArrayList<>();

    static {
        ALL.add(new Effect("crystals", "Kryształy 3D", KillCrystals::start,
                Identifier.of("pvphud", "textures/gui/kill/crystals.png")));
    }

    public static Effect current() {
        String id = ModConfig.I.killFx;
        for (Effect e : ALL) if (e.id().equals(id)) return e;
        return ALL.get(0);
    }

    public static Effect byId(String id) {
        for (Effect e : ALL) if (e.id().equals(id)) return e;
        return null;
    }

    /** Odtwarza aktualnie wybrany efekt na pozycji stóp zabitego gracza. */
    public static void play(Vec3d feet) {
        current().start().accept(feet);
    }

    /** Ikona karty: obrazek efektu skalowany do kwadratu size x size. */
    public static void drawIcon(DrawContext c, Effect e, int x, int y, int size) {
        c.drawTexture(RenderPipelines.GUI_TEXTURED, e.icon(), x, y, 0f, 0f, size, size, 256, 256, 256, 256);
    }
}
