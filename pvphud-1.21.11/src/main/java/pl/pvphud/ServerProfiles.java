package pl.pvphud;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ServerInfo;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Profil przypisany do serwera: po wejściu na serwer wczytuje się automatycznie, po wyjściu wraca Twój zwykły config.
 * Na czas gry na takim serwerze zmiany zapisują się w profilu serwera, a zwykły config zostaje bez zmian.
 */
public final class ServerProfiles {
    private ServerProfiles() {}

    private static final Gson GSON = new Gson();
    private static Map<String, String> map;
    private static String savedGlobal;
    private static boolean overridden;
    private static String profile;   // profil wczytany dla bieżącego serwera

    public static boolean overridden() {
        return overridden;
    }

    public static String profile() {
        return profile;
    }

    /** Zmiana profilu w menu, gdy gramy na serwerze z przypiętym profilem: przypinamy nowy. */
    static void switchTo(String name) {
        profile = name;
        bind(address(MinecraftClient.getInstance()), name);
    }

    static void renamed(String from, String to) {
        if (from.equals(profile)) profile = to;
        map().replaceAll((addr, n) -> n.equals(from) ? to : n);
        write();
    }

    static void removed(String name) {
        map().values().removeIf(name::equals);
        write();
    }

    private static Path file() {
        return ModConfig.dir().resolve("servers.json");
    }

    private static Map<String, String> map() {
        if (map == null) {
            try {
                if (Files.exists(file())) {
                    map = GSON.fromJson(Files.readString(file()), new TypeToken<Map<String, String>>() {}.getType());
                }
            } catch (Exception ignored) {
            }
            if (map == null) map = new HashMap<>();
        }
        return map;
    }

    private static void write() {
        try {
            Files.writeString(file(), GSON.toJson(map()));
        } catch (IOException ignored) {
        }
    }

    /** Adres serwera, na którym grasz (null w grze jednoosobowej). */
    public static String address(MinecraftClient mc) {
        ServerInfo e = mc.getCurrentServerEntry();
        return e == null || e.address == null ? null : e.address.toLowerCase(Locale.ROOT).trim();
    }

    public static String get(String addr) {
        return addr == null ? null : map().get(addr);
    }

    public static void bind(String addr, String profile) {
        if (addr == null) return;
        map().put(addr, profile);
        write();
    }

    public static void unbind(String addr) {
        if (addr == null) return;
        map().remove(addr);
        write();
    }

    public static void onJoin(MinecraftClient mc) {
        String name = get(address(mc));
        ModConfig c = Profiles.read(name);
        if (c != null) {
            if (!overridden) savedGlobal = ModConfig.toJson(ModConfig.I);
            ModConfig.I = c;
            profile = name;
            overridden = true;
        } else {
            onLeave();
        }
    }

    public static void onLeave() {
        if (!overridden) return;
        overridden = false;
        profile = null;
        ModConfig g = Profiles.read(Profiles.active());
        if (g == null && savedGlobal != null) g = ModConfig.fromJson(savedGlobal);
        if (g != null) ModConfig.I = g;
        ModConfig.save();
    }
}
