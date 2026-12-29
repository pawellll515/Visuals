package pl.pvphud.hud;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.util.Identifier;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Warstwa zbroi ("armor cutout") nie obsługuje nakładki obrażeń. Dla rannego bytu podmieniamy ją na
 * "entity cutout no cull" z tą samą teksturą. Tekstura jest wyciągana refleksją po typie (Identifier),
 * więc działa bez znajomości nazw pól.
 */
public final class ArmorLayers {
    private ArmorLayers() {}

    private static final Map<RenderLayer, RenderLayer> CACHE = new HashMap<>();
    private static final Map<RenderLayer, Boolean> ARMOR_KIND_CACHE = new IdentityHashMap<>();
    private static final Map<RenderLayer, Boolean> EXCLUDED_CACHE = new IdentityHashMap<>();
    private static int logs;

    /** Typ warstwy jest ustalany tylko raz dla danej instancji RenderLayer. */
    public static boolean isArmorLayer(RenderLayer layer) {
        Boolean cached = ARMOR_KIND_CACHE.get(layer);
        if (cached != null) return cached;
        String s = String.valueOf(layer);
        boolean result = s.contains("armor_cutout") || s.contains("armor_translucent");
        if (ARMOR_KIND_CACHE.size() >= 512) ARMOR_KIND_CACHE.clear();
        ARMOR_KIND_CACHE.put(layer, result);
        return result;
    }

    /** Peleryny, elytry i skrzydła nie są zbroją - mod nie może ich ruszać. */
    public static boolean isExcluded(RenderLayer layer) {
        Boolean cached = EXCLUDED_CACHE.get(layer);
        if (cached != null) return cached;
        String s = String.valueOf(layer).toLowerCase();
        boolean result = s.contains("elytra") || s.contains("cape") || s.contains("wings");
        if (EXCLUDED_CACHE.size() >= 512) EXCLUDED_CACHE.clear();
        EXCLUDED_CACHE.put(layer, result);
        return result;
    }

    /** Zwraca warstwę z nakładką obrażeń albo tę samą warstwę, jeśli nie udało się znaleźć tekstury. */
    public static RenderLayer map(RenderLayer layer) {
        RenderLayer r = CACHE.get(layer);
        if (r == null) {
            r = compute(layer);
            if (CACHE.size() < 512) CACHE.put(layer, r);
        }
        return r;
    }

    private static final Map<RenderLayer, RenderLayer> TRANS_CACHE = new IdentityHashMap<>();

    /** Przezroczysta wersja warstwy z tą samą teksturą (efekt rozpływania ciała) albo null, gdy nie ma tekstury. */
    public static RenderLayer translucent(RenderLayer layer) {
        RenderLayer r = TRANS_CACHE.get(layer);
        if (r == null) {
            try {
                Identifier id = find(layer, 0, new IdentityHashMap<>());
                r = id == null ? layer : RenderLayers.entityTranslucent(id);
            } catch (Throwable t) {
                r = layer;
            }
            if (TRANS_CACHE.size() < 512) TRANS_CACHE.put(layer, r);
        }
        return r == layer ? null : r;      // layer oznacza "nie udało się"
    }

    private static RenderLayer compute(RenderLayer layer) {
        try {
            Identifier id = find(layer, 0, new IdentityHashMap<>());
            if (id == null) {
                if (logs++ < 3) System.out.println("[PvpHUD] zbroja: nie znaleziono tekstury w warstwie, uzywam koloru");
                return layer;
            }
            if (logs++ < 3) System.out.println("[PvpHUD] zbroja: tekstura warstwy = " + id);
            return RenderLayers.entityCutoutNoCull(id);
        } catch (Throwable t) {
            if (logs++ < 3) System.out.println("[PvpHUD] zbroja: blad szukania tekstury: " + t);
            return layer;
        }
    }

    private static Identifier find(Object o, int depth, Map<Object, Boolean> seen) throws Exception {
        if (o == null) return null;
        // Tylko prawdziwa tekstura (np. textures/entity/equipment/.../diamond.png), nie np. nazwa potoku renderowania.
        if (o instanceof Identifier id) return id.getPath().startsWith("textures/") ? id : null;
        if (o instanceof Optional<?> opt) return opt.isPresent() ? find(opt.get(), depth, seen) : null;
        if (depth > 7 || o instanceof String || o instanceof Number || o instanceof Boolean || o instanceof Enum<?>) return null;
        if (seen.put(o, Boolean.TRUE) != null) return null;

        if (o instanceof Map<?, ?> map) {
            for (Object v : map.values()) {
                Identifier r = find(v, depth + 1, seen);
                if (r != null) return r;
            }
            return null;
        }
        if (o instanceof Iterable<?> it) {
            for (Object v : it) {
                Identifier r = find(v, depth + 1, seen);
                if (r != null) return r;
            }
            return null;
        }
        if (o.getClass().isArray()) {
            int n = Math.min(Array.getLength(o), 16);
            for (int i = 0; i < n; i++) {
                Identifier r = find(Array.get(o, i), depth + 1, seen);
                if (r != null) return r;
            }
            return null;
        }
        for (Class<?> c = o.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            String cn = c.getName();
            if (!cn.startsWith("net.minecraft") && !cn.startsWith("com.mojang")) continue;
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()) continue;
                f.setAccessible(true);
                Identifier r = find(f.get(o), depth + 1, seen);
                if (r != null) return r;
            }
        }
        return null;
    }
}
