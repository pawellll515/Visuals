package pl.pvphud;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Cała konfiguracja moda. Zapisywana do config/pvphud.json. Kolory są w formacie ARGB. */
public class ModConfig {

    public static class Elem {
        public boolean enabled = true;
        public float x, y;          // pozycja jako ułamek ekranu (0..1), lewy górny róg
        public float scale = 1f;
        public boolean vertical;
        public boolean bg;          // tło za elementem
        public int max = 8;         // max liczba pozycji (efekty)

        public Elem() {}
        public Elem withBg() {
            this.bg = true;
            return this;
        }
        public Elem(float x, float y, boolean vertical) {
            this.x = x;
            this.y = y;
            this.vertical = vertical;
        }
    }

    /** Pozycja, skala i rotacja itemu w ręce (widok z pierwszej osoby). */
    /** Ułożenie itemu danej kategorii w ręce (1. osoba) oraz modyfikacja animacji uderzenia. */
    public static class HandCfg {
        public boolean enabled;
        public float x, y, z;        // przesunięcie
        public float scale = 1f;
        public float rx, ry, rz;     // obrót w stopniach

        public boolean swingEnabled;                 // własna animacja uderzenia zamiast vanilla
        public float swingDown = 5f;                 // 0..15: jak nisko schodzi item przy uderzeniu (0 = wcale)
        public float swingForward = 5f;              // 0..15: jak bardzo pochyla się w przód (15 = do poziomu)
        public float swingScale = 1f;                // rozmiar w szczycie uderzenia (1 = bez zmian)
        public float swingSpeed = 1f;                // tempo własnej animacji (1 = normalnie, 2 = dwa razy szybciej)
    }

    public static ModConfig I = new ModConfig();

    public int cfgVersion = 0;
    public boolean hudEnabled = true;

    // ---- Target HUD ----
    public boolean targetEnabled = true;
    public int targetMode = 2;              // 0 = po uderzeniu, 1 = gdy patrzę, 2 = uderzenie + patrzenie
    public float targetTime = 4f;           // sekundy
    public float targetX = 0.5f, targetY = 0.62f; // środek panelu
    public float targetScale = 1f;
    public boolean targetVertical = false;
    public boolean targetShowHealth = true;
    public boolean targetHearts = true;     // true = serca (1 serce = 2 HP), false = HP
    public boolean targetHealthIcons = true; // ikony serc (zdrowie + absorpcja) zamiast samego tekstu
    public int targetHealthStyle = 2;       // 0 pasek, 1 liczba, 2 oba
    public boolean targetShowHands = true;
    public boolean targetShowArmor = true;
    public boolean targetShowHead = true;    // główka gracza po lewej stronie panelu
    public boolean targetShowEffects = true;
    public int targetDurStyle = 2;          // 0 pasek vanilla, 1 liczba, 2 oba
    public int targetMaxEffects = 6;
    public int targetBg = 0xE60E1018;
    public int targetBorder = 0x24FFFFFF;
    public int targetText = 0xFFFFFFFF;
    public int targetRadius = 8;

    // ---- Status HUD (twój własny) ----
    public Elem effectsHud = new Elem(0.012f, 0.25f, true);
    public Elem armorHud = new Elem(0.012f, 0.62f, true);
    public Elem itemHud = new Elem(0.74f, 0.88f, false);
    public int statusDurStyle = 2;
    public boolean itemCountInsteadOfDura = true;
    public boolean hideVanillaEffects = true;

    // ---- Marker na celu ----
    public boolean markerEnabled = true;
    public int markerColor = 0xFFFF4D4D;
    public float markerSize = 8f;           // połowa boku, w setnych bloku
    public float markerSpeed = 1f;
    public int markerStyle = 0;             // 0 pełny (z wypełnieniem), 1 kontur, 2 same rogi
    public float markerCornerLen = 0.3f;    // długość rogu jako ułamek boku (0.5 = rogi się stykają)
    public boolean markerCornersSeparate = true; // rogi nigdy się nie łączą (maks. 0.45 boku)
    public float markerThickness = 0.18f;   // grubość linii jako ułamek połowy boku

