package dev.chunkover.lanthanum.core.render.resource;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RenderResourceValidatorTest {
    private static RenderResourceId id(String value) {
        return RenderResourceId.parse("test:" + value);
    }

    @Test
    void acceptsFullyResolvedPipelineAndMaterialGraph() {
        var catalog = new RenderResourceCatalog();
        catalog.register(new ShaderDescriptor(id("vertex"), id("shaders/ui.vert"),
            ShaderDescriptor.Stage.VERTEX, "main", Map.of()));
        catalog.register(new ShaderDescriptor(id("fragment"), id("shaders/ui.frag"),
            ShaderDescriptor.Stage.FRAGMENT, "main", Map.of()));
        catalog.register(new RenderPipelineDescriptor(id("pipeline"), id("vertex"), id("fragment"),
            RenderPipelineDescriptor.PrimitiveTopology.TRIANGLES,
            RenderPipelineDescriptor.BlendMode.ALPHA,
            RenderPipelineDescriptor.DepthTest.LESS_OR_EQUAL, false,
            RenderPipelineDescriptor.CullMode.NONE));
        catalog.register(new TextureDescriptor(id("texture"), 256, 256,
            TextureFormat.RGBA8, TextureSampling.LINEAR_CLAMP, false));
        catalog.register(new MaterialDescriptor(id("material"), id("pipeline"),
            List.of(new MaterialDescriptor.TextureBinding("Sampler0", id("texture"))),
            List.of(new MaterialDescriptor.Parameter("Opacity", new MaterialValue.FloatValue(1.0)))));

        assertTrue(RenderResourceValidator.validate(catalog.snapshot()).isEmpty());
    }

    @Test
    void reportsMissingAndWrongStageReferences() {
        var catalog = new RenderResourceCatalog();
        catalog.register(new ShaderDescriptor(id("wrong_stage"), id("shader_source"),
            ShaderDescriptor.Stage.FRAGMENT, "main", Map.of()));
        catalog.register(new RenderPipelineDescriptor(id("pipeline"), id("wrong_stage"), id("missing_fragment"),
            RenderPipelineDescriptor.PrimitiveTopology.TRIANGLES,
            RenderPipelineDescriptor.BlendMode.OPAQUE,
            RenderPipelineDescriptor.DepthTest.DISABLED, false,
            RenderPipelineDescriptor.CullMode.NONE));
        catalog.register(new MaterialDescriptor(id("material"), id("missing_pipeline"),
            List.of(new MaterialDescriptor.TextureBinding("Sampler0", id("missing_texture"))),
            List.of()));

        var issues = RenderResourceValidator.validate(catalog.snapshot());
        assertEquals(4, issues.size());
        assertTrue(issues.stream().anyMatch(issue -> issue.code().equals("pipeline.shader.stage_mismatch")));
        assertTrue(issues.stream().anyMatch(issue -> issue.code().equals("pipeline.shader.missing_or_wrong_type")));
        assertTrue(issues.stream().anyMatch(issue -> issue.code().equals("material.pipeline.missing_or_wrong_type")));
        assertTrue(issues.stream().anyMatch(issue -> issue.code().equals("material.texture.missing_or_wrong_type")));
    }
}
