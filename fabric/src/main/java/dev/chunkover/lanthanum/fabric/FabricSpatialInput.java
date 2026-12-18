package dev.chunkover.lanthanum.fabric;

import dev.chunkover.lanthanum.LanthanumCommon;
import dev.chunkover.lanthanum.core.math.Ray3;
import dev.chunkover.lanthanum.core.math.Vec3;
import dev.chunkover.lanthanum.core.ui.SpatialRuntimeInputRouter;
import dev.chunkover.lanthanum.core.ui.event.PointerButton;
import dev.chunkover.lanthanum.core.ui.event.PointerInputQueue;
import dev.chunkover.lanthanum.core.ui.event.PointerInputQueue.PointerInputEvent.Type;
import dev.chunkover.lanthanum.core.ui.event.PointerSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.client.player.ClientHotbarScrollEvents;
import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;

import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

/**
 * Fabric input bridge for the first-person spatial pointer.
 *
 * <p>Discrete mouse transitions are captured by the Fabric-only MouseHandler
 * mixin and handed to the runtime through {@link PointerInputQueue}. Per-tick
 * movement and held-key snapshots remain as compatibility and recovery paths.</p>
 */
public final class FabricSpatialInput {
    private static final int ACTION_RELEASE = 0;
    private static final int ACTION_PRESS = 1;
    private static final int MOUSE_BUTTON_LEFT = 0;
    private static final int MOUSE_BUTTON_RIGHT = 1;
    private static final int MOUSE_BUTTON_MIDDLE = 2;

    private static final SpatialRuntimeInputRouter ROUTER =
        new SpatialRuntimeInputRouter(LanthanumCommon.clientRuntime());
    private static final PointerInputQueue INPUT_QUEUE = new PointerInputQueue();

    private static volatile boolean pointerOverUi;
    private static volatile boolean rayWasAvailable;
    private static boolean windowFocusKnown;
    private static boolean windowWasFocused;

    private FabricSpatialInput() {
    }

    static void initialize() {
        ClientTickEvents.END_CLIENT_TICK.register(FabricSpatialInput::onEndClientTick);
        ClientPreAttackCallback.EVENT.register(
            (client, player, clickCount) -> pointerOverUi
        );
        ClientHotbarScrollEvents.ALLOW.register((inventory, currentSlot, newSlot, scrollX, scrollY) -> {
            Minecraft client = Minecraft.getInstance();
            if (!client.isWindowActive()) return true;
            Optional<Ray3> ray = currentRay(client);
            return ray.isEmpty() || !ROUTER.scroll(ray, scrollX, scrollY);
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            pointerOverUi = false;
            rayWasAvailable = false;
            INPUT_QUEUE.enqueue(Type.CANCEL, SpatialRuntimeInputRouter.DEFAULT_POINTER_ID,
                PointerSource.MOUSE, Optional.empty(), PointerButton.NONE);
            ROUTER.processQueuedInput(INPUT_QUEUE);
            ROUTER.close();
        });
    }

    /**
     * Called by the Fabric-only mixin at the head of MouseHandler.onButton.
     * This method only captures immutable input data; routing is deferred to
     * the client tick.
     */
    public static void onMouseButton(int buttonCode, int action) {
        Minecraft client = Minecraft.getInstance();
        if (!client.isWindowActive()) return;
        Optional<Ray3> ray = currentRay(client);
        if (ray.isEmpty()) return;
        rayWasAvailable = true;

        PointerButton button = logicalButton(buttonCode);
        if (button == PointerButton.NONE) return;

        if (action == ACTION_PRESS) {
            INPUT_QUEUE.enqueue(Type.PRESS, SpatialRuntimeInputRouter.DEFAULT_POINTER_ID,
                PointerSource.MOUSE, ray, button);
        } else if (action == ACTION_RELEASE) {
            INPUT_QUEUE.enqueue(Type.RELEASE, SpatialRuntimeInputRouter.DEFAULT_POINTER_ID,
                PointerSource.MOUSE, ray, button);
        }
    }

    private static void onEndClientTick(Minecraft client) {
        if (!synchronizeWindowFocus(client)) {
            pointerOverUi = false;
            rayWasAvailable = false;
            return;
        }

        Optional<Ray3> ray = currentRay(client);
        if (ray.isPresent()) {
            rayWasAvailable = true;
            INPUT_QUEUE.enqueueMove(SpatialRuntimeInputRouter.DEFAULT_POINTER_ID,
                PointerSource.MOUSE, ray);
        } else if (rayWasAvailable) {
            rayWasAvailable = false;
            INPUT_QUEUE.enqueue(Type.CANCEL, SpatialRuntimeInputRouter.DEFAULT_POINTER_ID,
                PointerSource.MOUSE, Optional.empty(), PointerButton.NONE);
        }

        ROUTER.processQueuedInput(INPUT_QUEUE);
        // Keep polling as a recovery path for focus changes and missed native callbacks.
        pointerOverUi = ROUTER.update(ray, heldButtons(client));
    }

    private static boolean synchronizeWindowFocus(Minecraft client) {
        boolean focused = client.isWindowActive();
        if (windowFocusKnown && windowWasFocused && !focused) {
            INPUT_QUEUE.enqueue(Type.CANCEL, SpatialRuntimeInputRouter.DEFAULT_POINTER_ID,
                PointerSource.MOUSE, Optional.empty(), PointerButton.NONE);
            ROUTER.processQueuedInput(INPUT_QUEUE);
            ROUTER.quarantine(SpatialRuntimeInputRouter.DEFAULT_POINTER_ID);
        }
        windowWasFocused = focused;
        windowFocusKnown = true;
        return focused;
    }

    private static PointerButton logicalButton(int button) {
        return switch (button) {
            case MOUSE_BUTTON_LEFT -> PointerButton.PRIMARY;
            case MOUSE_BUTTON_RIGHT -> PointerButton.SECONDARY;
            case MOUSE_BUTTON_MIDDLE -> PointerButton.MIDDLE;
            default -> PointerButton.NONE;
        };
    }

    private static Set<PointerButton> heldButtons(Minecraft client) {
        EnumSet<PointerButton> buttons = EnumSet.noneOf(PointerButton.class);
        if (client.options.keyAttack.isDown()) buttons.add(PointerButton.PRIMARY);
        if (client.options.keyUse.isDown()) buttons.add(PointerButton.SECONDARY);
        if (client.options.keyPickItem.isDown()) buttons.add(PointerButton.MIDDLE);
        return buttons;
    }

    private static Optional<Ray3> currentRay(Minecraft client) {
        if (!client.isWindowActive() || client.level == null || client.player == null
            || !client.mouseHandler.isMouseGrabbed()) {
            return Optional.empty();
        }

        Camera camera = client.gameRenderer.mainCamera();
        if (camera == null || !camera.isInitialized()) return Optional.empty();

        var position = camera.position();
        var forward = camera.forwardVector();
        return Optional.of(new Ray3(
            new Vec3(position.x, position.y, position.z),
            new Vec3(forward.x(), forward.y(), forward.z())
        ));
    }
}
