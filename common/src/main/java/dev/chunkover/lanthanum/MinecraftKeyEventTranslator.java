package dev.chunkover.lanthanum;

import dev.chunkover.lanthanum.core.ui.event.KeyEventData;
import dev.chunkover.lanthanum.core.ui.event.KeyModifier;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.input.KeyEvent;

import java.util.EnumSet;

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
            : "";
        var translated = dev.chunkover.lanthanum.core.ui.event.KeyCodeTranslator.translate(symbolic);

        int modifiers = event.modifiers();
        EnumSet<KeyModifier> active = EnumSet.noneOf(KeyModifier.class);
        if ((modifiers & InputConstants.MOD_SHIFT) != 0) active.add(KeyModifier.SHIFT);
        if ((modifiers & InputConstants.MOD_CONTROL) != 0) active.add(KeyModifier.CONTROL);
        if ((modifiers & InputConstants.MOD_ALT) != 0) active.add(KeyModifier.ALT);
        if ((modifiers & InputConstants.MOD_SUPER) != 0) active.add(KeyModifier.META);
        if ((modifiers & InputConstants.MOD_CAPS_LOCK) != 0) active.add(KeyModifier.CAPS_LOCK);
        if ((modifiers & InputConstants.MOD_NUM_LOCK) != 0) active.add(KeyModifier.NUM_LOCK);

        return new KeyEventData(translated.key(), active, translated.location(),
            action == InputConstants.REPEAT || event.repeat());
    }
}
