package dev.chunkover.lanthanum.core.ui.widget;

import dev.chunkover.lanthanum.core.geometry.Bounds2;
import dev.chunkover.lanthanum.core.ui.UiElement;
import dev.chunkover.lanthanum.core.ui.render.ColorRgba;
import dev.chunkover.lanthanum.core.ui.render.CustomGeometryCommand;
import dev.chunkover.lanthanum.core.ui.render.FillRectCommand;
import dev.chunkover.lanthanum.core.ui.render.StrokeRectCommand;
import dev.chunkover.lanthanum.core.ui.render.TextCommand;
import dev.chunkover.lanthanum.core.ui.render.UiPoint;
import dev.chunkover.lanthanum.core.ui.render.UiRenderExtractor;
import dev.chunkover.lanthanum.core.ui.render.UiRenderList;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class UiCalloutTest {
    @Test
    void extractsConnectorCardAndTextAsBackendNeutralCommands() {
        UiElement root = new UiElement()
            .setBounds(new Bounds2(0, 0, 240, 160))
            .setHitTestEnabled(false);
        UiCallout callout = UiCallout.builder(
                new Bounds2(100, 40, 220, 120), new UiPoint(32, 18))
            .title("Power")
            .description("Output is stable")
            .build();
        root.addChild(callout);

        UiRenderList frame = new UiRenderExtractor().extract(root);

        assertEquals(5, frame.commands().size());
        assertInstanceOf(CustomGeometryCommand.class, frame.commands().get(0));
        assertInstanceOf(FillRectCommand.class, frame.commands().get(1));
        assertInstanceOf(StrokeRectCommand.class, frame.commands().get(2));
        assertInstanceOf(TextCommand.class, frame.commands().get(3));
        assertInstanceOf(TextCommand.class, frame.commands().get(4));
        CustomGeometryCommand connector = (CustomGeometryCommand) frame.commands().get(0);
        assertTrue(connector.bounds().minX() < 100);
        assertTrue(connector.bounds().minY() < 40);
        root.close();
    }

    @Test
    void omitsConnectorWhenAnchorIsInsideCardAndSupportsStyleChanges() {
        UiElement root = new UiElement()
            .setBounds(new Bounds2(0, 0, 160, 100))
            .setHitTestEnabled(false);
        UiCallout callout = UiCallout.builder(
                new Bounds2(20, 20, 140, 80), new UiPoint(80, 50))
            .title("Status")
            .connector(ColorRgba.WHITE, 2.0)
            .border(ColorRgba.WHITE, 0.0)
            .build();
        callout.setConnectorColor(new ColorRgba(1, 0, 0, 1)).setConnectorThickness(3.0);
        root.addChild(callout);

        UiRenderList frame = new UiRenderExtractor().extract(root);

        assertEquals(2, frame.commands().size());
        assertInstanceOf(FillRectCommand.class, frame.commands().get(0));
        assertInstanceOf(TextCommand.class, frame.commands().get(1));
        root.close();
    }

    @Test
    void rejectsInvalidBuilderValues() {
        assertThrows(NullPointerException.class,
            () -> UiCallout.builder(null, new UiPoint(0, 0)));
        assertThrows(IllegalArgumentException.class,
            () -> UiCallout.builder(new Bounds2(0, 0, 10, 10), new UiPoint(0, 0))
                .connector(ColorRgba.WHITE, 0));
        assertThrows(IllegalArgumentException.class,
            () -> UiCallout.builder(new Bounds2(0, 0, 10, 10), new UiPoint(0, 0))
                .padding(-1));
    }
}
