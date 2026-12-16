package dev.chunkover.lanthanum.core.render.resource;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MaterialDescriptorTest {
    @Test
    void storesImmutableTextureAndTypedParameterBindings() {
        var textures = List.of(new MaterialDescriptor.TextureBinding(
            "Sampler0", RenderResourceId.parse("example:surface")
        ));
        var parameters = List.of(
            new MaterialDescriptor.Parameter("Opacity", new MaterialValue.FloatValue(0.75)),
            new MaterialDescriptor.Parameter("Tint", new MaterialValue.VectorValue(List.of(1.0, 0.5, 0.25, 1.0))),
            new MaterialDescriptor.Parameter("Enabled", new MaterialValue.BooleanValue(true)),
            new MaterialDescriptor.Parameter("Mode", new MaterialValue.IntegerValue(2))
        );

        var material = new MaterialDescriptor(
            RenderResourceId.parse("example:surface_material"),
            RenderResourceId.parse("example:surface_pipeline"),
            textures,
            parameters
        );

        assertEquals("example:surface_pipeline", material.pipeline().toString());
        assertEquals("example:surface", material.textures().getFirst().texture().toString());
        assertEquals(4, material.parameters().size());
        assertThrows(UnsupportedOperationException.class,
            () -> material.textures().add(textures.getFirst()));
        assertThrows(UnsupportedOperationException.class,
            () -> material.parameters().clear());
    }

    @Test
    void rejectsDuplicateTextureSlotsAndParameterNames() {
        var texture = RenderResourceId.parse("example:texture");
        var id = RenderResourceId.parse("example:material");
        var pipeline = RenderResourceId.parse("example:pipeline");

        assertThrows(IllegalArgumentException.class, () -> new MaterialDescriptor(
            id, pipeline,
            List.of(new MaterialDescriptor.TextureBinding("Sampler0", texture),
                new MaterialDescriptor.TextureBinding("Sampler0", texture)),
            List.of()
        ));
        assertThrows(IllegalArgumentException.class, () -> new MaterialDescriptor(
            id, pipeline, List.of(),
            List.of(new MaterialDescriptor.Parameter("Opacity", new MaterialValue.FloatValue(1)),
                new MaterialDescriptor.Parameter("Opacity", new MaterialValue.FloatValue(0.5)))
        ));
    }

    @Test
    void rejectsInvalidShaderValuesAndNames() {
        assertThrows(IllegalArgumentException.class, () -> new MaterialValue.FloatValue(Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> new MaterialValue.VectorValue(List.of(1.0)));
        assertThrows(IllegalArgumentException.class, () -> new MaterialValue.Matrix4Value(List.of(1.0)));
        assertThrows(IllegalArgumentException.class, () ->
            new MaterialDescriptor.TextureBinding("not a slot", RenderResourceId.parse("example:t")));
    }
}
