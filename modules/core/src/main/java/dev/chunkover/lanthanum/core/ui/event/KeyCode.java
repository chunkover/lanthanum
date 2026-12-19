package dev.chunkover.lanthanum.core.ui.event;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Stable, platform-neutral key identifier.
 *
 * <p>The value is a canonical symbolic name (for example {@code KEY_A},
 * {@code ENTER}, or {@code ARROW_LEFT}), never a GLFW or Minecraft integer.
 * Platform adapters may preserve unknown keys with an {@code UNKNOWN_*} name.</p>
 */
public record KeyCode(String value) {
    private static final Pattern VALID = Pattern.compile("[A-Z][A-Z0-9_]{0,63}");

    public static final KeyCode UNKNOWN = new KeyCode("UNKNOWN");
    public static final KeyCode ENTER = new KeyCode("ENTER");
    public static final KeyCode TAB = new KeyCode("TAB");
    public static final KeyCode ESCAPE = new KeyCode("ESCAPE");
    public static final KeyCode BACKSPACE = new KeyCode("BACKSPACE");
    public static final KeyCode DELETE = new KeyCode("DELETE");
    public static final KeyCode SPACE = new KeyCode("SPACE");
    public static final KeyCode ARROW_UP = new KeyCode("ARROW_UP");
    public static final KeyCode ARROW_DOWN = new KeyCode("ARROW_DOWN");
    public static final KeyCode ARROW_LEFT = new KeyCode("ARROW_LEFT");
    public static final KeyCode ARROW_RIGHT = new KeyCode("ARROW_RIGHT");

    public KeyCode {
        Objects.requireNonNull(value, "value");
        if (!VALID.matcher(value).matches()) {
            throw new IllegalArgumentException("Key code must be a canonical uppercase identifier");
        }
    }

    public static KeyCode named(String value) {
        return new KeyCode(value);
    }
}
