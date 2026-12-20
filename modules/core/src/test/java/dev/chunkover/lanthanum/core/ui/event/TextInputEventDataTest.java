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
    void preservesImeCompositionBlocksAndFocusedBlock() {
        TextInputEventData event = TextInputEventData.composition(
            "にほんご", 2, 2, java.util.List.of("に", "ほん", "ご"), 1);
        assertEquals(java.util.List.of("に", "ほん", "ご"), event.compositionBlocks());
        assertEquals(1, event.focusedBlock());
        assertThrows(IllegalArgumentException.class, () ->
            TextInputEventData.composition("abc", 1, 1, java.util.List.of("a", "b"), 2));
        assertThrows(IllegalArgumentException.class, () ->
            new TextInputEventData(TextInputEventData.Type.COMMIT, "x", 1, 1,
                java.util.List.of("x"), 0));
    }

    @Test
    void preservesBlockMetadataWithoutChangingUtf16CaretOffsets() {
        String text = "A\uD83D\uDE00B";
        TextInputEventData event = TextInputEventData.composition(
            text, 3, 3, java.util.List.of("A", "\uD83D\uDE00", "B"), 1);
        assertEquals(3, event.selectionStart());
        assertEquals(3, event.selectionEnd());
        assertEquals(1, event.focusedBlock());
    }

    @Test
    void convertsPlatformCodePointCaretIndicesToUtf16Offsets() {
        String text = "A\uD83D\uDE00日本";
        assertEquals(0, TextInputEventData.codePointIndexToUtf16Offset(text, -1));
        assertEquals(1, TextInputEventData.codePointIndexToUtf16Offset(text, 1));
        assertEquals(3, TextInputEventData.codePointIndexToUtf16Offset(text, 2));
        assertEquals(4, TextInputEventData.codePointIndexToUtf16Offset(text, 3));
        assertEquals(text.length(), TextInputEventData.codePointIndexToUtf16Offset(text, 99));
        assertThrows(IllegalArgumentException.class, () ->
            TextInputEventData.codePointIndexToUtf16Offset(String.valueOf((char) 0xD800), 0));
    }

    @Test
    void createsCompositionFromPlatformCodePointCaretAndPreservesClauseMetadata() {
        String text = "A\uD83D\uDE00日本";
        TextInputEventData event = TextInputEventData.compositionAtCodePointCaret(
            text, 2, java.util.List.of("A", "\uD83D\uDE00", "日本"), 1);

        assertEquals(TextInputEventData.Type.COMPOSITION_UPDATE, event.type());
        assertEquals(3, event.selectionStart());
        assertEquals(3, event.selectionEnd());
        assertEquals(java.util.List.of("A", "\uD83D\uDE00", "日本"), event.compositionBlocks());
        assertEquals(1, event.focusedBlock());

        TextInputEventData beforeStart = TextInputEventData.compositionAtCodePointCaret(
            text, -1, java.util.List.of(), -1);
        TextInputEventData afterEnd = TextInputEventData.compositionAtCodePointCaret(
            text, Integer.MAX_VALUE, java.util.List.of(), -1);
        assertEquals(0, beforeStart.selectionStart());
        assertEquals(text.length(), afterEnd.selectionStart());

        assertThrows(IllegalArgumentException.class, () ->
            TextInputEventData.compositionAtCodePointCaret(
                String.valueOf((char) 0xD800), 0, java.util.List.of(), -1));
    }

    @Test
    void permitsSelectionAtEitherSideOfSupplementaryCodePoint() {
        TextInputEventData event = TextInputEventData.composition("A\uD83D\uDE00B", 1, 3);
        assertEquals(1, event.selectionStart());
        assertEquals(3, event.selectionEnd());
    }
}
