package pl.pvphud.hud;

import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.CustomModelDataComponent;
import net.minecraft.component.type.UseCooldownComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Cooldowny itemów z twojego ekwipunku. Gra podaje tylko ułamek pozostałego czasu, więc całkowity czas bierzemy
 * z komponentu use_cooldown (jeśli item go ma), a w przeciwnym razie szacujemy z tempa spadku paska.
 */
public final class Cooldowns {
    private Cooldowns() {}

    public static final class Entry {
        public ItemStack stack;
        public String name;
        public String sub;       // pod nazwą: nazwa itemu i custom model data
        public float progress;   // 1 = dopiero się zaczął, 0 = koniec
        public long remainingMs;
        public boolean known;    // false = jeszcze szacujemy czas
        long totalMs = -1;       // całkowity czas cooldownu (-1 = nieznany)

        // --- zapamiętane teksty i szerokości (liczone tylko gdy się zmienią)
        private int timeKey = Integer.MIN_VALUE;
        private String timeStr;
        private int nameW = -1;
        private String subTrim;

        /** "12.3 s" / "..." - nowy tekst powstaje tylko, gdy zmieni się dziesiąta część sekundy. */
        public String timeText() {
            if (!known) return "...";
            int key = (int) Math.round(remainingMs / 100.0);
            if (key != timeKey || timeStr == null) {
                timeKey = key;
                timeStr = (key / 10) + "." + (key % 10) + " s";
            }
            return timeStr;
        }

        public int nameWidth(net.minecraft.client.font.TextRenderer tr) {
            if (nameW < 0) nameW = tr.getWidth(name);
            return nameW;
        }

        public String subTrimmed(net.minecraft.client.font.TextRenderer tr, int maxW) {
            if (subTrim == null) subTrim = tr.trimToWidth(sub, maxW);
            return subTrim;
        }
    }

    private static final class State {
        long t0;
        float p0;
        long totalMs = -1;
    }

    private static final Map<String, State> STATE = new HashMap<>();

    /** Ostatnio użyty item z każdej grupy cooldownu (kopia), żeby pokazać nazwę RZUCONEGO przedmiotu. */
    private static final Map<String, ItemStack> USED = new HashMap<>();

    /** Gra liczy cooldown per grupa (domyślnie id itemu), więc dwie perły z różnymi nazwami mają jeden cooldown. */
    private static String groupKey(ItemStack s) {
        UseCooldownComponent uc = s.get(DataComponentTypes.USE_COOLDOWN);
        if (uc != null && uc.cooldownGroup().isPresent()) return uc.cooldownGroup().get().toString();
        return Registries.ITEM.getId(s.getItem()).toString();
    }

    /** Wołane przy użyciu itemu (prawy klik), zanim ruszy cooldown. */
    public static void noteUse(PlayerEntity p, net.minecraft.util.Hand hand) {
        ItemStack s = p.getStackInHand(hand);
        if (s.isEmpty() || p.getItemCooldownManager().isCoolingDown(s)) return;
        USED.put(groupKey(s), s.copy());
    }

    /** Wpisy zbudowane w ostatnim ticku (itemy, nazwy, czasy całkowite). Postęp odświeża frame() w każdej klatce. */
    private static List<Entry> entries = new ArrayList<>();
    private static final List<Entry> VISIBLE = new ArrayList<>();

    /**
     * Raz na tick: sprawdza ekwipunek i buduje listę aktywnych cooldownów (nazwy, opisy, czas całkowity).
     * Wcześniej robiło to każde narysowanie HUD-u: skan 36 slotów, tworzenie napisów i list w każdej klatce.
     */
    public static void tick(MinecraftClient mc) {
        entries = collect(mc);
    }

