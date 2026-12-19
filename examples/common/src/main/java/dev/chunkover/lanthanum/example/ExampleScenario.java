package dev.chunkover.lanthanum.example;

import dev.chunkover.lanthanum.LanthanumCommon;
import dev.chunkover.lanthanum.core.geometry.Bounds2;
import dev.chunkover.lanthanum.core.math.Quaternion;
import dev.chunkover.lanthanum.core.math.Transform3;
import dev.chunkover.lanthanum.core.math.Vec3;
import dev.chunkover.lanthanum.core.runtime.SpatialInstance;
import dev.chunkover.lanthanum.core.scene.SpatialNode;
import dev.chunkover.lanthanum.core.ui.UiElement;
import dev.chunkover.lanthanum.core.ui.event.UiEventType;
import dev.chunkover.lanthanum.core.ui.render.ColorRgba;
import dev.chunkover.lanthanum.core.ui.render.FillRectCommand;
import dev.chunkover.lanthanum.core.ui.render.TextAlignment;
import dev.chunkover.lanthanum.core.ui.render.TextCommand;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/** Shared in-game smoke scenario implemented solely with public Lanthanum APIs. */
public final class ExampleScenario implements AutoCloseable {
    private static final AtomicBoolean ACTIVE = new AtomicBoolean();

    private final SpatialInstance instance;
    private final UiElement root;
    private final AtomicInteger clicks = new AtomicInteger();

    private ExampleScenario() {
        instance = LanthanumCommon.clientRuntime().createInstance(context ->
            context.cameraTransform().map(camera -> camera.combine(new Transform3(
                new Vec3(0.0, 0.0, -2.0), Quaternion.IDENTITY, Vec3.ONE
            )))
        );

        root = new UiElement()
            .setBounds(new Bounds2(0.0, 0.0, 320.0, 180.0))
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
            });

        root.addChild(counterButton).addChild(focusTarget);
        root.layoutTree();

        SpatialNode surface = instance.scene().root();
        surface.setSurfaceBounds(new Bounds2(0.0, 0.0, 1.6, 0.9));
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
    }
}
