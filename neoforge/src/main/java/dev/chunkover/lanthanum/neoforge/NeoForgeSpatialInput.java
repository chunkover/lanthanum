package dev.chunkover.lanthanum.neoforge;

import dev.chunkover.lanthanum.LanthanumCommon;
import dev.chunkover.lanthanum.core.math.Ray3;
import dev.chunkover.lanthanum.core.math.Vec3;
import dev.chunkover.lanthanum.core.ui.SpatialRuntimeInputRouter;
import dev.chunkover.lanthanum.core.ui.SpatialRuntimeFocusManager;
import dev.chunkover.lanthanum.core.ui.event.KeyCode;
import dev.chunkover.lanthanum.core.ui.event.KeyEventData;
import dev.chunkover.lanthanum.core.ui.event.KeyModifier;
import dev.chunkover.lanthanum.core.ui.event.PointerButton;
import dev.chunkover.lanthanum.core.ui.event.PointerInputQueue;
import dev.chunkover.lanthanum.core.ui.event.PointerInputQueue.PointerInputEvent.Type;
import dev.chunkover.lanthanum.core.ui.event.PointerSource;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.PreeditEvent;
import dev.chunkover.lanthanum.core.ui.event.TextInputEventData;
import com.mojang.blaze3d.platform.InputConstants;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;

import java.util.EnumSet;
import java.util.Optional;
import java.util.Locale;
import java.util.Set;

/**
 * NeoForge input bridge for the first-person spatial pointer.
 *
 * <p>Discrete mouse transitions are captured by NeoForge's pre-processing
 * mouse-button event and handed to the runtime through {@link PointerInputQueue}.
 * Per-tick movement and held-key snapshots remain as compatibility and recovery
 * paths. The locked first-person camera direction is the pointer ray.</p>
 */
@EventBusSubscriber(modid = LanthanumCommon.MOD_ID, value = Dist.CLIENT)
public final class NeoForgeSpatialInput {
    // GLFW input action/button values are part of the public callback contract.
    private static final int ACTION_RELEASE = 0;
    private static final int ACTION_PRESS = 1;
    private static final int MOUSE_BUTTON_LEFT = 0;
    private static final int MOUSE_BUTTON_RIGHT = 1;
    private static final int MOUSE_BUTTON_MIDDLE = 2;
    private static final SpatialRuntimeFocusManager FOCUS =
        new SpatialRuntimeFocusManager(LanthanumCommon.clientRuntime());
    private static final SpatialRuntimeInputRouter ROUTER =
        new SpatialRuntimeInputRouter(LanthanumCommon.clientRuntime(), FOCUS::requestFocus);
    private static final PointerInputQueue INPUT_QUEUE = new PointerInputQueue();
    private static final Object TEXT_INPUT_OWNER = new Object();
    private static boolean textInputFocusActive;

    private static volatile boolean pointerOverUi;
    private static volatile boolean rayWasAvailable;
    private static boolean windowFocusKnown;
    private static boolean windowWasFocused;

    private NeoForgeSpatialInput() {
    }

    @SubscribeEvent
    static void onMouseButton(InputEvent.MouseButton.Pre event) {
        Minecraft client = Minecraft.getInstance();
        if (!client.isWindowActive()) return;
        Optional<Ray3> ray = currentRay(client);
        if (ray.isEmpty()) return;
        rayWasAvailable = true;

        PointerButton button = logicalButton(event.getButton());
        if (button == PointerButton.NONE) return;

        if (event.getAction() == ACTION_PRESS) {
            INPUT_QUEUE.enqueue(Type.PRESS, SpatialRuntimeInputRouter.DEFAULT_POINTER_ID,
                PointerSource.MOUSE, ray, button);
        } else if (event.getAction() == ACTION_RELEASE) {
            INPUT_QUEUE.enqueue(Type.RELEASE, SpatialRuntimeInputRouter.DEFAULT_POINTER_ID,
                PointerSource.MOUSE, ray, button);
        }
    }

    /** Called from the keyboard mixin before vanilla dispatches the key. */
    public static boolean onKeyboardEvent(KeyEvent event, int action) {
        Minecraft client = Minecraft.getInstance();
        if (!client.isWindowActive()) return false;
        if (!hasWorldInputContext(client)) {
            releaseFocusOutsideWorldInput(client);
            return false;
        }
        KeyEventData key = keyEvent(event, action);
        if (action == InputConstants.PRESS || action == InputConstants.REPEAT) {
            boolean handled = FOCUS.dispatchKeyDown(key);
            syncTextInputFocus(client);
            return handled;
        }
        if (action == InputConstants.RELEASE) return FOCUS.dispatchKeyUp(key);
        return false;
    }

    public static boolean onTextInput(String text) {
        Minecraft client = Minecraft.getInstance();
        if (!client.isWindowActive()) return false;
        if (!hasWorldInputContext(client)) {
            releaseFocusOutsideWorldInput(client);
            return false;
        }
        boolean handled = FOCUS.dispatchTextInput(TextInputEventData.committed(text));
        syncTextInputFocus(Minecraft.getInstance());
        return handled;
    }

