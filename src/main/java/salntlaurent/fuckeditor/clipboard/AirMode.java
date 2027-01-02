package salntlaurent.fuckeditor.clipboard;

import java.util.Locale;

public enum AirMode {
    SMART, IGNORE, KEEP;

    public static AirMode parse(String value) {
        return switch (value.strip().toLowerCase(Locale.ROOT)) {
            case "ignore" -> IGNORE;
            case "keep" -> KEEP;
            default -> SMART;
        };
    }
}
