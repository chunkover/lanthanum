package dev.chunkover.lanthanum.neoforge.mixin;

import dev.chunkover.lanthanum.neoforge.NeoForgeSpatialInput;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.PreeditEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Routes world-level keyboard and committed/IME text input into spatial UI focus. */
@Mixin(KeyboardHandler.class)
abstract class KeyboardHandlerMixin {
    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    private void lanthanum$routeKey(long windowHandle, int action, KeyEvent event, CallbackInfo callbackInfo) {
        if (NeoForgeSpatialInput.onKeyboardEvent(event, action)) callbackInfo.cancel();
    }

    @Inject(method = "textInput", at = @At("HEAD"), cancellable = true)
    private void lanthanum$routeTextInput(long windowHandle, String text, CallbackInfo callbackInfo) {
        if (NeoForgeSpatialInput.onTextInput(text)) callbackInfo.cancel();
    }

    @Inject(method = "textEditing", at = @At("HEAD"), cancellable = true)
    private void lanthanum$routeTextEditing(long windowHandle, PreeditEvent event, CallbackInfo callbackInfo) {
        if (NeoForgeSpatialInput.onTextEditing(event)) callbackInfo.cancel();
    }
}
