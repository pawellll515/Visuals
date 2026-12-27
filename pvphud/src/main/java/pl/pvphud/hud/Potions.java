package pl.pvphud.hud;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.potion.Potion;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** Kategorie mikstur bez poziomów i czasów: "strong_strength" i "long_strength" to obie "strength". */
public final class Potions {
    private Potions() {}

    public static boolean isPotionItem(Item i) {
        return i == Items.POTION || i == Items.SPLASH_POTION || i == Items.LINGERING_POTION;
    }

    private static String strip(String path) {
        if (path.startsWith("long_")) return path.substring(5);
        if (path.startsWith("strong_")) return path.substring(7);
        return path;
    }

    /** Kategoria mikstury w stacku ("strength", "swiftness", "water"...) albo null. */
    public static String category(ItemStack s) {
        PotionContentsComponent pc = s.get(DataComponentTypes.POTION_CONTENTS);
        if (pc == null) return null;
        Optional<RegistryEntry<Potion>> po = pc.potion();
        if (po.isEmpty()) return null;
        Optional<net.minecraft.registry.RegistryKey<Potion>> key = po.get().getKey();
        return key.map(k -> strip(k.getValue().getPath())).orElse(null);
    }

    /** Wszystkie kategorie: id -> nazwa do wyświetlenia. */
    public static Map<String, String> categories() {
        Map<String, String> m = new LinkedHashMap<>();
        for (Identifier id : Registries.POTION.getIds()) {
            String cat = strip(id.getPath());
            if (m.containsKey(cat)) continue;
            Potion p = Registries.POTION.get(id);
            String name = null;
            if (p != null && !p.getEffects().isEmpty()) {
                name = p.getEffects().get(0).getEffectType().value().getName().getString();
            }
            if (name == null) {
                String t = cat.replace('_', ' ');
                name = Character.toUpperCase(t.charAt(0)) + t.substring(1).toLowerCase(Locale.ROOT);
            }
            m.put(cat, name);
        }
        return m;
    }

    public static ItemStack stackFor(Item item, String cat) {
        if (cat == null) return new ItemStack(item);
        Optional<? extends RegistryEntry<Potion>> e = Registries.POTION.getEntry(Identifier.ofVanilla(cat));
        if (e.isEmpty()) return new ItemStack(item);
        return PotionContentsComponent.createStack(item, e.get());
    }

    public static List<String> entriesFor(List<String> all, String itemId) {
        List<String> out = new ArrayList<>();
        for (String e : all) if (e.equals(itemId) || e.startsWith(itemId + "|")) out.add(e);
        return out;
    }
}
