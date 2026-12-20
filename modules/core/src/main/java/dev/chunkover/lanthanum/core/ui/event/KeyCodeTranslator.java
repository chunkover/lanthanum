package dev.chunkover.lanthanum.core.ui.event;

import java.util.Locale;
import java.util.Objects;

/** Converts platform key names into Lanthanum's stable symbolic key model. */
public final class KeyCodeTranslator {
    private KeyCodeTranslator() {
    }

    /**
     * Translates a platform-neutral symbolic name, such as {@code LEFT_SHIFT},
     * {@code KP_ENTER}, or {@code A}.
     */
    public static Translation translate(String symbolicName) {
        Objects.requireNonNull(symbolicName, "symbolicName");
        String symbolic = symbolicName.toUpperCase(Locale.ROOT)
            .replace('.', '_').replace(' ', '_');
        KeyEventData.KeyLocation location = symbolic.startsWith("KP_")
            || symbolic.startsWith("KEYPAD_")
            || symbolic.startsWith("NUMPAD_")
            ? KeyEventData.KeyLocation.NUMPAD
            : symbolic.startsWith("LEFT_") ? KeyEventData.KeyLocation.LEFT
            : symbolic.startsWith("RIGHT_") ? KeyEventData.KeyLocation.RIGHT
            : KeyEventData.KeyLocation.STANDARD;
        return new Translation(new KeyCode(canonicalName(symbolic)), location);
    }

    private static String canonicalName(String symbolic) {
        if (symbolic.length() == 1 && symbolic.charAt(0) >= 'A' && symbolic.charAt(0) <= 'Z') {
            return "KEY_" + symbolic;
        }
        if (symbolic.length() == 1 && symbolic.charAt(0) >= '0' && symbolic.charAt(0) <= '9') {
            return "DIGIT_" + symbolic;
        }
        if (symbolic.startsWith("KP_")) return "NUMPAD_" + symbolic.substring(3);
        if (symbolic.startsWith("KEYPAD_")) return "NUMPAD_" + symbolic.substring(7);
        return switch (symbolic) {
            case "LEFT" -> "ARROW_LEFT";
            case "RIGHT" -> "ARROW_RIGHT";
            case "UP" -> "ARROW_UP";
            case "DOWN" -> "ARROW_DOWN";
            case "RETURN" -> "ENTER";
            case "ESC" -> "ESCAPE";
            case "" -> "UNKNOWN";
            default -> symbolic;
        };
    }

    public record Translation(KeyCode key, KeyEventData.KeyLocation location) {
        public Translation {
            Objects.requireNonNull(key, "key");
            Objects.requireNonNull(location, "location");
        }
    }
}
