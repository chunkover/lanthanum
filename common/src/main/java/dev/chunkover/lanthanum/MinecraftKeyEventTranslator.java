package dev.chunkover.lanthanum;

import dev.chunkover.lanthanum.core.ui.event.KeyCode;
import dev.chunkover.lanthanum.core.ui.event.KeyEventData;
import dev.chunkover.lanthanum.core.ui.event.KeyModifier;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.input.KeyEvent;

import java.util.EnumSet;
import java.util.Locale;

/** Shared translation from Minecraft SDL key events to Lanthanum's portable key model. */
public final class MinecraftKeyEventTranslator {
    private static final String KEYBOARD_PREFIX = "key.keyboard.";

    private MinecraftKeyEventTranslator() {
    }

    public static KeyEventData translate(KeyEvent event, int action) {
        String translatedName = InputConstants.Type.KEYBOARD
            .getOrCreate(event.key()).getName();
        String symbolic = translatedName.startsWith(KEYBOARD_PREFIX)
            ? translatedName.substring(KEYBOARD_PREFIX.length())
                .toUpperCase(Locale.ROOT).replace('.', '_').replace(' ', '_')
            : "UNKNOWN";
        KeyCode key = new KeyCode(canonicalKeyName(symbolic));

        int modifiers = event.modifiers();
        EnumSet<KeyModifier> active = EnumSet.noneOf(KeyModifier.class);
        if ((modifiers & InputConstants.MOD_SHIFT) != 0) active.add(KeyModifier.SHIFT);
        if ((modifiers & InputConstants.MOD_CONTROL) != 0) active.add(KeyModifier.CONTROL);
        if ((modifiers & InputConstants.MOD_ALT) != 0) active.add(KeyModifier.ALT);
        if ((modifiers & InputConstants.MOD_SUPER) != 0) active.add(KeyModifier.META);
        if ((modifiers & InputConstants.MOD_CAPS_LOCK) != 0) active.add(KeyModifier.CAPS_LOCK);
        if ((modifiers & InputConstants.MOD_NUM_LOCK) != 0) active.add(KeyModifier.NUM_LOCK);

        KeyEventData.KeyLocation location = symbolic.startsWith("KP_")
            || symbolic.startsWith("KEYPAD_")
            || symbolic.startsWith("NUMPAD_")
            ? KeyEventData.KeyLocation.NUMPAD
            : symbolic.startsWith("LEFT_") ? KeyEventData.KeyLocation.LEFT
            : symbolic.startsWith("RIGHT_") ? KeyEventData.KeyLocation.RIGHT
            : KeyEventData.KeyLocation.STANDARD;

        return new KeyEventData(key, active, location,
            action == InputConstants.REPEAT || event.repeat());
    }

    private static String canonicalKeyName(String symbolic) {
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
            case "UNKNOWN" -> "UNKNOWN";
            default -> symbolic;
        };
    }
}
