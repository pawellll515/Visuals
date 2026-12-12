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
 * Na czas gry na takim serwerze zmiany nie nadpisują zwykłego configu (zapisz je przyciskiem "Zapisz bieżące" w Profile).
 */
public final class ServerProfiles {
    private ServerProfiles() {}

    private static final Gson GSON = new Gson();
    private static Map<String, String> map;
    private static String savedGlobal;
    private static boolean overridden;

    public static boolean overridden() {
        return overridden;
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
        ModConfig c = null;
        if (name != null) {
            try {
                Path f = ModConfig.profilesDir().resolve(name + ".json");
                if (Files.exists(f)) c = ModConfig.fromJson(Files.readString(f));
            } catch (IOException ignored) {
            }
        }
        if (c != null) {
            if (!overridden) savedGlobal = ModConfig.toJson(ModConfig.I);
            ModConfig.I = c;
            overridden = true;
        } else {
            onLeave();
        }
    }

    public static void onLeave() {
        if (!overridden) return;
        ModConfig g = savedGlobal == null ? null : ModConfig.fromJson(savedGlobal);
        if (g != null) ModConfig.I = g;
        overridden = false;
    }
}
