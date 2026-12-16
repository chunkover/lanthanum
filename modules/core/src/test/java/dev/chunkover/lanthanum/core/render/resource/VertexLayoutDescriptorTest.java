package dev.chunkover.lanthanum.core.render.resource;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class VertexLayoutDescriptorTest {
    private static final RenderResourceId ID = RenderResourceId.parse("example:mesh_layout");

    @Test
    void describesInterleavedAttributesAcrossBindings() {
        VertexLayoutDescriptor descriptor = new VertexLayoutDescriptor(ID, List.of(
            new VertexLayoutDescriptor.Binding(0, 24, List.of(
                new VertexLayoutDescriptor.Attribute("Position", 0, 0, VertexAttributeFormat.FLOAT32X3),
                new VertexLayoutDescriptor.Attribute("Uv", 1, 12, VertexAttributeFormat.FLOAT32X2)
            )),
            new VertexLayoutDescriptor.Binding(2, 4, List.of(
                new VertexLayoutDescriptor.Attribute("Color", 2, 0, VertexAttributeFormat.UNORM8X4)
            ))
        ));

        assertEquals(2, descriptor.bindings().size());
        assertEquals(24, descriptor.bindings().getFirst().strideBytes());
        assertEquals(8, VertexAttributeFormat.FLOAT32X2.byteSize());
    }

    @Test
    void rejectsDuplicateIndicesAndOutOfStrideAttributes() {
        assertAll(
            () -> assertThrows(IllegalArgumentException.class, () -> new VertexLayoutDescriptor(ID, List.of(
                new VertexLayoutDescriptor.Binding(0, 16, List.of(
                    new VertexLayoutDescriptor.Attribute("Position", 0, 0, VertexAttributeFormat.FLOAT32X3))),
                new VertexLayoutDescriptor.Binding(0, 4, List.of(
                    new VertexLayoutDescriptor.Attribute("Color", 1, 0, VertexAttributeFormat.UNORM8X4)))
            ))),
            () -> assertThrows(IllegalArgumentException.class, () -> new VertexLayoutDescriptor(ID, List.of(
                new VertexLayoutDescriptor.Binding(0, 12, List.of(
                    new VertexLayoutDescriptor.Attribute("Position", 0, 4, VertexAttributeFormat.FLOAT32X3)))
            ))),
            () -> assertThrows(IllegalArgumentException.class, () -> new VertexLayoutDescriptor(ID, List.of(
                new VertexLayoutDescriptor.Binding(0, 16, List.of(
                    new VertexLayoutDescriptor.Attribute("Position", 0, 0, VertexAttributeFormat.FLOAT32X3),
                    new VertexLayoutDescriptor.Attribute("Normal", 0, 12, VertexAttributeFormat.FLOAT32)))
            )))
        );
    }
}