    /** Co klatkę: tylko aktualny postęp (płynny dzięki tickDelta) i tekst czasu, gdy zmieni się dziesiąta sekundy. */
    public static List<Entry> frame(MinecraftClient mc) {
        VISIBLE.clear();
        PlayerEntity me = mc.player;
        if (me == null || entries.isEmpty()) return VISIBLE;
        var cdm = me.getItemCooldownManager();
        float td = mc.getRenderTickCounter().getTickProgress(false);
        for (Entry e : entries) {
            float p = cdm.getCooldownProgress(e.stack, td);
            if (p <= 0f) continue;   // cooldown właśnie się skończył (lista odświeży się w następnym ticku)
            e.progress = p;
            e.known = e.totalMs > 0;
            e.remainingMs = e.known ? (long) (p * e.totalMs) : 0;
            VISIBLE.add(e);
        }
        return VISIBLE;
    }

    private static List<Entry> collect(MinecraftClient mc) {
        List<Entry> out = new ArrayList<>();
        PlayerEntity me = mc.player;
        if (me == null) return out;
        var cdm = me.getItemCooldownManager();
        float td = 0f;
        long now = System.currentTimeMillis();
        Set<String> seen = new HashSet<>();
        PlayerInventory inv = me.getInventory();

        // najpierw itemy, które rzuciłeś (nazwa z nich), potem reszta ekwipunku
        List<ItemStack> cands = new ArrayList<>(USED.values());
        for (int i = 0; i < inv.size(); i++) {
            if (i >= 36 && i <= 39) continue; // pancerz
            cands.add(inv.getStack(i));
        }

        for (ItemStack s : cands) {
            if (s.isEmpty() || !cdm.isCoolingDown(s)) continue;
            String key = groupKey(s);
            if (!seen.add(key)) continue;

            String itemName = s.getItem().getName().getString();
            String name = s.getName().getString();

            float p = cdm.getCooldownProgress(s, td);
            State st = STATE.computeIfAbsent(key, k -> new State());
            if (st.t0 == 0) {
                st.t0 = now;
                st.p0 = p;
            }
            UseCooldownComponent uc = s.get(DataComponentTypes.USE_COOLDOWN);
            long total = -1;
            if (uc != null) {
                total = (long) (uc.seconds() * 1000f);
            } else if (st.p0 - p > 0.04f) {
                total = (long) ((now - st.t0) / (st.p0 - p));
            }

            Entry e = new Entry();
            e.stack = s;
            e.name = name;
            e.progress = p;
            e.totalMs = total;
            e.known = total > 0;
            e.remainingMs = e.known ? (long) (p * total) : 0;

            String cmd = null;
            CustomModelDataComponent cmdc = s.get(DataComponentTypes.CUSTOM_MODEL_DATA);
            if (cmdc != null) {
                if (!cmdc.floats().isEmpty()) cmd = String.valueOf(cmdc.floats().get(0).intValue());
                else if (!cmdc.strings().isEmpty()) cmd = cmdc.strings().get(0);
            }
            if (cmd != null) e.sub = itemName + " · " + cmd;
            else e.sub = name.equals(itemName) ? "" : itemName;
            out.add(e);
        }
        STATE.keySet().retainAll(seen);
        USED.keySet().removeIf(k -> !seen.contains(k) && !STATE.containsKey(k) && !stillCooling(me, k));
        return out;
    }

    private static boolean stillCooling(PlayerEntity me, String key) {
        ItemStack s = USED.get(key);
        return s != null && me.getItemCooldownManager().isCoolingDown(s);
    }

    /** Przykładowe wpisy do edytora HUD. */
    private static List<Entry> sampleCache;

    public static List<Entry> sample() {
        if (sampleCache != null) return sampleCache;   // stałe dane przykładowe: edytor nie tworzy ich w każdej klatce
        List<Entry> l = new ArrayList<>();
        l.add(sample(Items.ENDER_PEARL, "Perła Endu", "Ender Pearl · 1042", 0.62f, 12300));
        l.add(sample(Items.GOLDEN_APPLE, "Golden Apple", "", 0.28f, 4700));
        l.add(sample(Items.MACE, "Mace", "", 0.08f, 800));
        sampleCache = l;
        return l;
    }

    private static Entry sample(net.minecraft.item.Item item, String name, String sub, float p, long ms) {
        Entry e = new Entry();
        e.stack = new ItemStack(item);
        e.name = name;
        e.sub = sub;
        e.progress = p;
        e.remainingMs = ms;
        e.known = true;
        return e;
    }
}
