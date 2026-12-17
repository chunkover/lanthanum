package dev.chunkover.lanthanum.core.render.resource;

import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.assertEquals;

class RenderResourceDependencyGraphTest {
    private static RenderResourceId id(String value) {
        return RenderResourceId.parse("test:" + value);
    }

    @Test
    void findsTransitiveConsumersInCatalogOrder() {
        var catalog = new RenderResourceCatalog();
        catalog.register(new ShaderDescriptor(id("vertex"), id("src/vertex"),
            ShaderDescriptor.Stage.VERTEX, "main", Map.of()));
        catalog.register(new ShaderDescriptor(id("fragment"), id("src/fragment"),
            ShaderDescriptor.Stage.FRAGMENT, "main", Map.of()));
        catalog.register(new RenderPipelineDescriptor(id("pipeline"), id("vertex"), id("fragment"),
            RenderPipelineDescriptor.PrimitiveTopology.TRIANGLES,
            RenderPipelineDescriptor.BlendMode.ALPHA,
            RenderPipelineDescriptor.DepthTest.DISABLED, false,
            RenderPipelineDescriptor.CullMode.NONE));
        catalog.register(new TextureDescriptor(id("texture"), 8, 8,
            TextureFormat.RGBA8, TextureSampling.LINEAR_CLAMP, false));
        catalog.register(new MaterialDescriptor(id("material"), id("pipeline"),
            List.of(new MaterialDescriptor.TextureBinding("Sampler0", id("texture"))), List.of()));
        var previous = catalog.snapshot();
        var graph = RenderResourceDependencyGraph.from(previous);
        var nextDescriptors = previous.descriptors().stream().map(value -> {
            if (value.id().equals(id("vertex"))) {
                return (RenderResourceDescriptor) new ShaderDescriptor(id("vertex"), id("src/vertex-v2"),
                    ShaderDescriptor.Stage.VERTEX, "main", Map.of());
            }
            return value;
        }).toList();
        var current = new RenderResourceCatalog.Snapshot(previous.revision() + 1, nextDescriptors);
        var delta = RenderResourceDelta.between(previous, current);
        assertEquals(List.of(id("pipeline")), graph.dependentsOf(id("vertex")));
        assertEquals(List.of(id("pipeline"), id("material")), graph.affectedDependents(delta));
    }

    @Test
    void includesDependentsOfRemovedResources() {
        var catalog = new RenderResourceCatalog();
        catalog.register(new TextureDescriptor(id("texture"), 8, 8,
            TextureFormat.RGBA8, TextureSampling.LINEAR_CLAMP, false));
        catalog.register(new MaterialDescriptor(id("material"), id("pipeline"),
            List.of(new MaterialDescriptor.TextureBinding("Sampler0", id("texture"))), List.of()));
        var previous = catalog.snapshot();
        var current = new RenderResourceCatalog.Snapshot(previous.revision() + 1,
            List.of(previous.descriptors().get(1)));
        var delta = RenderResourceDelta.between(previous, current);
        assertEquals(List.of(id("material")),
            RenderResourceDependencyGraph.from(previous).affectedDependents(delta));
    }
}