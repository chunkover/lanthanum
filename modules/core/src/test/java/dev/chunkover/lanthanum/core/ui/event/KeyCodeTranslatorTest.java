package dev.chunkover.lanthanum.core.ui.event;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class KeyCodeTranslatorTest {
    @Test
    void translatesLettersDigitsAndCommonControlKeys() {
        assertTranslation("a", "KEY_A", KeyEventData.KeyLocation.STANDARD);
        assertTranslation("7", "DIGIT_7", KeyEventData.KeyLocation.STANDARD);
        assertTranslation("return", "ENTER", KeyEventData.KeyLocation.STANDARD);
        assertTranslation("esc", "ESCAPE", KeyEventData.KeyLocation.STANDARD);
        assertTranslation("left", "ARROW_LEFT", KeyEventData.KeyLocation.STANDARD);
    }

    @Test
    void preservesLeftAndRightModifierIdentity() {
        assertTranslation("left.shift", "LEFT_SHIFT", KeyEventData.KeyLocation.LEFT);
        assertTranslation("right.control", "RIGHT_CONTROL", KeyEventData.KeyLocation.RIGHT);
        assertTranslation("left.alt", "LEFT_ALT", KeyEventData.KeyLocation.LEFT);
        assertTranslation("right.super", "RIGHT_SUPER", KeyEventData.KeyLocation.RIGHT);
    }

    @Test
    void normalizesAllSupportedKeypadPrefixes() {
        assertTranslation("kp.enter", "NUMPAD_ENTER", KeyEventData.KeyLocation.NUMPAD);
        assertTranslation("keypad.1", "NUMPAD_1", KeyEventData.KeyLocation.NUMPAD);
        assertTranslation("numpad.add", "NUMPAD_ADD", KeyEventData.KeyLocation.NUMPAD);
    }

    @Test
    void preservesOtherPlatformNamesAndMapsEmptyNamesToUnknown() {
        assertTranslation("page.up", "PAGE_UP", KeyEventData.KeyLocation.STANDARD);
        assertTranslation("f12", "F12", KeyEventData.KeyLocation.STANDARD);
        assertTranslation("", "UNKNOWN", KeyEventData.KeyLocation.STANDARD);
    }

    private static void assertTranslation(
        String input, String expectedKey, KeyEventData.KeyLocation expectedLocation
    ) {
        KeyCodeTranslator.Translation translated = KeyCodeTranslator.translate(input);
        assertEquals(new KeyCode(expectedKey), translated.key());
        assertEquals(expectedLocation, translated.location());
    }
}
