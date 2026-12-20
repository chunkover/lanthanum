package dev.chunkover.lanthanum.core.ui.event;

import java.util.List;
import java.util.Objects;

/**
 * Platform-neutral text/IME event.
 *
 * <p>Selection offsets are UTF-16 indices into {@code text}, matching Java's
 * string indexing. They must be within the string and may not split a
 * surrogate pair. COMPOSITION_UPDATE carries the current pre-edit text,
 * selection/caret, and optional platform-neutral clause segmentation.
 * COMMIT carries committed text, and CANCEL carries no text or metadata.</p>
 *
 * @param compositionBlocks ordered IME composition clauses; empty when unavailable
 * @param focusedBlock index of the active clause, or -1 when unavailable
 */
public record TextInputEventData(
    Type type,
    String text,
    int selectionStart,
    int selectionEnd,
    List<String> compositionBlocks,
    int focusedBlock
) {
    public TextInputEventData {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(text, "text");
        compositionBlocks = List.copyOf(Objects.requireNonNull(compositionBlocks, "compositionBlocks"));
        validateUnicode(text);
        for (String block : compositionBlocks) {
            Objects.requireNonNull(block, "composition block");
            validateUnicode(block);
        }
        if (selectionStart < 0 || selectionEnd < selectionStart || selectionEnd > text.length()) {
            throw new IllegalArgumentException("Text selection is outside the supplied text");
        }
        if (!isCodePointBoundary(text, selectionStart) || !isCodePointBoundary(text, selectionEnd)) {
            throw new IllegalArgumentException("Text selection cannot split a surrogate pair");
        }
        if (focusedBlock < -1 || focusedBlock >= compositionBlocks.size()) {
            throw new IllegalArgumentException("Focused composition block is outside the supplied block list");
        }
        if (type != Type.COMPOSITION_UPDATE
            && (!compositionBlocks.isEmpty() || focusedBlock != -1)) {
            throw new IllegalArgumentException("Only composition updates may contain IME block metadata");
        }
        if (type == Type.CANCEL && (!text.isEmpty() || selectionStart != 0 || selectionEnd != 0)) {
            throw new IllegalArgumentException("A cancelled composition must not contain text or selection");
        }
    }

    /** Backwards-compatible constructor without IME clause metadata. */
    public TextInputEventData(Type type, String text, int selectionStart, int selectionEnd) {
        this(type, text, selectionStart, selectionEnd, List.of(), -1);
    }

    /** Converts a platform code-point caret index to a safe UTF-16 offset. */
    public static int codePointIndexToUtf16Offset(String text, int codePointIndex) {
        Objects.requireNonNull(text, "text");
        validateUnicode(text);
        int count = text.codePointCount(0, text.length());
        int clampedIndex = Math.max(0, Math.min(codePointIndex, count));
        return text.offsetByCodePoints(0, clampedIndex);
    }

    public static TextInputEventData committed(String text) {
        Objects.requireNonNull(text, "text");
        return new TextInputEventData(Type.COMMIT, text, text.length(), text.length());
    }

    public static TextInputEventData composition(String text, int selectionStart, int selectionEnd) {
        return new TextInputEventData(Type.COMPOSITION_UPDATE, text, selectionStart, selectionEnd);
    }

    /**
     * Creates a composition update from a platform caret measured in Unicode
     * code points. The resulting selection is collapsed at the corresponding
     * UTF-16 boundary, as required by platforms that expose no selection range.
     */
    public static TextInputEventData compositionAtCodePointCaret(
        String text, int codePointCaret, List<String> compositionBlocks, int focusedBlock
    ) {
        int caret = codePointIndexToUtf16Offset(text, codePointCaret);
        return composition(text, caret, caret, compositionBlocks, focusedBlock);
    }

    public static TextInputEventData composition(
        String text, int selectionStart, int selectionEnd,
        List<String> compositionBlocks, int focusedBlock
    ) {
        return new TextInputEventData(
            Type.COMPOSITION_UPDATE, text, selectionStart, selectionEnd,
            compositionBlocks, focusedBlock
        );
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
