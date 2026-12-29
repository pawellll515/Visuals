package pl.pvphud.hud;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Co tekst od serwera mówi o pojedynku moim i podanego gracza. */
final class KillText {
    private KillText() {}

    static final int KILL = 1, LOSS = -1, UNKNOWN = 0;

    // zwroty skierowane do mnie
    private static final String[] YOU = {"zabiłeś", "zabiłaś", "zabiles", "zabilas", "you killed", "you have killed",
            "you've killed", "you slew", "you eliminated", "za zabicie", "za zabójstwo", "za zabojstwo"};
    // "JA ... OFIARA"
    private static final String[] VERBS = {"zabił", "zabil", "killed", "slew", "eliminated", "wyeliminował"};

    static int read(String msg, String me, String target, boolean overlay) {
        String s = msg.toLowerCase(Locale.ROOT);
        String t = target.toLowerCase(Locale.ROOT), m = me.toLowerCase(Locale.ROOT);
        int iT = s.indexOf(t), iM = s.indexOf(m);
        if (iT < 0 || isChat(s, t) || isChat(s, m)) return UNKNOWN;

        // wynik meczu: "● Zwycięzca: X ● Przegrany: Y"
        String loser = after(s, "przegrany:");
        if (loser != null) return loser.contains(t) ? KILL : loser.contains(m) ? LOSS : UNKNOWN;
        // "Zmiany w rankingu: ZWYCIĘZCA (1016 +8), PRZEGRANY (1013 -8)": liczy się znak przy moim nicku
        if (s.contains("zmiany w rankingu")) {
            Matcher r = Pattern.compile(Pattern.quote(m) + "\\s*\\(\\s*\\d+\\s*([+-])").matcher(s);
            return !r.find() ? UNKNOWN : r.group(1).equals("+") ? KILL : LOSS;
        }

        for (String p : YOU) if (s.contains(p)) return KILL;
        // napisy i pasek nad hotbarem: samo "zabójstwo" przy nicku celu
        if (overlay) {
            if (s.contains("zabójstwo") || s.contains("zabojstwo")) return KILL;
        } else if (iM >= 0 && iT < iM && !s.contains("wygra") && !s.contains("zwyci")) {
            return KILL;                              // "OFIARA ... JA", np. "X was killed by Y"
        }
        if (iM >= 0 && iM + m.length() <= iT) {       // "JA zabił OFIARĘ" (bez "przez" / "by")
            String mid = " " + s.substring(iM + m.length(), iT) + " ";
            if (mid.contains("przez") || mid.contains(" by ") || mid.contains(" was ") || mid.contains("został")) return UNKNOWN;
            for (String v : VERBS) if (mid.contains(v)) return KILL;
        }
        return UNKNOWN;
    }

    /** Reszta linii po etykiecie albo null, gdy etykiety nie ma. */
    private static String after(String s, String label) {
        int i = s.indexOf(label);
        if (i < 0) return null;
        int end = s.indexOf('\n', i);
        return s.substring(i + label.length(), end < 0 ? s.length() : end);
    }

    /** Wiadomość gracza na czacie: zaraz po nicku stoi ":", "»" albo ">". */
    private static boolean isChat(String s, String name) {
        int i = s.indexOf(name);
        if (i < 0) return false;
        String after = s.substring(i + name.length()).stripLeading();
        if (!(after.startsWith(":") || after.startsWith("»") || after.startsWith(">"))) return false;
        // "Zabiłeś gracza X: +5 monet" to nie czat
        String before = s.substring(0, i);
        for (String p : YOU) if (before.contains(p)) return false;
        return true;
    }
}
