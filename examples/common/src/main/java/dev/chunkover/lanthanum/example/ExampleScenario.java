package dev.chunkover.lanthanum.example;

import dev.chunkover.lanthanum.LanthanumCommon;
import dev.chunkover.lanthanum.core.geometry.Bounds2;
import dev.chunkover.lanthanum.core.math.Quaternion;
import dev.chunkover.lanthanum.core.math.Transform3;
import dev.chunkover.lanthanum.core.math.Vec3;
import dev.chunkover.lanthanum.core.runtime.SpatialInstance;
import dev.chunkover.lanthanum.core.scene.SpatialNode;
import dev.chunkover.lanthanum.core.ui.UiElement;
import dev.chunkover.lanthanum.core.ui.event.PointerEventData;
import dev.chunkover.lanthanum.core.ui.event.TextInputEventData;
import dev.chunkover.lanthanum.core.ui.event.UiEventType;
import dev.chunkover.lanthanum.core.ui.render.ColorRgba;
import dev.chunkover.lanthanum.core.ui.render.CustomGeometryCommand;
import dev.chunkover.lanthanum.core.ui.render.FillRectCommand;
import dev.chunkover.lanthanum.core.ui.render.TextAlignment;
import dev.chunkover.lanthanum.core.ui.render.TextCommand;
import dev.chunkover.lanthanum.core.ui.render.UiMeshVertex;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/** Shared in-game smoke scenario implemented solely with public Lanthanum APIs. */
public final class ExampleScenario implements AutoCloseable {
    private static final AtomicBoolean ACTIVE = new AtomicBoolean();

    private final SpatialInstance instance;
    private final SpatialNode surface;
    private final UiElement root;
    private final UiElement replacementRoot;
    private final AtomicInteger clicks = new AtomicInteger();
    private final AtomicReference<String> committedText = new AtomicReference<>("");
    private final AtomicReference<String> composingText = new AtomicReference<>("");
    private final AtomicInteger scrollSteps = new AtomicInteger();
    private final AtomicInteger dragStarts = new AtomicInteger();
    private final AtomicInteger dragMoves = new AtomicInteger();
    private final AtomicInteger dragEnds = new AtomicInteger();
    private final AtomicInteger dragCancels = new AtomicInteger();
    private final AtomicInteger replacementCancels = new AtomicInteger();

