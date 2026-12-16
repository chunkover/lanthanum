package dev.chunkover.lanthanum.core.render.resource;

import org.junit.jupiter.api.Test;

import java.nio.ByteOrder;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MaterialUniformBlockTest {
    @Test
    void packsStd140CompatibleOffsetsAndValues() {
        var material = new MaterialDescriptor(
            RenderResourceId.parse("example:material"),
            RenderResourceId.parse("example:pipeline"),
            List.of(),
            List.of(
                new MaterialDescriptor.Parameter("opacity", new MaterialValue.FloatValue(0.5)),
                new MaterialDescriptor.Parameter("direction", new MaterialValue.VectorValue(List.of(1.0, 2.0, 3.0))),
                new MaterialDescriptor.Parameter("enabled", new MaterialValue.BooleanValue(true)),
                new MaterialDescriptor.Parameter("transform", new MaterialValue.Matrix4Value(
                    java.util.stream.IntStream.rangeClosed(1, 16).mapToObj(i -> (double) i).toList()))
            )
        );

        var block = MaterialUniformBlock.pack(material);
        var bytes = block.data().order(ByteOrder.nativeOrder());
        assertEquals(0, block.offsetOf("opacity"));
        assertEquals(16, block.offsetOf("direction"));
        assertEquals(28, block.offsetOf("enabled"));
        assertEquals(32, block.offsetOf("transform"));
        assertEquals(96, block.sizeBytes());
        assertEquals(0.5f, bytes.getFloat(0));
        assertEquals(1.0f, bytes.getFloat(16));
        assertEquals(3.0f, bytes.getFloat(24));
        assertEquals(1, bytes.getInt(28));
        assertEquals(16.0f, bytes.getFloat(92));
        assertThrows(UnsupportedOperationException.class, () -> block.offsets().put("x", 0));
    }

    @Test
    void alignsVec2AndVec4AndRoundsBlockSize() {
        var material = new MaterialDescriptor(
            RenderResourceId.parse("example:material"),
            RenderResourceId.parse("example:pipeline"),
            List.of(),
            List.of(
                new MaterialDescriptor.Parameter("a", new MaterialValue.FloatValue(1)),
                new MaterialDescriptor.Parameter("b", new MaterialValue.VectorValue(List.of(1.0, 2.0))),
                new MaterialDescriptor.Parameter("c", new MaterialValue.VectorValue(List.of(1.0, 2.0, 3.0, 4.0)))
            )
        );
        var block = MaterialUniformBlock.pack(material);
        assertEquals(0, block.offsetOf("a"));
        assertEquals(8, block.offsetOf("b"));
        assertEquals(16, block.offsetOf("c"));
        assertEquals(32, block.sizeBytes());
    }

    @Test
    void rejectsValuesThatCannotBeRepresentedByShaderFloatOrInteger() {
        var floatMaterial = material(new MaterialValue.FloatValue(Double.MAX_VALUE));
        var intMaterial = material(new MaterialValue.IntegerValue(Long.MAX_VALUE));
        assertThrows(IllegalArgumentException.class, () -> MaterialUniformBlock.pack(floatMaterial));
        assertThrows(ArithmeticException.class, () -> MaterialUniformBlock.pack(intMaterial));
        assertThrows(IllegalArgumentException.class, () -> MaterialUniformBlock.pack(
            new MaterialDescriptor(RenderResourceId.parse("example:empty"),
                RenderResourceId.parse("example:pipeline"), List.of(), List.of())));
    }

    private static MaterialDescriptor material(MaterialValue value) {
        return new MaterialDescriptor(RenderResourceId.parse("example:material"),
            RenderResourceId.parse("example:pipeline"), List.of(),
            List.of(new MaterialDescriptor.Parameter("value", value)));
    }
}
