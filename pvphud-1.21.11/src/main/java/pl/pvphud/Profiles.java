package pl.pvphud;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Profile ustawień. Zawsze jeden profil jest "aktywny" i każdy zapis configu trafia też do niego,
 * więc zmiana czegokolwiek od razu zmienia wczytany profil.
 */
public final class Profiles {
    private Profiles() {}

    public static final String DEFAULT = "domyślny";

    private static String active;

    private static Path file(String name) {
        return ModConfig.profilesDir().resolve(name + ".json");
    }

    private static Path activeFile() {
        return ModConfig.dir().resolve("active.txt");
    }

    public static boolean exists(String name) {
        return name != null && Files.exists(file(name));
    }

    /** Profil, do którego idą zmiany (na serwerze z przypiętym profilem: ten serwerowy). */
    public static String current() {
        return ServerProfiles.overridden() ? ServerProfiles.profile() : active;
    }

    public static String active() {
        return active;
    }

    /** Po wczytaniu configu przy starcie gry. */
    static void init() {
        try {
            if (Files.exists(activeFile())) active = Files.readString(activeFile(), StandardCharsets.UTF_8).trim();
        } catch (IOException ignored) {
        }
        if (active == null || active.isEmpty() || !exists(active)) {
            // nie nadpisujemy profilu, który użytkownik mógł już mieć pod tą nazwą
            setActive(active != null && !active.isEmpty() ? active : freeName(DEFAULT));
        }
    }

    private static void setActive(String name) {
        active = name;
        try {
            Files.writeString(activeFile(), name, StandardCharsets.UTF_8);
        } catch (IOException e) {
            System.err.println("[pvphud] nie udało się zapisać nazwy profilu: " + e);
        }
    }

    static void write(String name, ModConfig cfg) {
        if (name == null || name.isEmpty()) return;
        try {
            Files.writeString(file(name), ModConfig.toJson(cfg), StandardCharsets.UTF_8);
        } catch (IOException e) {
            System.err.println("[pvphud] nie udało się zapisać profilu: " + e);
        }
    }

    public static ModConfig read(String name) {
        try {
            return exists(name) ? ModConfig.fromJson(Files.readString(file(name), StandardCharsets.UTF_8)) : null;
        } catch (IOException e) {
            return null;
        }
    }

    public static List<String> list() {
        List<String> out = new ArrayList<>();
        try (Stream<Path> st = Files.list(ModConfig.profilesDir())) {
            st.map(p -> p.getFileName().toString())
                    .filter(n -> n.endsWith(".json"))
                    .map(n -> n.substring(0, n.length() - 5))
                    .forEach(out::add);
        } catch (IOException ignored) {
        }
        out.sort(String.CASE_INSENSITIVE_ORDER);
        return out;
    }

    public static String clean(String raw) {
        String s = raw.replaceAll("[^\\p{L}\\p{N} _-]", "").trim();
        if (s.length() > 32) s = s.substring(0, 32).trim();
        return s.isEmpty() ? "Profil" : s;
    }

    public static String freeName(String raw) {
        String base = clean(raw), name = base;
        int i = 2;
        while (exists(name)) name = base + " " + i++;
        return name;
    }

    /** Przełącza na istniejący profil. */
    public static boolean use(String name) {
        ModConfig c = read(name);
        if (c == null) return false;
        ModConfig.save();   // bieżące zmiany zostają w dotychczasowym profilu
        ModConfig.I = c;
        if (ServerProfiles.overridden()) ServerProfiles.switchTo(name);
        else setActive(name);
        ModConfig.save();
        return true;
    }

    /** Nowy profil z bieżącymi ustawieniami; od razu staje się aktywny. */
    public static String create(String raw) {
        ModConfig.save();
        String name = freeName(raw);
        write(name, ModConfig.I);
        use(name);
        return name;
    }

    public static boolean rename(String from, String raw) {
        if (!exists(from) || clean(raw).equals(from)) return false;
        ModConfig.save();
        String to = freeName(raw);
        try {
            Files.move(file(from), file(to));
        } catch (IOException e) {
            return false;
        }
        if (from.equals(active)) setActive(to);
        ServerProfiles.renamed(from, to);
        ModConfig.save();
        return true;
    }

    public static boolean delete(String name) {
        List<String> all = list();
        if (all.size() <= 1 || !all.contains(name)) return false;    // zawsze zostaje przynajmniej jeden
        if (name.equals(current())) {
            all.remove(name);
            if (!use(all.get(0))) return false;
        }
        try {
            Files.deleteIfExists(file(name));
        } catch (IOException e) {
            return false;
        }
        ServerProfiles.removed(name);
        if (name.equals(active)) {      // zwykły profil skasowany podczas gry na serwerze
            List<String> left = list();
            if (!left.isEmpty()) setActive(left.get(0));
        }
        return true;
    }

    /** Import z JSON-a (np. ze schowka). Zwraca nazwę nowego profilu albo null. */
    public static String importJson(String json, String raw) {
        ModConfig c = json != null && json.trim().startsWith("{") ? ModConfig.fromJson(json) : null;
        if (c == null) return null;
        String name = freeName(raw);
        write(name, c);
        return name;
    }
}
