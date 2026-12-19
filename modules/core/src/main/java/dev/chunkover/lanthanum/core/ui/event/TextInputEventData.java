package dev.chunkover.lanthanum.core.ui.event;

import java.util.Objects;

/**
 * Platform-neutral text/IME event.
 *
 * <p>Selection offsets are UTF-16 indices into {@code text}, matching Java's
 * string indexing. They must be within the string and may not split a
 * surrogate pair. COMPOSITION_UPDATE carries the current pre-edit text,
 * COMMIT carries committed text, and CANCEL carries no text.</p>
 */
public record TextInputEventData(
    Type type,
    String text,
    int selectionStart,
    int selectionEnd
) {
    public TextInputEventData {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(text, "text");
        validateUnicode(text);
        if (selectionStart < 0 || selectionEnd < selectionStart || selectionEnd > text.length()) {
            throw new IllegalArgumentException("Text selection is outside the supplied text");
        }
        if (!isCodePointBoundary(text, selectionStart) || !isCodePointBoundary(text, selectionEnd)) {
            throw new IllegalArgumentException("Text selection cannot split a surrogate pair");
        }
        if (type == Type.CANCEL && (!text.isEmpty() || selectionStart != 0 || selectionEnd != 0)) {
            throw new IllegalArgumentException("A cancelled composition must not contain text or selection");
        }
    }

    public static TextInputEventData committed(String text) {
        Objects.requireNonNull(text, "text");
        return new TextInputEventData(Type.COMMIT, text, text.length(), text.length());
    }

    public static TextInputEventData composition(
        String text, int selectionStart, int selectionEnd
    ) {
        return new TextInputEventData(Type.COMPOSITION_UPDATE, text, selectionStart, selectionEnd);
    }

    public static TextInputEventData cancelComposition() {
        return new TextInputEventData(Type.CANCEL, "", 0, 0);
    }

    private static void validateUnicode(String text) {
        for (int i = 0; i < text.length(); i++) {
            char current = text.charAt(i);
            if (Character.isHighSurrogate(current)) {
                if (i + 1 >= text.length() || !Character.isLowSurrogate(text.charAt(i + 1))) {
                    throw new IllegalArgumentException("Text contains an unpaired high surrogate");
                }
                i++;
            } else if (Character.isLowSurrogate(current)) {
                throw new IllegalArgumentException("Text contains an unpaired low surrogate");
            }
        }
    }

    private static boolean isCodePointBoundary(String text, int index) {
        return index <= 0 || index >= text.length()
            || !(Character.isHighSurrogate(text.charAt(index - 1))
                && Character.isLowSurrogate(text.charAt(index)));
    }

    public enum Type {
        COMPOSITION_UPDATE,
        COMMIT,
        CANCEL
    }
}
