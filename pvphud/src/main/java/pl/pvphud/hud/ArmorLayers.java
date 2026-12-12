package pl.pvphud.hud;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.util.Identifier;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Warstwa renderowania zbroi ("armor cutout") nie obsługuje nakładki obrażeń. Dla rannego bytu podmieniamy
 * ją na warstwę "entity cutout" z tą samą teksturą (tekstura jest wyciągana refleksją, więc bez nazw pól).
 */
public final class ArmorLayers {
    private ArmorLayers() {}

    private static final Map<RenderLayer, RenderLayer> CACHE = new HashMap<>();
    private static final Map<RenderLayer, Boolean> ARMOR_KIND_CACHE = new IdentityHashMap<>();
    private static boolean logged;

    /** Sprawdza typ warstwy raz dla jej instancji, bez tworzenia String przy każdej klatce. */
    public static boolean isArmorLayer(RenderLayer layer) {
        Boolean cached = ARMOR_KIND_CACHE.get(layer);
        if (cached != null) return cached;
        String name = String.valueOf(layer);
        boolean result = name.contains("armor_cutout") || name.contains("armor_translucent");
        if (ARMOR_KIND_CACHE.size() >= 512) ARMOR_KIND_CACHE.clear();
        ARMOR_KIND_CACHE.put(layer, result);
        return result;
    }

    public static RenderLayer map(RenderLayer layer) {
        RenderLayer r = CACHE.get(layer);
        if (r == null) {
            r = compute(layer);
            if (CACHE.size() < 512) CACHE.put(layer, r);
        }
        if (r != layer && !logged) {
            logged = true;
            System.out.println("[PvpHUD] 3/3 zbroja: podmieniono warstwe na wariant z nakladka obrazen");
        }
        return r;
    }

    private static RenderLayer compute(RenderLayer layer) {
        try {
            if (!isArmorLayer(layer) || !String.valueOf(layer).contains("armor_cutout_no_cull")) return layer;
            String low = String.valueOf(layer).toLowerCase();
            if (low.contains("elytra") || low.contains("cape") || low.contains("wings")) return layer;   // peleryny / elytry bez zmian
            Identifier id = find(layer, 0, new IdentityHashMap<>());
            if (id != null) {
                String path = id.getPath().toLowerCase();
                if (path.contains("elytra") || path.contains("cape") || path.contains("wings")) return layer;
            }
            if (id == null) {
                System.out.println("[PvpHUD] zbroja: nie znaleziono tekstury w warstwie");
                return layer;
            }
            return RenderLayer.getEntityCutoutNoCull(id);
        } catch (Throwable t) {
            System.out.println("[PvpHUD] zbroja: blad podmiany warstwy: " + t);
            return layer;
        }
    }

    private static Identifier find(Object o, int depth, Map<Object, Boolean> seen) throws Exception {
        if (o == null) return null;
        if (o instanceof Identifier id) return id;
        if (o instanceof Optional<?> opt) return opt.isPresent() ? find(opt.get(), depth, seen) : null;
        if (depth > 6 || o instanceof String || o instanceof Number || o instanceof Boolean) return null;
        if (seen.put(o, Boolean.TRUE) != null) return null;
        for (Class<?> c = o.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            if (!c.getName().startsWith("net.minecraft")) continue;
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
