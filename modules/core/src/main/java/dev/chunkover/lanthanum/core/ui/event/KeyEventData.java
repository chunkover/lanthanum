package dev.chunkover.lanthanum.core.ui.event;

import java.util.Objects;
import java.util.Set;

/** Immutable logical key transition; text input and IME composition are separate events. */
public record KeyEventData(
    KeyCode key,
    Set<KeyModifier> modifiers,
    KeyLocation location,
    boolean repeat
) {
    public KeyEventData {
        Objects.requireNonNull(key, "key");
        modifiers = Set.copyOf(Objects.requireNonNull(modifiers, "modifiers"));
        if (modifiers.contains(null)) throw new IllegalArgumentException("Modifiers cannot contain null");
        Objects.requireNonNull(location, "location");
    }

    public enum KeyLocation {
        STANDARD,
        LEFT,
        RIGHT,
        NUMPAD
    }
}