    private ExampleScenario() {
        instance = LanthanumCommon.clientRuntime().createInstance(context ->
            context.cameraTransform().map(camera -> camera.combine(new Transform3(
                new Vec3(0.0, 0.0, -2.0), Quaternion.IDENTITY, Vec3.ONE
            )))
        );

        root = new UiElement()
            .setBounds(new Bounds2(0.0, 0.0, 320.0, 260.0))
            .setVisual((id, bounds, output) -> {
                output.accept(new FillRectCommand(
                    id, bounds, new ColorRgba(0.035, 0.055, 0.085, 0.94), 8.0
                ));
                output.accept(new TextCommand(
                    id, new Bounds2(16.0, 12.0, 304.0, 38.0),
                    "Lanthanum Loader Example", 18.0,
                    new ColorRgba(0.45, 0.86, 1.0, 1.0), TextAlignment.START
                ));
                output.accept(new TextCommand(
                    id, new Bounds2(16.0, 42.0, 304.0, 62.0),
                    "Shared scenario: Fabric + NeoForge", 11.0,
                    new ColorRgba(0.78, 0.84, 0.91, 1.0), TextAlignment.START
                ));
            });

        UiElement counterButton = new UiElement()
            .setBounds(new Bounds2(16.0, 78.0, 154.0, 126.0))
            .setFocusable(true)
            .setVisual((id, bounds, output) -> {
                output.accept(new FillRectCommand(
                    id, bounds, new ColorRgba(0.08, 0.34, 0.48, 1.0), 5.0
                ));
                output.accept(new TextCommand(
                    id, bounds, "Click count: " + clicks.get(), 13.0,
                    ColorRgba.WHITE, TextAlignment.CENTER
                ));
            });
        counterButton.addEventListener(
            UiEventType.CLICK, false, event -> clicks.incrementAndGet()
        );

        UiElement focusTarget = new UiElement()
            .setBounds(new Bounds2(170.0, 78.0, 304.0, 126.0))
            .setFocusable(true)
            .setVisual((id, bounds, output) -> {
                output.accept(new FillRectCommand(
                    id, bounds, new ColorRgba(0.20, 0.24, 0.34, 1.0), 5.0
                ));
                output.accept(new TextCommand(
                    id, bounds, "Focus target (Tab)", 13.0,
                    ColorRgba.WHITE, TextAlignment.CENTER
                ));
                output.accept(new CustomGeometryCommand(
                    id, bounds,
                    java.util.List.of(
                        new UiMeshVertex(bounds.maxX() - 18.0, bounds.minY() + 8.0),
                        new UiMeshVertex(bounds.maxX() - 8.0, bounds.minY() + 8.0),
                        new UiMeshVertex(bounds.maxX() - 13.0, bounds.minY() + 18.0)
                    ),
                    java.util.List.of(0, 1, 2),
                    new ColorRgba(0.45, 0.86, 1.0, 1.0)
                ));
            });

        UiElement textInput = new UiElement()
            .setBounds(new Bounds2(16.0, 136.0, 304.0, 168.0))
            .setFocusable(true)
            .setAcceptsTextInput(true)
            .setVisual((id, bounds, output) -> {
                output.accept(new FillRectCommand(
                    id, bounds, new ColorRgba(0.12, 0.15, 0.22, 1.0), 5.0
                ));
                String committed = committedText.get();
                String composing = composingText.get();
                String shown = committed.isEmpty() ? "Type here (Latin / IME)" : committed;
                if (!composing.isEmpty()) shown += "  [" + composing + "]";
                output.accept(new TextCommand(
                    id, bounds, shown, 12.0,
                    new ColorRgba(0.88, 0.91, 0.96, 1.0), TextAlignment.START
                ));
            });
        textInput.addEventListener(UiEventType.TEXT_INPUT, false, event -> {
            if (!(event.payload() instanceof TextInputEventData input)) return;
            switch (input.type()) {
                case COMPOSITION_UPDATE -> composingText.set(input.text());
                case COMMIT -> {
                    committedText.updateAndGet(current -> current + input.text());
                    composingText.set("");
                }
                case CANCEL -> composingText.set("");
            }
        });

        UiElement scrollTarget = new UiElement()
            .setBounds(new Bounds2(170.0, 136.0, 304.0, 168.0))
            .setVisual((id, bounds, output) -> {
                output.accept(new FillRectCommand(
                    id, bounds, new ColorRgba(0.16, 0.22, 0.30, 1.0), 5.0
                ));
                output.accept(new TextCommand(
                    id, bounds, "Scroll: " + scrollSteps.get(), 12.0,
                    ColorRgba.WHITE, TextAlignment.CENTER
                ));
            });
        scrollTarget.addEventListener(UiEventType.SCROLL, false, event -> {
            if (!(event.payload() instanceof PointerEventData pointer)) return;
            int delta = pointer.scrollY() > 0.0 ? 1 : pointer.scrollY() < 0.0 ? -1 : 0;
            scrollSteps.updateAndGet(current -> Math.max(-99, Math.min(99, current + delta)));
        });

        UiElement dragTarget = new UiElement()
            .setBounds(new Bounds2(16.0, 184.0, 304.0, 212.0))
            .setVisual((id, bounds, output) -> {
                output.accept(new FillRectCommand(
                    id, bounds, new ColorRgba(0.24, 0.18, 0.12, 1.0), 5.0
                ));
                output.accept(new TextCommand(
                    id, bounds,
                    "Drag: start " + dragStarts.get() + " / move " + dragMoves.get()
                        + " / end " + dragEnds.get() + " / cancel " + dragCancels.get(),
                    10.0, ColorRgba.WHITE, TextAlignment.CENTER
                ));
            });
        dragTarget.addEventListener(UiEventType.DRAG_START, false, event -> {
            if (event.payload() instanceof PointerEventData) dragStarts.incrementAndGet();
        });
        dragTarget.addEventListener(UiEventType.DRAG_MOVE, false, event -> {
            if (event.payload() instanceof PointerEventData) dragMoves.incrementAndGet();
        });
        dragTarget.addEventListener(UiEventType.DRAG_END, false, event -> {
            if (event.payload() instanceof PointerEventData) dragEnds.incrementAndGet();
        });
        dragTarget.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            if (event.payload() instanceof PointerEventData) dragCancels.incrementAndGet();
        });

        surface = instance.scene().root();
        surface.setSurfaceBounds(new Bounds2(0.0, 0.0, 1.6, 1.3));

        replacementRoot = new UiElement()
            .setBounds(new Bounds2(0.0, 0.0, 320.0, 260.0))
            .setVisual((id, bounds, output) -> {
                output.accept(new FillRectCommand(
                    id, bounds, new ColorRgba(0.035, 0.075, 0.065, 0.96), 8.0
                ));
                output.accept(new TextCommand(
                    id, new Bounds2(16.0, 28.0, 304.0, 74.0),
                    "UI root replaced", 20.0,
                    new ColorRgba(0.55, 1.0, 0.72, 1.0), TextAlignment.CENTER
                ));
                output.accept(new TextCommand(
                    id, new Bounds2(16.0, 82.0, 304.0, 112.0),
                    "Pointer cancellation count: " + replacementCancels.get(),
                    12.0, ColorRgba.WHITE, TextAlignment.CENTER
                ));
            });
        UiElement restoreControl = new UiElement()
            .setBounds(new Bounds2(16.0, 132.0, 304.0, 184.0))
            .setFocusable(true)
            .setVisual((id, bounds, output) -> {
                output.accept(new FillRectCommand(
                    id, bounds, new ColorRgba(0.08, 0.34, 0.48, 1.0), 5.0
                ));
                output.accept(new TextCommand(
                    id, bounds, "Restore original UI", 14.0,
                    ColorRgba.WHITE, TextAlignment.CENTER
                ));
            });
        restoreControl.addEventListener(UiEventType.CLICK, false, event -> surface.setUiRoot(root));
        replacementRoot.addChild(restoreControl);

        UiElement replaceControl = new UiElement()
            .setBounds(new Bounds2(16.0, 224.0, 304.0, 252.0))
            .setFocusable(true)
            .setVisual((id, bounds, output) -> {
                output.accept(new FillRectCommand(
                    id, bounds, new ColorRgba(0.30, 0.22, 0.10, 1.0), 5.0
                ));
                output.accept(new TextCommand(
                    id, bounds, "Replace UI root (cancel active press)", 11.0,
                    ColorRgba.WHITE, TextAlignment.CENTER
                ));
            });
        replaceControl.addEventListener(UiEventType.POINTER_CANCEL, false, event -> {
            if (event.payload() instanceof PointerEventData) replacementCancels.incrementAndGet();
        });
        replaceControl.addEventListener(UiEventType.POINTER_DOWN, false, event -> surface.setUiRoot(replacementRoot));

        root.addChild(counterButton).addChild(focusTarget).addChild(textInput)
            .addChild(scrollTarget).addChild(dragTarget).addChild(replaceControl);
        root.layoutTree();
        replacementRoot.layoutTree();
        surface.setUiRoot(root);
    }

    public static ExampleScenario start() {
        if (!ACTIVE.compareAndSet(false, true)) {
            throw new IllegalStateException("Example scenario is already active");
        }
        try {
            return new ExampleScenario();
        } catch (RuntimeException | Error failure) {
            ACTIVE.set(false);
            throw failure;
        }
    }

    @Override
    public void close() {
        if (!ACTIVE.compareAndSet(true, false)) return;
        LanthanumCommon.clientRuntime().removeInstance(instance);
        root.close();
        replacementRoot.close();
    }
}