    // ---- Kostki ze szlakiem (wokół gracza, na którego patrzę) ----
    public boolean cubesEnabled = true;
    public int cubesStyle = 0;              // indeks w CubeStyles.IDS (0 = meteoryt)
    public int cubesCount = 3;              // 1..3
    public int cubesMode = 0;               // 0 orbita, 1 losowe latanie
    public int cubesColor = 0xFF3DA5FF;
    public float cubesSize = 4f;            // połowa krawędzi kostki, w setnych bloku
    public float cubesSpeed = 1f;
    public float cubesTrail = 0.35f;        // długość życia szlaku w sekundach
    public boolean cubes3D = true;          // false = płaskie kwadraty (lżejsze)
    public boolean cubesSparks = true;      // iskry i poświata

    // ---- Kosmetyki (tylko na naszej postaci) ----
    /** Ustawienia jednego elementu. size 1 = 100%, offsetY w górę, offsetZ w tył, angle w stopniach. */
    public static class Cosmetic {
        public float size = 1f, offsetY = 0f, offsetZ = 0f, angle = 0f, alpha = 1f, speed = 1f, strength = 1f;
        public int color1 = 0xFFFFFFFF, color2 = 0xFFCFE6FF;

        public Cosmetic() {}
        public Cosmetic(int color1, int color2) {
            this.color1 = color1;
            this.color2 = color2;
        }
    }

    public boolean cosmeticsEnabled = true;
    public int wingStyle = 0;               // 0 brak, 1 anioł, 2 demon
    public Cosmetic angelWings = new Cosmetic(0xFFFFFFFF, 0xFFCFE6FF);
    public Cosmetic demonWings = new Cosmetic(0xFF8E1420, 0xFF1C1014);
    public boolean haloEnabled = false;
    public Cosmetic halo = new Cosmetic(0xFFFFD84A, 0xFFFFF3B0);
    public boolean wingsHideElytra = true;
    /** Pozostałe elementy (poza skrzydłami anioła, demona i aureolą, które mają własne pola). */
    public java.util.Map<String, Cosmetic> cosItems = new java.util.LinkedHashMap<>();
    public List<String> cosWorn = new ArrayList<>();

    public Cosmetic item(String key) {
        return switch (key) {
            case "angel" -> angelWings;
            case "demon" -> demonWings;
            case "halo" -> halo;
            default -> cosItems.computeIfAbsent(key, k -> pl.pvphud.cosmetic.Catalog.get(k).defaults());
        };
    }

    public void setItem(String key, Cosmetic c) {
        switch (key) {
            case "angel" -> angelWings = c;
            case "demon" -> demonWings = c;
            case "halo" -> halo = c;
            default -> cosItems.put(key, c);
        }
    }

    /** Ustawienia wybranych skrzydeł albo null, gdy nie ma żadnych. */
    public Cosmetic wings() {
        return wingStyle >= 1 && wingStyle <= pl.pvphud.cosmetic.Catalog.WINGS.length
                ? item(pl.pvphud.cosmetic.Catalog.WINGS[wingStyle - 1]) : null;
    }

    // ---- Hitboxy ----
    public boolean hitboxEnabled = false;
    public int hitboxColor = 0xFFFFFFFF;
    public float hitboxThickness = 2f;
    public float hitboxRange = 48f;
    public boolean hitboxLookEnabled = true;
    public int hitboxLookColor = 0xFFFF4D4D;

    // ---- Ostrzeżenia ----
    public boolean lowHpEnabled = true;
    public float lowHpHearts = 3f;              // poniżej tylu serc (1 serce = 2 HP)
    public int lowHpColor = 0xFFFF0000;
    public float lowHpOpacity = 0.5f;
    public float lowHpSize = 0.14f;             // szerokość czerwonych brzegów (ułamek ekranu)
    public boolean lowHpPulse = true;
    public boolean armorWarnEnabled = true;
    public float armorWarnPercent = 15f;        // ostrzeż, gdy zostało tyle % wytrzymałości
    public boolean armorWarnSound = true;
    public float armorWarnVolume = 0.6f;

