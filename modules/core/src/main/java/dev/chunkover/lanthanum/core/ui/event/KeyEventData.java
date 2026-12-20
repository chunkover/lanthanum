package dev.chunkover.lanthanum.core.ui.event;

import java.util.Objects;
import java.util.Set;

/**
 * Immutable logical key transition; text input and IME composition are separate events.
 *
 * <p>{@code modifiers} is a snapshot of the platform modifier state at the time
 * this event was produced. It is not a list of modifier keys whose press events
 * were delivered to the current focus owner. A focus transition may cancel a
 * held modifier key for the previous owner while subsequent key events still
 * report that modifier as physically active.</p>
 */
public record KeyEventData(
    KeyCode key,
    Set<KeyModifier> modifiers,
    KeyLocation location,
    boolean repeat
) {
    public KeyEventData {
        Objects.requireNonNull(key, "key");
        modifiers = Set.copyOf(Objects.requireNonNull(modifiers, "modifiers"));
        Objects.requireNonNull(location, "location");
    }

    public enum KeyLocation {
        STANDARD,
        LEFT,
        RIGHT,
        NUMPAD
    }
}
