package pl.pvphud.gui;

import net.minecraft.client.MinecraftClient;
import pl.pvphud.ModConfig;
import pl.pvphud.gui.Rows.Row;
import pl.pvphud.hud.Fx;
import pl.pvphud.hud.SoundFx;
import pl.pvphud.hud.Themes;
import pl.pvphud.hud.Warnings;
import pl.pvphud.render.CubeStyles;
import pl.pvphud.render.KillEffects;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/** Kafelki menu i ich ustawienia. */
final class Modules {
    private Modules() {}

    /** on == null: kafelek bez przełącznika. rows budowane na nowo po zmianie profilu. */
    record Module(String id, String name, String icon, Supplier<String> sub, BooleanSupplier on, Consumer<Boolean> setOn,
                  Function rows) {}

    interface Function {
        List<Row> build(ConfigScreen s);
    }

    static final String[] TABS = {"Wygląd", "Walka", "Ekran"};
    static final String[] TAB_ICONS = {"palette", "combo", "layout"};

    private static ModConfig k() {
        return ModConfig.I;
    }

    private static Row toggle(String n, BooleanSupplier g, Consumer<Boolean> s) {
        return new Rows.Toggle(n, g, s);
    }

    private static Row slider(String n, double min, double max, double step, String fmt, DoubleSupplier g, DoubleConsumer s) {
        return new Rows.Slider(n, min, max, step, fmt, g, s);
    }

    private static Row swatches(String n, IntSupplier g, IntConsumer s) {
        return new Rows.Swatches(n, g, v -> s.accept(v | 0xFF000000));
    }

    private static Row color(String n, IntSupplier g, IntConsumer s) {
        return new Rows.ColorField(n, g, s);
    }

    private static Row header(String t) {
        return new Rows.Header(t);
    }

    private static Row info(String t) {
        return new Rows.Info(t);
    }

    private static void elemRows(List<Row> r, ModConfig.Elem e, String prefix, boolean hasVertical) {
        if (hasVertical) r.add(toggle(prefix + "Układ pionowy", () -> e.vertical, v -> e.vertical = v));
        r.add(toggle(prefix + "Tło i ramka", () -> e.bg, v -> e.bg = v));
        r.add(slider(prefix + "Skala", 0.5, 3, 0.05, "%.2fx", () -> e.scale, v -> e.scale = (float) v));
        r.add(slider(prefix + "Pozycja X", 0, 1, 0.005, "%.3f", () -> e.x, v -> e.x = (float) v));
        r.add(slider(prefix + "Pozycja Y", 0, 1, 0.005, "%.3f", () -> e.y, v -> e.y = (float) v));
    }

    private static Module elemModule(String id, String name, String icon, String sub, Supplier<ModConfig.Elem> e,
                                     boolean vertical, Consumer<List<Row>> extra) {
        return new Module(id, name, icon, () -> sub, () -> e.get().enabled, v -> e.get().enabled = v, s -> {
            List<Row> r = new ArrayList<>();
            elemRows(r, e.get(), "", vertical);
            extra.accept(r);
            return r;
        });
    }

