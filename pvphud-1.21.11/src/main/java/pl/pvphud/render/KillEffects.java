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
 * (pozycja stóp zabitego) oraz obrazek ikony (assets/pvphud/textures/gui/kill/<id>.png) i jego rozmiar w pikselach.
 */
public final class KillEffects {
    private KillEffects() {}

    /** icon = obrazek (zrzut ekranu: szary model gracza z efektem, bez tła) o rozmiarze iconW x iconH pikseli. */
    public record Effect(String id, String name, Consumer<Vec3d> start, Identifier icon, int iconW, int iconH) {}

    public static final List<Effect> ALL = new ArrayList<>();

    static {
        ALL.add(new Effect("crystals", "Kryształy 3D", KillCrystals::start,
                Identifier.of("pvphud", "textures/gui/kill/crystals.png"), 548, 328));
        ALL.add(new Effect("hammer", "Ban Hammer", KillHammer::start,
                Identifier.of("pvphud", "textures/gui/kill/hammer.png"), 548, 328));
        ALL.add(new Effect("ray", "Boży promień", KillRay::start,
                Identifier.of("pvphud", "textures/gui/kill/ray.png"), 548, 328));
        ALL.add(new Effect("van", "Biały van", KillVan::start,
                Identifier.of("pvphud", "textures/gui/kill/van.png"), 548, 328));
        ALL.add(new Effect("cube", "Kostka Rubika", KillCube::start,
                Identifier.of("pvphud", "textures/gui/kill/cube.png"), 548, 328));
        ALL.add(new Effect("knight", "Skoczek", KillKnight::start,
                Identifier.of("pvphud", "textures/gui/kill/knight.png"), 548, 328));
        ALL.add(new Effect("hole", "Czarna dziura", KillHole::start,
                Identifier.of("pvphud", "textures/gui/kill/hole.png"), 548, 328));
        ALL.add(new Effect("anvil", "Kowadło", KillAnvil::start,
                Identifier.of("pvphud", "textures/gui/kill/anvil.png"), 548, 328));
        ALL.add(new Effect("hands", "Ręce zombie", KillHands::start,
                Identifier.of("pvphud", "textures/gui/kill/hands.png"), 548, 328));
        ALL.add(new Effect("dragon", "Czerwony smok", KillDragon::start,
                Identifier.of("pvphud", "textures/gui/kill/dragon.png"), 548, 328));
        ALL.add(new Effect("ufo", "UFO", KillUfo::start,
                Identifier.of("pvphud", "textures/gui/kill/ufo.png"), 548, 328));
        ALL.add(new Effect("reaper", "Kosiarz", KillReaper::start,
                Identifier.of("pvphud", "textures/gui/kill/reaper.png"), 548, 328));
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

    /** Ikona karty: obrazek skalowany do szerokości w (wysokość z proporcji); zwraca narysowaną wysokość. */
    public static int drawIcon(DrawContext c, Effect e, int x, int y, int w) {
        int h = Math.round(w * (float) e.iconH() / e.iconW());
        c.drawTexture(RenderPipelines.GUI_TEXTURED, e.icon(), x, y, 0f, 0f, w, h, e.iconW(), e.iconH(), e.iconW(), e.iconH());
        return h;
    }
}