    // ---- Efekty trafień ----
    public boolean hitColorEnabled = false;
    public int hitColor = 0xFFFF0000;
    public float hitOpacity = 0.7f;
    public boolean hitColorArmorEnabled = true;
    public boolean attackFxEnabled = true;
    public int attackFxStyle = 0;               // 0 gwiazdki, 1 iskry, 2 konfetti, 3 fale, 4 błysk panelu, 5 mix
    public int attackFxCount = 8;
    public boolean attackFxRainbow = true;
    public int attackFxColor = 0xFFFFD166;
    public boolean killFxEnabled = true;
    public String killFx = "crystals";          // id wybranego kill efektu (patrz KillEffects)

    // ---- Własny celownik (siatka 15x15 pikseli ARGB) ----
    public static final int CROSS_N = 15;
    public boolean crossEnabled = false;
    public boolean crossHideVanilla = true;
    public float crossScale = 1.5f;
    public float crossOpacity = 1f;
    public int crossBrush = 0xFFFFFFFF;
    public int[] crossPixels = defaultCross();

    // ---- Itemy w rękach (1. osoba) ----
    public java.util.Map<String, HandCfg> poses = new java.util.LinkedHashMap<>();

    public HandCfg pose(String cat) {
        if (poses == null) poses = new java.util.LinkedHashMap<>();
        return poses.computeIfAbsent(cat, k -> new HandCfg());
    }

    // ---- Koordynaty i kompas ----
    public Elem coordsHud = new Elem(0.44f, 0.02f, false).withBg();
    public boolean compass8 = true;            // true: N NE E SE..., false: N E S W
    public boolean coordsShowOther = true;     // kolumna z drugim wymiarem (Overworld <-> Nether)

    // ---- Ping i CPS ----
    public Elem pingHud = new Elem(0.012f, 0.012f, false).withBg();
    public boolean pingShow = true;
    public boolean cpsShow = true;
    public boolean cpsRight = true;            // pokaż też CPS prawego przycisku

    // ---- Keystrokes ----
    public Elem keysHud = new Elem(0.86f, 0.52f, false).withBg();
    public boolean keysShowMouse = true;
    public boolean keysShowSpace = true;

    // ---- Cooldowny itemów ----
    public Elem cooldownHud = new Elem(0.012f, 0.80f, true).withBg();
    public int cooldownMax = 5;
    public boolean cooldownCmd = true;         // pokaż custom model data

    // ---- Combo i dystans ----
    public Elem comboHud = new Elem(0.43f, 0.76f, false).withBg();
    public boolean comboShowDist = true;
    public boolean comboShowCombo = true;
    public float comboTimeout = 2.5f;          // sekundy bez trafienia = reset combo
    public float distShowTime = 5f;            // jak długo pokazywać dystans

    // ---- Licznik itemów ----
    public Elem counterHud = new Elem(0.86f, 0.80f, false).withBg();
    public List<String> counterItems = new ArrayList<>(List.of(
            "minecraft:ender_pearl", "minecraft:golden_apple", "minecraft:totem_of_undying"));

    // ---- Animacje menu ----
    public boolean animEnabled = true;
    public int animMs = 250;

    // ---- Wygląd menu ----
    public int menuColor = 0xFF0E1018;
    public float menuOpacity = 0.9f;
    public int menuRadius = 14;
    public int accent = 0xFF9B7BFF;

    public static final String[] ELEM_KEYS = {
            "effects", "armor", "items", "coords", "ping", "keys", "cooldowns", "combo", "counter"};

    /** Element HUD po kluczu (null dla panelu celu, który ma własne pola). */
    public Elem elem(String key) {
        return switch (key) {
            case "effects" -> effectsHud;
            case "armor" -> armorHud;
            case "items" -> itemHud;
            case "coords" -> coordsHud;
            case "ping" -> pingHud;
            case "keys" -> keysHud;
            case "cooldowns" -> cooldownHud;
            case "combo" -> comboHud;
            case "counter" -> counterHud;
            default -> null;
        };
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("pvphud.json");
    }