    static List<List<Module>> build() {
        List<Module> look = new ArrayList<>();
        List<Module> fight = new ArrayList<>();
        List<Module> screen = new ArrayList<>();

        // ------------------------------------------------------------ Wygląd
        look.add(new Module("themes", "Motywy", "palette", () -> "Kolory całego moda", null, null, s -> {
            List<Row> r = new ArrayList<>();
            for (Themes.Theme t : Themes.ALL) r.add(new Rows.Button(t.name(), () -> Themes.apply(t)));
            r.add(info("Motyw zmienia kolory menu i paneli na ekranie."));
            return r;
        }));
        look.add(new Module("menu", "Menu i animacje", "gear", () -> "Kolory i szybkość", null, null, s -> {
            List<Row> r = new ArrayList<>();
            r.add(swatches("Kolor akcentu", () -> k().accent, v -> k().accent = v));
            r.add(color("Kolor panelu", () -> k().menuColor, v -> k().menuColor = v | 0xFF000000));
            r.add(slider("Krycie menu", 0.55, 1, 0.01, "%.2f", () -> k().menuOpacity, v -> k().menuOpacity = (float) v));
            r.add(slider("Zaokrąglenie", 0, 18, 1, "%.0f", () -> k().menuRadius, v -> k().menuRadius = (int) v));
            r.add(header("Animacje"));
            r.add(toggle("Animacje menu", () -> k().animEnabled, v -> k().animEnabled = v));
            r.add(slider("Czas animacji", 100, 600, 10, "%.0f ms", () -> k().animMs, v -> k().animMs = (int) v));
            return r;
        }));
        look.add(new Module("cross", "Celownik", "cross", () -> "Własny, pikselowy",
                () -> k().crossEnabled, v -> k().crossEnabled = v, s -> {
            List<Row> r = new ArrayList<>();
            r.add(new Rows.CrossGrid());
            r.add(swatches("Kolor pędzla", () -> k().crossBrush, v -> k().crossBrush = v));
            r.add(slider("Rozmiar", 0.5, 5, 0.25, "%.2fx", () -> k().crossScale, v -> k().crossScale = (float) v));
            r.add(slider("Przezroczystość", 0.1, 1, 0.05, "%.2f", () -> k().crossOpacity, v -> k().crossOpacity = (float) v));
            r.add(toggle("Ukryj celownik vanilla", () -> k().crossHideVanilla, v -> k().crossHideVanilla = v));
            r.add(new Rows.Button("Gotowe kształty i czyszczenie", () -> s.openChild(new CrosshairScreen(s))));
            r.add(info("Lewy przycisk maluje, prawy gumkuje."));
            return r;
        }));
        look.add(new Module("hands", "Itemy w rękach", "hand", () -> "Pozycja i uderzenie", null, null, s -> {
            List<Row> r = new ArrayList<>();
            r.add(new Rows.Button("Otwórz edytor ułożenia", () -> s.openChild(new ItemPoseScreen(s))));
            r.add(info("Ustawienia dotyczą całej kategorii (np. wszystkich mieczy). Pusta ręka zostaje bez zmian."));
            return r;
        }));

        look.add(new Module("cosmetics", "Kosmetyki", "wings", () -> "Skrzydła i dodatki",
                () -> k().cosmeticsEnabled, v -> k().cosmeticsEnabled = v, s -> {
            List<Row> r = new ArrayList<>();
            r.add(new Rows.Button("Otwórz edytor kosmetyków", () -> s.openChild(new CosmeticsScreen(s))));
            r.add(info("Widzisz je tylko Ty: w widoku z trzeciej osoby (F5) i w edytorze."));
            return r;
        }));

        // ------------------------------------------------------------ Walka
        fight.add(new Module("hitcolor", "HitColor", "drop", () -> "Kolor trafionych",
                () -> k().hitColorEnabled, v -> k().hitColorEnabled = v, s -> {
            List<Row> r = new ArrayList<>();
            r.add(swatches("Kolor", () -> k().hitColor, v -> k().hitColor = v));
            r.add(slider("Przezroczystość", 0.1, 1, 0.05, "%.2f", () -> k().hitOpacity, v -> k().hitOpacity = (float) v));
            r.add(toggle("Podświetlaj zbroję", () -> k().hitColorArmorEnabled, v -> k().hitColorArmorEnabled = v));
            return r;
        }));
        fight.add(new Module("panelfx", "Efekt panelu", "panel", () -> "Cząsteczki po trafieniu",
                () -> k().attackFxEnabled, v -> k().attackFxEnabled = v, s -> {
            List<Row> r = new ArrayList<>();
            r.add(new Rows.Select("Rodzaj efektu", new String[]{"Gwiazdki", "Iskry", "Konfetti", "Fale", "Błysk panelu", "Mieszany"},
                    () -> k().attackFxStyle, v -> k().attackFxStyle = v));
            r.add(slider("Ilość cząsteczek", 1, 30, 1, "%.0f", () -> k().attackFxCount, v -> k().attackFxCount = (int) v));
            r.add(toggle("Różne kolory", () -> k().attackFxRainbow, v -> k().attackFxRainbow = v));
            r.add(swatches("Kolor (gdy jeden)", () -> k().attackFxColor, v -> k().attackFxColor = v));
            r.add(new Rows.Button("Test efektu", Fx::testAttack));
            return r;
        }));
        fight.add(new Module("kill", "Efekt zabójstwa", "skull", () -> {
            for (KillEffects.Effect e : KillEffects.ALL) if (e.id().equals(k().killFx)) return e.name();
            return "Animacja po zabójstwie";
        }, () -> k().killFxEnabled, v -> k().killFxEnabled = v, s -> List.of()));
        fight.add(new Module("aura", "Aura", "spark",
                () -> CubeStyles.NAMES[Math.floorMod(k().cubesStyle, CubeStyles.NAMES.length)],
                () -> k().cubesEnabled, v -> k().cubesEnabled = v, s -> {
            List<Row> r = new ArrayList<>();
            r.add(new Rows.AuraStyles());
            r.add(swatches("Kolor", () -> k().cubesColor, v -> k().cubesColor = v));
            r.add(slider("Liczba", 1, 3, 1, "%.0f", () -> k().cubesCount, v -> k().cubesCount = (int) v));
            r.add(slider("Rozmiar", 2, 10, 0.5, "%.1f", () -> k().cubesSize, v -> k().cubesSize = (float) v));
            r.add(slider("Prędkość", 0.2, 4, 0.1, "%.1fx", () -> k().cubesSpeed, v -> k().cubesSpeed = (float) v));
            r.add(slider("Długość szlaku", 0.1, 1, 0.05, "%.2f s", () -> k().cubesTrail, v -> k().cubesTrail = (float) v));
            r.add(toggle("Iskry i poświata", () -> k().cubesSparks, v -> k().cubesSparks = v));
            r.add(new Rows.Segmented("Ruch meteorytu", new String[]{"Orbita", "Losowe latanie"},
                    () -> k().cubesMode, v -> k().cubesMode = v));
            r.add(toggle("Meteoryt 3D", () -> k().cubes3D, v -> k().cubes3D = v));
            r.add(info("Widać tylko, gdy patrzysz na gracza, którego możesz uderzyć."));
            return r;
        }));
        fight.add(new Module("hitbox", "Hitboxy", "box", () -> "Linie i marker",
                () -> k().hitboxEnabled, v -> k().hitboxEnabled = v, s -> {
            List<Row> r = new ArrayList<>();
            r.add(color("Kolor", () -> k().hitboxColor, v -> k().hitboxColor = v));
            r.add(slider("Grubość", 0.5, 10, 0.5, "%.1f", () -> k().hitboxThickness, v -> k().hitboxThickness = (float) v));
            r.add(slider("Zasięg", 8, 128, 4, "%.0f m", () -> k().hitboxRange, v -> k().hitboxRange = (float) v));
            r.add(toggle("Inny kolor, gdy patrzę", () -> k().hitboxLookEnabled, v -> k().hitboxLookEnabled = v));
            r.add(color("Kolor (patrzę)", () -> k().hitboxLookColor, v -> k().hitboxLookColor = v));
            r.add(header("Marker na celu"));
            r.add(toggle("Marker włączony", () -> k().markerEnabled, v -> k().markerEnabled = v));
            r.add(color("Kolor markera", () -> k().markerColor, v -> k().markerColor = v));
            r.add(new Rows.Segmented("Styl markera", new String[]{"Pełny", "Kontur", "Rogi"},
                    () -> k().markerStyle, v -> k().markerStyle = v));
            r.add(slider("Rozmiar markera", 2, 30, 1, "%.0f", () -> k().markerSize, v -> k().markerSize = (float) v));
            r.add(slider("Prędkość obrotu", 0.1, 5, 0.1, "%.1fx", () -> k().markerSpeed, v -> k().markerSpeed = (float) v));
            r.add(slider("Grubość linii", 0.05, 0.5, 0.01, "%.2f", () -> k().markerThickness, v -> k().markerThickness = (float) v));
            r.add(slider("Długość rogów", 0.05, 0.5, 0.01, "%.2f", () -> k().markerCornerLen, v -> k().markerCornerLen = (float) v));
            r.add(toggle("Rogi rozłączone", () -> k().markerCornersSeparate, v -> k().markerCornersSeparate = v));
            return r;
        }));
        fight.add(new Module("warn", "Ostrzeżenia", "warn", () -> "Zbroja i HP",
                () -> k().lowHpEnabled || k().armorWarnEnabled, v -> {
            k().lowHpEnabled = v;
            k().armorWarnEnabled = v;
        }, s -> {
            List<Row> r = new ArrayList<>();
            r.add(header("Niskie HP"));
            r.add(toggle("Czerwone brzegi ekranu", () -> k().lowHpEnabled, v -> k().lowHpEnabled = v));
            r.add(slider("Poniżej (serca)", 1, 10, 0.5, "%.1f", () -> k().lowHpHearts, v -> k().lowHpHearts = (float) v));
            r.add(swatches("Kolor", () -> k().lowHpColor, v -> k().lowHpColor = v));
            r.add(slider("Przezroczystość", 0.1, 1, 0.05, "%.2f", () -> k().lowHpOpacity, v -> k().lowHpOpacity = (float) v));
            r.add(slider("Szerokość brzegów", 0.05, 0.35, 0.01, "%.2f", () -> k().lowHpSize, v -> k().lowHpSize = (float) v));
            r.add(toggle("Pulsowanie", () -> k().lowHpPulse, v -> k().lowHpPulse = v));
            r.add(new Rows.Button("Podgląd (2,5 s)", () -> Warnings.previewUntil = System.currentTimeMillis() + 2500));
            r.add(header("Zbroja"));
            r.add(toggle("Wykrzyknik na zbroi", () -> k().armorWarnEnabled, v -> k().armorWarnEnabled = v));
            r.add(slider("Ostrzegaj poniżej", 1, 50, 1, "%.0f %%", () -> k().armorWarnPercent, v -> k().armorWarnPercent = (float) v));
            r.add(toggle("Dźwięk ostrzeżenia", () -> k().armorWarnSound, v -> k().armorWarnSound = v));
            r.add(slider("Głośność", 0.05, 1, 0.05, "%.2f", () -> k().armorWarnVolume, v -> k().armorWarnVolume = (float) v));
            r.add(new Rows.Button("Test dźwięku", () -> SoundFx.play(k().armorWarnVolume)));
            return r;
        }));
        fight.add(elemModule("combo", "Combo", "combo", "Licznik i dystans", () -> k().comboHud, false, r -> {
            r.add(toggle("Dystans uderzenia", () -> k().comboShowDist, v -> k().comboShowDist = v));
            r.add(toggle("Licznik combo", () -> k().comboShowCombo, v -> k().comboShowCombo = v));
            r.add(slider("Reset combo po", 0.5, 6, 0.5, "%.1f s", () -> k().comboTimeout, v -> k().comboTimeout = (float) v));
            r.add(slider("Czas dystansu", 1, 15, 0.5, "%.1f s", () -> k().distShowTime, v -> k().distShowTime = (float) v));
        }));
        fight.add(elemModule("cooldowns", "Cooldowny", "clock", "Perły i itemy", () -> k().cooldownHud, true, r -> {
            r.add(slider("Maks. naraz", 1, 8, 1, "%.0f", () -> k().cooldownMax, v -> k().cooldownMax = (int) v));
            r.add(toggle("Pokaż custom model data", () -> k().cooldownCmd, v -> k().cooldownCmd = v));
        }));

        // ------------------------------------------------------------ Ekran
        screen.add(new Module("target", "Panel przeciwnika", "panel", () -> "Zdrowie i zbroja",
                () -> k().targetEnabled, v -> k().targetEnabled = v, s -> {
            List<Row> r = new ArrayList<>();
            r.add(new Rows.TargetPreview());
            r.add(new Rows.Segmented("Kiedy pokazać", new String[]{"Po trafieniu", "Po spojrzeniu", "Oba"},
                    () -> k().targetMode, v -> k().targetMode = v));
            r.add(slider("Czas pokazania", 1, 15, 0.5, "%.1f s", () -> k().targetTime, v -> k().targetTime = (float) v));
            r.add(slider("Skala", 0.5, 3, 0.05, "%.2fx", () -> k().targetScale, v -> k().targetScale = (float) v));
            r.add(toggle("Główka gracza", () -> k().targetShowHead, v -> k().targetShowHead = v));
            r.add(toggle("Zdrowie", () -> k().targetShowHealth, v -> k().targetShowHealth = v));
            r.add(new Rows.Segmented("Styl zdrowia", new String[]{"Pasek", "Liczba", "Oba"},
                    () -> k().targetHealthStyle, v -> k().targetHealthStyle = v));
            r.add(toggle("Serca zamiast HP", () -> k().targetHearts, v -> k().targetHearts = v));
            r.add(toggle("Ikony serc", () -> k().targetHealthIcons, v -> k().targetHealthIcons = v));
            r.add(toggle("Itemy w rękach", () -> k().targetShowHands, v -> k().targetShowHands = v));
            r.add(toggle("Zbroja", () -> k().targetShowArmor, v -> k().targetShowArmor = v));
            r.add(toggle("Układ pionowy", () -> k().targetVertical, v -> k().targetVertical = v));
            r.add(header("Pozycja"));
            r.add(slider("Pozycja X", 0, 1, 0.005, "%.3f", () -> k().targetX, v -> k().targetX = (float) v));
            r.add(slider("Pozycja Y", 0, 1, 0.005, "%.3f", () -> k().targetY, v -> k().targetY = (float) v));
            r.add(header("Kolory paneli na ekranie"));
            r.add(color("Tło", () -> k().targetBg, v -> k().targetBg = v));
            r.add(color("Ramka", () -> k().targetBorder, v -> k().targetBorder = v));
            r.add(color("Tekst", () -> k().targetText, v -> k().targetText = v));
            r.add(slider("Zaokrąglenie paneli", 0, 12, 1, "%.0f", () -> k().targetRadius, v -> k().targetRadius = (int) v));
            return r;
        }));
        screen.add(new Module("status", "Status HUD", "layout", () -> "Efekty i zbroja",
                () -> k().effectsHud.enabled || k().armorHud.enabled || k().itemHud.enabled, v -> {
            k().effectsHud.enabled = v;
            k().armorHud.enabled = v;
            k().itemHud.enabled = v;
        }, s -> {
            List<Row> r = new ArrayList<>();
            r.add(toggle("Cały HUD moda", () -> k().hudEnabled, v -> k().hudEnabled = v));
            r.add(toggle("Ukryj vanilla efekty", () -> k().hideVanillaEffects, v -> k().hideVanillaEffects = v));
            r.add(new Rows.Segmented("Wytrzymałość", new String[]{"Pasek", "Liczba", "Oba"},
                    () -> k().statusDurStyle, v -> k().statusDurStyle = v));
            r.add(toggle("Liczba itemów zamiast dura", () -> k().itemCountInsteadOfDura, v -> k().itemCountInsteadOfDura = v));
            r.add(header("Twoje efekty"));
            r.add(toggle("Efekty: włączone", () -> k().effectsHud.enabled, v -> k().effectsHud.enabled = v));
            elemRows(r, k().effectsHud, "Efekty: ", true);
            r.add(slider("Efekty: maks.", 1, 16, 1, "%.0f", () -> k().effectsHud.max, v -> k().effectsHud.max = (int) v));
            r.add(header("Twoja zbroja"));
            r.add(toggle("Zbroja: włączona", () -> k().armorHud.enabled, v -> k().armorHud.enabled = v));
            elemRows(r, k().armorHud, "Zbroja: ", true);
            r.add(header("Trzymane itemy"));
            r.add(toggle("Itemy: włączone", () -> k().itemHud.enabled, v -> k().itemHud.enabled = v));
            elemRows(r, k().itemHud, "Itemy: ", true);
            return r;
        }));
        screen.add(elemModule("coords", "Koordynaty", "pin", "Pozycja i kierunek", () -> k().coordsHud, false, r -> {
            r.add(toggle("Kierunki 8-stronne", () -> k().compass8, v -> k().compass8 = v));
            r.add(toggle("Drugi wymiar (OW/Nether)", () -> k().coordsShowOther, v -> k().coordsShowOther = v));
        }));
        screen.add(elemModule("ping", "Ping i CPS", "ping", "Małe okno", () -> k().pingHud, false, r -> {
            r.add(toggle("Pokaż ping", () -> k().pingShow, v -> k().pingShow = v));
            r.add(toggle("Pokaż CPS", () -> k().cpsShow, v -> k().cpsShow = v));
            r.add(toggle("CPS prawego przycisku", () -> k().cpsRight, v -> k().cpsRight = v));
        }));
        screen.add(elemModule("keys", "Keystrokes", "keys", "WASD i myszka", () -> k().keysHud, false, r -> {
            r.add(toggle("Przyciski myszy", () -> k().keysShowMouse, v -> k().keysShowMouse = v));
            r.add(toggle("Spacja", () -> k().keysShowSpace, v -> k().keysShowSpace = v));
        }));
        screen.add(elemModule("counter", "Licznik itemów", "cube", "Wybrane itemy", () -> k().counterHud, true, r ->
                r.add(new Rows.Button("Wybierz itemy", () -> {
                    MinecraftClient mc = MinecraftClient.getInstance();
                    if (mc.currentScreen instanceof ConfigScreen s) s.openChild(new ItemPickerScreen(s));
                }))));

        return List.of(look, fight, screen);
    }
}
