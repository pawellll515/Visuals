package pl.pvphud.cosmetic;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import pl.pvphud.ModConfig;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Gotowe zestawy i trzy własne (zapisywane w osobnym pliku, wspólne dla wszystkich profili). */
public final class Outfits {
    private Outfits() {}

    public static class Outfit {
        public List<String> worn = new ArrayList<>();
        public Map<String, ModConfig.Cosmetic> items = new LinkedHashMap<>();
    }

    public record Preset(String name, String[] keys, int[][] colors) {}

    /** colors: {kolor1, kolor2} dla kolejnych elementów albo null = domyślne. */
    public static final Preset[] PRESETS = {
            new Preset("Anioł", new String[]{"angel", "halo", "trail"},
                    new int[][]{null, null, {0xFFFFFFFF, 0xFFFFF3B0}}),
            new Preset("Demon", new String[]{"demon", "horns", "tail"}, new int[][]{null, null, null}),
            new Preset("Król", new String[]{"crown", "cape", "trail"},
                    new int[][]{null, null, {0xFFFFD84A, 0xFFFF8A2A}}),
            new Preset("Smok", new String[]{"dragon", "horns", "tail"},
                    new int[][]{null, {0xFF14281C, 0xFF9BE07A}, {0xFF2F7A4A, 0xFF9BE07A}}),
            new Preset("Wróżka", new String[]{"fairy", "pet", "trail"},
                    new int[][]{null, null, {0xFFFF9BE0, 0xFFBDF4FF}}),
            new Preset("Kotek", new String[]{"ears", "tail"},
                    new int[][]{null, {0xFF2A2630, 0xFFFFFFFF}}),
    };

    public static final int OWN = 3;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Outfit[] own;

    private static Path file() {
        return ModConfig.dir().resolve("cosmetic_sets.json");
    }

    public static Outfit own(int i) {
        if (own == null) {
            own = new Outfit[OWN];
            try {
                if (Files.exists(file())) {
                    Outfit[] read = GSON.fromJson(Files.readString(file(), StandardCharsets.UTF_8), Outfit[].class);
                    if (read != null) System.arraycopy(read, 0, own, 0, Math.min(OWN, read.length));
                }
            } catch (Exception e) {
                System.err.println("[pvphud] nie udało się wczytać zestawów: " + e);
            }
        }
        return own[i];
    }

    public static void save(int slot) {
        own(slot);
        Outfit o = new Outfit();
        for (Catalog.Item it : Catalog.ALL) {
            if (!Catalog.worn(ModConfig.I, it.key())) continue;
            o.worn.add(it.key());
            o.items.put(it.key(), copy(ModConfig.I.item(it.key())));
        }
        own[slot] = o;
        try {
            Files.writeString(file(), GSON.toJson(own), StandardCharsets.UTF_8);
        } catch (Exception e) {
            System.err.println("[pvphud] nie udało się zapisać zestawów: " + e);
        }
    }

    private static ModConfig.Cosmetic copy(ModConfig.Cosmetic c) {
        return GSON.fromJson(GSON.toJson(c), ModConfig.Cosmetic.class);
    }

    private static void clear() {
        for (Catalog.Item it : Catalog.ALL) Catalog.wear(ModConfig.I, it.key(), false);
    }

    public static void apply(Preset p) {
        clear();
        for (int i = 0; i < p.keys().length; i++) {
            ModConfig.Cosmetic c = ModConfig.I.item(p.keys()[i]);
            Catalog.Item def = Catalog.get(p.keys()[i]);
            int[] col = p.colors()[i];
            c.color1 = col == null ? def.color1() : col[0];
            c.color2 = col == null ? def.color2() : col[1];
            Catalog.wear(ModConfig.I, p.keys()[i], true);
        }
    }

    public static void apply(Outfit o) {
        if (o == null || o.worn == null) return;
        clear();
        for (String key : o.worn) {
            ModConfig.Cosmetic saved = o.items == null ? null : o.items.get(key);
            if (saved != null) ModConfig.I.setItem(key, copy(saved));
            Catalog.wear(ModConfig.I, key, true);
        }
    }

    public static void unwearAll() {
        clear();
    }
}
