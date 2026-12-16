package dev.chunkover.lanthanum.core.render.resource;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class VertexLayoutValidationTest {
    private static RenderResourceId id(String value) {
        return RenderResourceId.parse("test:" + value);
    }

    @Test
    void validatesPipelineVertexLayoutReference() {
        var catalog = new RenderResourceCatalog();
        catalog.register(new ShaderDescriptor(id("vertex"), id("vertex_source"),
            ShaderDescriptor.Stage.VERTEX, "main", Map.of()));
        catalog.register(new ShaderDescriptor(id("fragment"), id("fragment_source"),
            ShaderDescriptor.Stage.FRAGMENT, "main", Map.of()));
        catalog.register(new VertexLayoutDescriptor(id("layout"), List.of(
            new VertexLayoutDescriptor.Binding(0, 12, List.of(
                new VertexLayoutDescriptor.Attribute("Position", 0, 0, VertexAttributeFormat.FLOAT32X3)
            ))
        )));
        catalog.register(new RenderPipelineDescriptor(id("pipeline"), id("vertex"), id("fragment"),
            RenderPipelineDescriptor.PrimitiveTopology.TRIANGLES,
            RenderPipelineDescriptor.BlendMode.OPAQUE,
            RenderPipelineDescriptor.DepthTest.DISABLED, false,
            RenderPipelineDescriptor.CullMode.NONE, Optional.of(id("layout"))));

        assertTrue(RenderResourceValidator.validate(catalog.snapshot()).isEmpty());
    }

    @Test
    void reportsMissingVertexLayout() {
        var catalog = new RenderResourceCatalog();
        catalog.register(new ShaderDescriptor(id("vertex"), id("vertex_source"),
            ShaderDescriptor.Stage.VERTEX, "main", Map.of()));
        catalog.register(new ShaderDescriptor(id("fragment"), id("fragment_source"),
            ShaderDescriptor.Stage.FRAGMENT, "main", Map.of()));
        catalog.register(new RenderPipelineDescriptor(id("pipeline"), id("vertex"), id("fragment"),
            RenderPipelineDescriptor.PrimitiveTopology.TRIANGLES,
            RenderPipelineDescriptor.BlendMode.OPAQUE,
            RenderPipelineDescriptor.DepthTest.DISABLED, false,
            RenderPipelineDescriptor.CullMode.NONE, Optional.of(id("absent"))));

        assertTrue(RenderResourceValidator.validate(catalog.snapshot()).stream()
            .anyMatch(issue -> issue.code().equals("pipeline.vertex_layout.missing_or_wrong_type")));
    }
}