    public static int[] defaultCross() {
        int[] a = new int[CROSS_N * CROSS_N];
        int c = CROSS_N / 2;
        for (int i = 2; i <= 5; i++) {
            a[c * CROSS_N + (c - i)] = 0xFFFFFFFF;
            a[c * CROSS_N + (c + i)] = 0xFFFFFFFF;
            a[(c - i) * CROSS_N + c] = 0xFFFFFFFF;
            a[(c + i) * CROSS_N + c] = 0xFFFFFFFF;
        }
        a[c * CROSS_N + c] = 0xFFFFFFFF;
        return a;
    }

    public static String toJson(ModConfig c) {
        return GSON.toJson(c);
    }

    /** Wczytuje config z JSON-a (profil / schowek). Zwraca null, gdy to nie jest poprawny profil. */
    public static ModConfig fromJson(String json) {
        try {
            ModConfig c = GSON.fromJson(json, ModConfig.class);
            if (c == null) return null;
            if (c.crossPixels == null || c.crossPixels.length != CROSS_N * CROSS_N) c.crossPixels = defaultCross();
            if (c.poses == null) c.poses = new java.util.LinkedHashMap<>();
            if (c.counterItems == null) c.counterItems = new ArrayList<>();
            if (c.angelWings == null) c.angelWings = new Cosmetic(0xFFFFFFFF, 0xFFCFE6FF);
            if (c.demonWings == null) c.demonWings = new Cosmetic(0xFF8E1420, 0xFF1C1014);
            if (c.halo == null) c.halo = new Cosmetic(0xFFFFD84A, 0xFFFFF3B0);
            if (c.cosItems == null) c.cosItems = new java.util.LinkedHashMap<>();
            if (c.cosWorn == null) c.cosWorn = new ArrayList<>();
            migrate(c);
            return c;
        } catch (Exception e) {
            return null;
        }
    }

    public static Path profilesDir() {
        Path d = dir().resolve("profiles");
        try {
            Files.createDirectories(d);
        } catch (IOException ignored) {
        }
        return d;
    }

    public static Path dir() {
        Path d = FabricLoader.getInstance().getConfigDir().resolve("pvphud");
        try {
            Files.createDirectories(d);
        } catch (IOException ignored) {
        }
        return d;
    }

    /** Dostosowuje ustawienia ze starszych wersji moda. */
    private static void migrate(ModConfig c) {
        if (c.cfgVersion < 2) {   // cooldowny i combo dostały przełącznik tła; zaczynamy od włączonego
            c.cooldownHud.bg = true;
            c.comboHud.bg = true;
        }
        if (c.cfgVersion < 3) {   // nowy wygląd menu i paneli (ciemne szkło + fiolet)
            c.accent = 0xFF9B7BFF;
            c.menuColor = 0xFF0E1018;
            c.menuOpacity = 0.9f;
            c.menuRadius = 14;
            c.targetBg = 0xE60E1018;
            c.targetBorder = 0x24FFFFFF;
            c.targetText = 0xFFFFFFFF;
            c.targetRadius = 8;
        }
        c.cfgVersion = 3;
    }

    public static void load() {
        try {
            if (Files.exists(path())) {
                ModConfig c = GSON.fromJson(Files.readString(path()), ModConfig.class);
                if (c != null) I = c;
            }
        } catch (Exception e) {
            System.err.println("[pvphud] nie udało się wczytać configu: " + e);
        }
        migrate(I);
        Profiles.init();
        save();
    }

    /** Zapisuje ustawienia i od razu aktualizuje wczytany profil. */
    public static void save() {
        if (ServerProfiles.overridden()) {   // na serwerze z profilem nie ruszamy zwykłego configu
            Profiles.write(ServerProfiles.profile(), I);
            return;
        }
        try {
            Files.writeString(path(), GSON.toJson(I));
        } catch (IOException e) {
            System.err.println("[pvphud] nie udało się zapisać configu: " + e);
        }
        Profiles.write(Profiles.active(), I);
    }
}
