package pl.pvphud.cosmetic;

import pl.pvphud.ModConfig;

import java.util.ArrayList;
import java.util.List;

/** Lista wszystkich kosmetyków z domyślnymi kolorami. */
public final class Catalog {
    private Catalog() {}

    public static final String[] CATEGORIES = {"Skrzydła", "Głowa", "Plecy", "Dodatki"};

    /** label1/label2: podpisy kolorów w edytorze. */
    public record Item(String key, String name, int cat, int color1, int color2, String label1, String label2, float alpha) {
        public ModConfig.Cosmetic defaults() {
            ModConfig.Cosmetic c = new ModConfig.Cosmetic(color1, color2);
            c.alpha = alpha;
            return c;
        }
    }

    /** Kolejność skrzydeł = wartość wingStyle - 1 (zapisywana w configu, nie przestawiać). */
    public static final String[] WINGS = {"angel", "demon", "dragon", "butterfly", "fairy", "mech", "fire", "gears", "ice", "electric",
            "lava", "bone", "phoenix", "crystal", "cosmic", "neon", "shadow", "pixel"};

    public static final List<Item> ALL = List.of(
            // anioł, demon, cienie
            new Item("angel", "Anioł", 0, 0xFFFFFFFF, 0xFFCFE6FF, "Kolor piór", "Kolor końcówek", 1f),
            new Item("demon", "Demon", 0, 0xFF8E1420, 0xFF1C1014, "Kolor błony", "Kolor kości", 1f),
            new Item("shadow", "Cienie", 0, 0xFF120E18, 0xFF8A3CFF, "Kolor dymu", "Kolor poświaty", 0.9f),

            // ogniste
            new Item("fire", "Ogniste", 0, 0xFFFFD84A, 0xFFE0303F, "Kolor środka", "Kolor końcówek", 1f),
            new Item("phoenix", "Feniks", 0, 0xFFFFC22E, 0xFFE0283A, "Kolor środka", "Kolor końcówek", 1f),
            new Item("lava", "Ognisty smok", 0, 0xFFB01C14, 0xFFFF8A1A, "Kolor smoka", "Kolor lawy", 1f),

            // smoki (ognisty smok wyżej)
            new Item("ice", "Lodowy smok", 0, 0xFFA8E4FF, 0xFF2F6FD6, "Kolor jasny (lód)", "Kolor niebieski", 1f),
            new Item("electric", "Elektryczny smok", 0, 0xFF7A2BC4, 0xFFD9A8FF, "Kolor smoka", "Kolor błyskawic", 1f),
            new Item("dragon", "Smok", 0, 0xFF2F7A4A, 0xFF14281C, "Kolor błony", "Kolor kości", 1f),
            new Item("bone", "Kościany smok", 0, 0xFFE6DCC0, 0xFF52F57A, "Kolor kości", "Kolor ognia", 1f),

            // magiczne
            new Item("butterfly", "Motyl", 0, 0xFF3DA5FF, 0xFF10142A, "Kolor środka", "Kolor obwódki", 1f),
            new Item("fairy", "Wróżka", 0, 0xFFBDF4FF, 0xFFFF9BE0, "Kolor przy plecach", "Kolor końcówek", 0.65f),
            new Item("crystal", "Kryształowe", 0, 0xFF7FE6FF, 0xFFD48CFF, "Kryształ 1", "Kryształ 2", 0.85f),
            new Item("cosmic", "Kosmiczne", 0, 0xFF1C1458, 0xFFB448F0, "Kolor kosmosu", "Kolor mgławicy", 0.85f),

            // mechaniczne i technologiczne
            new Item("mech", "Mechaniczne", 0, 0xFFB8C0CC, 0xFF38E0D0, "Kolor metalu", "Kolor światła", 1f),
            new Item("gears", "Zębate", 0, 0xFFC89B3C, 0xFF9A5530, "Kolor mosiądzu", "Kolor miedzi", 1f),
            new Item("neon", "Neonowe", 0, 0xFF20F0FF, 0xFFFF2FD0, "Neon 1", "Neon 2", 1f),
            new Item("pixel", "Pikselowe", 0, 0xFF3DA5FF, 0xFFFF5FA8, "Kolor 1", "Kolor 2", 1f),

            new Item("halo", "Aureola", 1, 0xFFFFD84A, 0xFFFFF3B0, "Kolor 1", "Kolor 2", 1f),
            new Item("crown", "Korona", 1, 0xFFFFC93A, 0xFFE0303F, "Kolor złota", "Kolor klejnotów", 1f),
            new Item("horns", "Rogi demona", 1, 0xFF2A1418, 0xFFE0303F, "Kolor nasady", "Kolor czubków", 1f),
            new Item("antlers", "Rogi jelenia", 1, 0xFF7A5230, 0xFFE8DCC8, "Kolor nasady", "Kolor czubków", 1f),
            new Item("ears", "Kocie uszy", 1, 0xFF2A2630, 0xFFFF9BC0, "Kolor futra", "Kolor środka", 1f),
            new Item("hat", "Kapelusz maga", 1, 0xFF3A2A8E, 0xFFFFD84A, "Kolor kapelusza", "Kolor ozdób", 1f),

            new Item("cape", "Peleryna", 2, 0xFFB0182A, 0xFF4A0A14, "Kolor góry", "Kolor dołu", 1f),
            new Item("katana", "Katana", 2, 0xFF1C1014, 0xFFE0303F, "Kolor pochwy", "Kolor rękojeści", 1f),
            new Item("jetpack", "Plecak odrzutowy", 2, 0xFF9AA4B4, 0xFFFF8A2A, "Kolor plecaka", "Kolor ognia", 1f),

            new Item("tail", "Ogon", 3, 0xFF8E1420, 0xFF1C1014, "Kolor ogona", "Kolor końcówki", 1f),
            new Item("pet", "Duszek", 3, 0xFFBDF4FF, 0xFF3DA5FF, "Kolor ciała", "Kolor skrzydełek", 1f),
            new Item("trail", "Ślad pod nogami", 3, 0xFF9B7BFF, 0xFF3DA5FF, "Kolor 1", "Kolor 2", 1f));

    public static Item get(String key) {
        for (Item i : ALL) if (i.key().equals(key)) return i;
        return ALL.get(0);
    }

    public static List<Item> category(int cat) {
        List<Item> out = new ArrayList<>();
        for (Item i : ALL) if (i.cat() == cat) out.add(i);
        return out;
    }

    static int wingIndex(String key) {
        for (int i = 0; i < WINGS.length; i++) if (WINGS[i].equals(key)) return i;
        return -1;
    }

    public static boolean worn(ModConfig c, String key) {
        int w = wingIndex(key);
        if (w >= 0) return c.wingStyle == w + 1;
        if (key.equals("halo")) return c.haloEnabled;
        return c.cosWorn.contains(key);
    }

    public static void wear(ModConfig c, String key, boolean on) {
        int w = wingIndex(key);
        if (w >= 0) {
            if (on) c.wingStyle = w + 1;               // naraz tylko jedne skrzydła
            else if (c.wingStyle == w + 1) c.wingStyle = 0;
        } else if (key.equals("halo")) {
            c.haloEnabled = on;
        } else {
            c.cosWorn.remove(key);
            if (on) c.cosWorn.add(key);
        }
        if (on) c.cosmeticsEnabled = true;
    }
}
