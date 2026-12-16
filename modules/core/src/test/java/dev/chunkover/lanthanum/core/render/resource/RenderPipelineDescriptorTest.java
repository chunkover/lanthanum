package dev.chunkover.lanthanum.core.render.resource;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RenderPipelineDescriptorTest {
    @Test
    void storesBackendNeutralPipelineIntent() {
        var descriptor = new RenderPipelineDescriptor(
            RenderResourceId.parse("example:spatial_ui"),
            RenderResourceId.parse("example:spatial_ui_vertex"),
            RenderResourceId.parse("example:spatial_ui_fragment"),
            RenderPipelineDescriptor.PrimitiveTopology.TRIANGLES,
            RenderPipelineDescriptor.BlendMode.ALPHA,
            RenderPipelineDescriptor.DepthTest.LESS_OR_EQUAL,
            true,
            RenderPipelineDescriptor.CullMode.NONE
        );

        assertEquals("example:spatial_ui", descriptor.id().toString());
        assertEquals(RenderPipelineDescriptor.PrimitiveTopology.TRIANGLES, descriptor.topology());
        assertEquals(RenderPipelineDescriptor.BlendMode.ALPHA, descriptor.blendMode());
        assertEquals(RenderPipelineDescriptor.DepthTest.LESS_OR_EQUAL, descriptor.depthTest());
        assertTrue(descriptor.depthWrite());
        assertEquals(RenderPipelineDescriptor.CullMode.NONE, descriptor.cullMode());
    }

    @Test
    void rejectsMissingPipelineProperties() {
        var id = RenderResourceId.parse("example:pipeline");
        var shader = RenderResourceId.parse("example:shader");
        assertThrows(NullPointerException.class, () -> new RenderPipelineDescriptor(
            id, shader, shader, null, RenderPipelineDescriptor.BlendMode.OPAQUE,
            RenderPipelineDescriptor.DepthTest.DISABLED, false,
            RenderPipelineDescriptor.CullMode.NONE
        ));
    }
}
