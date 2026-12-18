package dev.chunkover.lanthanum.fabric.mixin;

import dev.chunkover.lanthanum.fabric.FabricSpatialInput;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Captures discrete native mouse transitions before vanilla processes them.
 * The callback only enqueues immutable data; UI dispatch occurs on client tick.
 */
@Mixin(MouseHandler.class)
abstract class MouseHandlerMixin {
    @Inject(method = "onButton", at = @At("HEAD"))
    private void lanthanum$captureMouseButton(
        long windowHandle,
        MouseButtonInfo buttonInfo,
        int action,
        CallbackInfo callbackInfo
    ) {
        FabricSpatialInput.onMouseButton(buttonInfo.button(), action);
    }
}
