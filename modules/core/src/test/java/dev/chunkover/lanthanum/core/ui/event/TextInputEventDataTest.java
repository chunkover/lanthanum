package dev.chunkover.lanthanum.core.ui.event;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TextInputEventDataTest {
    @Test
    void representsCompositionCommitAndCancellationSeparately() {
        TextInputEventData composition = TextInputEventData.composition("にほん", 1, 3);
        assertEquals(TextInputEventData.Type.COMPOSITION_UPDATE, composition.type());
        assertEquals("にほん", composition.text());
        assertEquals(1, composition.selectionStart());
        assertEquals(3, composition.selectionEnd());

        TextInputEventData committed = TextInputEventData.committed("日本語");
        assertEquals(TextInputEventData.Type.COMMIT, committed.type());
        assertEquals("日本語", committed.text());

        TextInputEventData cancelled = TextInputEventData.cancelComposition();
        assertEquals(TextInputEventData.Type.CANCEL, cancelled.type());
        assertTrue(cancelled.text().isEmpty());
    }

    @Test
    void rejectsMalformedUnicodeAndSelectionsInsideSurrogatePairs() {
        assertThrows(IllegalArgumentException.class,
            () -> TextInputEventData.committed("\uD800"));
        assertThrows(IllegalArgumentException.class,
            () -> TextInputEventData.composition("A\uD83D\uDE00B", 2, 2));
        assertThrows(IllegalArgumentException.class,
            () -> new TextInputEventData(TextInputEventData.Type.CANCEL, "x", 0, 0));
    }

    @Test
    void permitsSelectionAtEitherSideOfSupplementaryCodePoint() {
        TextInputEventData event = TextInputEventData.composition("A\uD83D\uDE00B", 1, 3);
        assertEquals(1, event.selectionStart());
        assertEquals(3, event.selectionEnd());
    }
}