    public static boolean onTextEditing(PreeditEvent event) {
        Minecraft client = Minecraft.getInstance();
        if (!client.isWindowActive()) return false;
        if (!hasWorldInputContext(client)) {
            releaseFocusOutsideWorldInput(client);
            return false;
        }
        if (event == null) {
            boolean handled = FOCUS.dispatchTextInput(TextInputEventData.cancelComposition());
            syncTextInputFocus(Minecraft.getInstance());
            return handled;
        }
        String text = event.fullText();
        int codePoints = Math.max(0, Math.min(event.caretPosition(), text.codePointCount(0, text.length())));
        int caret = text.offsetByCodePoints(0, codePoints);
        boolean handled = FOCUS.dispatchTextInput(TextInputEventData.composition(
            text, caret, caret, event.blocks(), event.focusedBlock()));
        syncTextInputFocus(Minecraft.getInstance());
        return handled;
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        FOCUS.synchronize();
        Minecraft client = Minecraft.getInstance();
        syncTextInputFocus(client);
        if (!synchronizeWindowFocus(client)) {
            pointerOverUi = false;
            rayWasAvailable = false;
            return;
        }
        releaseFocusOutsideWorldInput(client);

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
        pointerOverUi = ROUTER.update(ray, heldButtons(client));
        // Pointer handlers may transfer keyboard focus during this update.
        syncTextInputFocus(client);
    }


    @SubscribeEvent
    static void onInteractionKeyMapping(InputEvent.InteractionKeyMappingTriggered event) {
        if (pointerOverUi && event.isAttack()) {
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }

    @SubscribeEvent
    static void onMouseScrolling(InputEvent.MouseScrollingEvent event) {
        Minecraft client = Minecraft.getInstance();
        if (!client.isWindowActive()) return;
        Optional<Ray3> ray = currentRay(client);
        if (ROUTER.scroll(ray, event.getScrollDeltaX(), event.getScrollDeltaY())) {
            event.setCanceled(true);
        }
    }


    private static KeyEventData keyEvent(KeyEvent event, int action) {
        String translatedName = InputConstants.Type.KEYBOARD
            .getOrCreate(event.key()).getName();
        String prefix = "key.keyboard.";
        String symbolic = translatedName.startsWith(prefix)
            ? translatedName.substring(prefix.length()).toUpperCase(Locale.ROOT)
                .replace('.', '_').replace(' ', '_')
            : "UNKNOWN";
        KeyCode key = KeyCode.named(symbolic);

        int modifiers = event.modifiers();
        EnumSet<KeyModifier> active = EnumSet.noneOf(KeyModifier.class);
        if ((modifiers & InputConstants.MOD_SHIFT) != 0) active.add(KeyModifier.SHIFT);
        if ((modifiers & InputConstants.MOD_CONTROL) != 0) active.add(KeyModifier.CONTROL);
        if ((modifiers & InputConstants.MOD_ALT) != 0) active.add(KeyModifier.ALT);
        if ((modifiers & InputConstants.MOD_SUPER) != 0) active.add(KeyModifier.META);
        if ((modifiers & InputConstants.MOD_CAPS_LOCK) != 0) active.add(KeyModifier.CAPS_LOCK);
        if ((modifiers & InputConstants.MOD_NUM_LOCK) != 0) active.add(KeyModifier.NUM_LOCK);

        KeyEventData.KeyLocation location = symbolic.contains("KEYPAD")
            ? KeyEventData.KeyLocation.NUMPAD
            : symbolic.startsWith("LEFT_") ? KeyEventData.KeyLocation.LEFT
            : symbolic.startsWith("RIGHT_") ? KeyEventData.KeyLocation.RIGHT
            : KeyEventData.KeyLocation.STANDARD;
        return new KeyEventData(key, active, location,
            action == InputConstants.REPEAT || event.repeat());
    }

    private static boolean hasWorldInputContext(Minecraft client) {
        // In 26.4, the active screen is no longer exposed as a public Minecraft field.
        // A captured mouse plus a live player/world is the same gate used by currentRay().
        return client.level != null && client.player != null
            && client.mouseHandler.isMouseGrabbed() && client.isWindowActive();
    }

    private static void releaseFocusOutsideWorldInput(Minecraft client) {
        if (hasWorldInputContext(client)) return;
        if (FOCUS.focused().isPresent()) FOCUS.clearFocus();
        syncTextInputFocus(client);
    }

    private static void syncTextInputFocus(Minecraft client) {
        boolean active = FOCUS.focusedAcceptsTextInput();
        if (active == textInputFocusActive) return;
        client.textInputManager().onTextInputFocusChange(TEXT_INPUT_OWNER, active);
        textInputFocusActive = active;
    }

    private static boolean synchronizeWindowFocus(Minecraft client) {
        boolean focused = client.isWindowActive();
        if (windowFocusKnown && windowWasFocused && !focused) {
            // A lost window cannot deliver the matching key-up or IME completion.
            // Release keyboard focus as well as cancelling the pointer sequence.
            FOCUS.clearFocus();
            syncTextInputFocus(Minecraft.getInstance());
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

    static void shutdown() {
        pointerOverUi = false;
        rayWasAvailable = false;
        INPUT_QUEUE.enqueue(Type.CANCEL, SpatialRuntimeInputRouter.DEFAULT_POINTER_ID,
            PointerSource.MOUSE, Optional.empty(), PointerButton.NONE);
        ROUTER.processQueuedInput(INPUT_QUEUE);
        ROUTER.close();
        syncTextInputFocus(Minecraft.getInstance());
        FOCUS.clearFocus();
        syncTextInputFocus(Minecraft.getInstance());
        FOCUS.close();
    }
}
