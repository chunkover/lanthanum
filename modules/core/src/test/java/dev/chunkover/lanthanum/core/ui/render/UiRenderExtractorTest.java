package dev.chunkover.lanthanum.core.ui.render;

import dev.chunkover.lanthanum.core.geometry.Bounds2;
import dev.chunkover.lanthanum.core.ui.UiElement;
import dev.chunkover.lanthanum.core.ui.widget.UiButton;
import dev.chunkover.lanthanum.core.ui.widget.UiPanel;
import dev.chunkover.lanthanum.core.ui.widget.UiImage;
import dev.chunkover.lanthanum.core.ui.widget.UiText;
import dev.chunkover.lanthanum.core.ui.layout.Size2;
import dev.chunkover.lanthanum.core.ui.event.UiEvent;
import dev.chunkover.lanthanum.core.ui.event.UiEventDispatcher;
import dev.chunkover.lanthanum.core.ui.event.UiEventType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class UiRenderExtractorTest {
    private final UiRenderExtractor extractor = new UiRenderExtractor();

    @Test
    void extractsParentFirstCommandsInAbsoluteRootCoordinates() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 200, 100));
        UiPanel panel = new UiPanel(
            new Size2(180, 80), new ColorRgba(0.1, 0.1, 0.1, 0.8), 8
        );
        panel.setBounds(new Bounds2(10, 10, 190, 90));
        UiButton button = new UiButton("Open", new Size2(60, 30));
        button.setBounds(new Bounds2(20, 20, 80, 50));
        root.addChild(panel);
        panel.addChild(button);

        UiRenderList renderList = extractor.extract(root);

        assertEquals(3, renderList.size());
        FillRectCommand panelFill = (FillRectCommand) renderList.commands().get(0);
        FillRectCommand buttonFill = (FillRectCommand) renderList.commands().get(1);
        TextCommand buttonText = (TextCommand) renderList.commands().get(2);
        assertEquals(new Bounds2(10, 10, 190, 90), panelFill.bounds());
        assertEquals(new Bounds2(30, 30, 90, 60), buttonFill.bounds());
        assertEquals(buttonFill.bounds(), buttonText.bounds());
        assertEquals("Open", buttonText.text());
        root.close();
    }

    @Test
    void skipsHiddenSubtreesAndAllowsCustomVisuals() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        UiText text = new UiText("visible", new Size2(80, 20), 12, ColorRgba.WHITE);
        text.setBounds(new Bounds2(0, 0, 80, 20));
        UiElement hidden = new UiElement().setVisible(false);
        hidden.setVisual((id, bounds, output) -> output.accept(
            new FillRectCommand(id, bounds, ColorRgba.BLACK, 0)
        ));
        root.addChild(text).addChild(hidden);

        UiRenderList renderList = extractor.extract(root);
        assertEquals(1, renderList.size());
        assertInstanceOf(TextCommand.class, renderList.commands().get(0));
        root.close();
    }

    @Test
    void renderListCommandsAreImmutable() {
        UiPanel panel = new UiPanel(new Size2(20, 20), ColorRgba.BLACK, 0);
        UiRenderList list = extractor.extract(panel);
        assertThrows(UnsupportedOperationException.class,
            () -> list.commands().clear());
        panel.close();
    }

    @Test
    void buttonClickCallbackRunsThroughEventDispatcher() {
        UiButton button = new UiButton("Activate", new Size2(100, 30));
        int[] clicks = {0};
        button.setOnClick(() -> clicks[0]++);

        new UiEventDispatcher().dispatch(button, new UiEvent(UiEventType.CLICK));

        assertEquals(1, clicks[0]);
        assertTrue(button.isFocusable());
        button.close();
    }

    @Test
    void panelEmitsBorderAfterItsBackground() {
        UiPanel panel = new UiPanel(new Size2(80, 40), ColorRgba.BLACK, 6);
        ColorRgba border = new ColorRgba(0.8, 0.7, 0.6, 1);
        panel.setBounds(new Bounds2(0, 0, 80, 40));
        panel.setBorder(border, 2.5);

        UiRenderList list = extractor.extract(panel);
        assertEquals(2, list.size());
        assertInstanceOf(FillRectCommand.class, list.commands().get(0));
        StrokeRectCommand stroke = assertInstanceOf(StrokeRectCommand.class,
            list.commands().get(1));
        assertEquals(border, stroke.color());
        assertEquals(2.5, stroke.thickness());
        panel.setBorder(ColorRgba.TRANSPARENT, 0);
        assertEquals(1, extractor.extract(panel).size());
        panel.close();
    }

    @Test
    void imageComponentEmitsResourceReference() {
        UiElement root = new UiElement().setBounds(new Bounds2(0, 0, 100, 100));
        UiImage image = new UiImage("lanthanum:textures/example.png", new Size2(32, 32));
        image.setBounds(new Bounds2(5, 5, 37, 37));
        root.addChild(image);

        UiRenderList list = extractor.extract(root);
        assertEquals(1, list.size());
        ImageCommand command = assertInstanceOf(ImageCommand.class, list.commands().get(0));
        assertEquals(dev.chunkover.lanthanum.core.render.resource.RenderResourceId.parse("lanthanum:textures/example.png"), command.resourceId());
        assertEquals(new Bounds2(5, 5, 37, 37), command.bounds());
        root.close();
    }

    @Test
    void widgetStyleChangesAreReflectedInSubsequentExtraction() {
        UiPanel panel = new UiPanel(
            new Size2(100, 40), ColorRgba.BLACK, 0
        );
        panel.setBounds(new Bounds2(0, 0, 100, 40));

        ColorRgba replacement = new ColorRgba(0.2, 0.3, 0.4, 1);
        panel.setBackground(replacement);
        FillRectCommand command = (FillRectCommand) extractor.extract(panel)
            .commands().get(0);

        assertEquals(replacement, command.color());
        panel.close();
    }
}
