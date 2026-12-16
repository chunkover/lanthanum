package dev.chunkover.lanthanum.core.render.resource;

/**
 * Scalar/vector storage formats for custom vertex attributes.
 *
 * <p>Sizes and alignments are byte-based and backend-neutral. A loader may
 * expose additional native formats through its custom pipeline extension.</p>
 */
public enum VertexAttributeFormat {
    FLOAT32(4, 4),
    FLOAT32X2(8, 4),
    FLOAT32X3(12, 4),
    FLOAT32X4(16, 4),
    SINT32(4, 4),
    SINT32X2(8, 4),
    SINT32X3(12, 4),
    SINT32X4(16, 4),
    UINT32(4, 4),
    UINT32X2(8, 4),
    UINT32X3(12, 4),
    UINT32X4(16, 4),
    FLOAT16X2(4, 2),
    FLOAT16X4(8, 2),
    SINT16X2(4, 2),
    SINT16X4(8, 2),
    UINT16X2(4, 2),
    UINT16X4(8, 2),
    SNORM16X2(4, 2),
    SNORM16X4(8, 2),
    UNORM16X2(4, 2),
    UNORM16X4(8, 2),
    SINT8X2(2, 1),
    SINT8X4(4, 1),
    UINT8X2(2, 1),
    UINT8X4(4, 1),
    SNORM8X2(2, 1),
    SNORM8X4(4, 1),
    UNORM8X2(2, 1),
    UNORM8X4(4, 1);

    private final int byteSize;
    private final int alignment;

    VertexAttributeFormat(int byteSize, int alignment) {
        this.byteSize = byteSize;
        this.alignment = alignment;
    }

    public int byteSize() { return byteSize; }
    public int alignment() { return alignment; }
}
