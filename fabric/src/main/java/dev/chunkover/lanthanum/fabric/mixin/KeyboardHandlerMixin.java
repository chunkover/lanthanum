package dev.chunkover.lanthanum.fabric.mixin;

import dev.chunkover.lanthanum.fabric.FabricSpatialInput;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.PreeditEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Bridges world-level SDL keyboard and text callbacks into spatial UI focus.
 * Events are consumed only when the spatial runtime actually dispatches them.
 */
@Mixin(KeyboardHandler.class)
abstract class KeyboardHandlerMixin {
    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    private void lanthanum$routeKey(
        long windowHandle,
        int action,
        KeyEvent event,
        CallbackInfo callbackInfo
    ) {
        if (FabricSpatialInput.onKeyboardEvent(event, action)) callbackInfo.cancel();
    }

    @Inject(method = "textInput", at = @At("HEAD"), cancellable = true)
    private void lanthanum$routeTextInput(
        long windowHandle,
        String text,
        CallbackInfo callbackInfo
    ) {
        if (FabricSpatialInput.onTextInput(text)) callbackInfo.cancel();
    }

    @Inject(method = "textEditing", at = @At("HEAD"), cancellable = true)
    private void lanthanum$routeTextEditing(
        long windowHandle,
        PreeditEvent event,
        CallbackInfo callbackInfo
    ) {
        if (FabricSpatialInput.onTextEditing(event)) callbackInfo.cancel();
    }
}
