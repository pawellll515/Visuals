package pl.pvphud.hud;

import pl.pvphud.ModConfig;

/** Gotowe motywy kolorystyczne (menu i panele HUD). */
public final class Themes {
    private Themes() {}

    public record Theme(String name, int accent, int bg, int border, int text, int menu, float menuOpacity, int radius) {}

    public static final Theme[] ALL = {
            new Theme("Nocny fiolet", 0xFF9B7BFF, 0xE60E1018, 0x24FFFFFF, 0xFFFFFFFF, 0xFF0E1018, 0.90f, 8),
            new Theme("Visuals (niebieski)", 0xFF5865F2, 0xB0101018, 0xFF5865F2, 0xFFFFFFFF, 0xFF14141C, 0.60f, 6),
            new Theme("Neon", 0xFF00F5D4, 0xC00A0F1A, 0xFF00F5D4, 0xFFFFFFFF, 0xFF0A0F1A, 0.60f, 6),
            new Theme("Czerwień", 0xFFFF4D4D, 0xB0180C0E, 0xFFFF4D4D, 0xFFFFFFFF, 0xFF1A0E10, 0.60f, 6),
            new Theme("Fiolet", 0xFFB78CFF, 0xB0140F1E, 0xFFB78CFF, 0xFFFFFFFF, 0xFF160F22, 0.60f, 8),
            new Theme("Szkło", 0xFFFFFFFF, 0x50203040, 0x90FFFFFF, 0xFFFFFFFF, 0xFF203040, 0.35f, 8),
            new Theme("Mono", 0xFFE0E0E0, 0xC0000000, 0xFF808080, 0xFFFFFFFF, 0xFF000000, 0.70f, 3),
    };

    public static void apply(Theme t) {
        ModConfig k = ModConfig.I;
        k.accent = t.accent();
        k.targetBg = t.bg();
        k.targetBorder = t.border();
        k.targetText = t.text();
        k.menuColor = t.menu();
        k.targetRadius = t.radius();
        k.menuOpacity = Math.max(0.85f, t.menuOpacity());
        ModConfig.save();
    }
}
