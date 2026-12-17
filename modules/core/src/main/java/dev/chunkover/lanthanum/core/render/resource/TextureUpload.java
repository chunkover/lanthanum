package dev.chunkover.lanthanum.core.render.resource;

import java.nio.ByteBuffer;
import java.util.List;
import java.util.Objects;

/**
 * Immutable pixel upload for a rectangular region of a declared texture.
 *
 * <p>The byte layout is tightly specified by {@link TextureFormat}; row
 * padding is allowed through {@code rowStrideBytes}. The buffer is copied on
 * construction and exposed only as a read-only view, so an upload can safely
 * cross the update/extraction boundary before a backend consumes it.</p>
 *
 * <p>This value contains no GPU object and performs no graphics operation.
 * A backend must validate the target descriptor, stage the bytes as required
 * by its API, and execute the upload on its permitted thread.</p>
 */
public final class TextureUpload {
    private final RenderResourceId texture;
    private final int mipLevel;
    private final int x;
    private final int y;
    private final int width;
    private final int height;
    private final TextureFormat format;
    private final int rowStrideBytes;
    private final byte[] pixelBytes;

    public TextureUpload(RenderResourceId texture, int mipLevel, int x, int y,
                         int width, int height, TextureFormat format,
                         int rowStrideBytes, ByteBuffer pixelBytes) {
        this.texture = Objects.requireNonNull(texture, "texture");
        this.format = Objects.requireNonNull(format, "format");
        Objects.requireNonNull(pixelBytes, "pixelBytes");
        if (mipLevel < 0) throw new IllegalArgumentException("Mip level must not be negative");
        if (x < 0 || y < 0) throw new IllegalArgumentException("Upload origin must not be negative");
        if (width <= 0 || height <= 0) throw new IllegalArgumentException("Upload dimensions must be positive");

        int bytesPerPixel = bytesPerPixel(format);
        int rowBytes = Math.multiplyExact(width, bytesPerPixel);
        if (rowStrideBytes < rowBytes) {
            throw new IllegalArgumentException("Row stride must cover the complete pixel row");
        }
        int requiredBytes = Math.addExact(
            Math.multiplyExact(rowStrideBytes, height - 1), rowBytes
        );
        if (pixelBytes.remaining() != requiredBytes) {
            throw new IllegalArgumentException(
                "Pixel buffer must contain exactly " + requiredBytes + " bytes"
            );
        }

        this.mipLevel = mipLevel;
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.rowStrideBytes = rowStrideBytes;
        this.pixelBytes = new byte[requiredBytes];
        pixelBytes.slice().get(this.pixelBytes);
    }

    public RenderResourceId texture() { return texture; }
    public int mipLevel() { return mipLevel; }
    public int x() { return x; }
    public int y() { return y; }
    public int width() { return width; }
    public int height() { return height; }
    public TextureFormat format() { return format; }
    public int rowStrideBytes() { return rowStrideBytes; }


    /**
     * Appends an upload while replacing older writes to the exact same mip
     * rectangle. Partial overlaps remain ordered so replay preserves semantics.
     */
    public static void appendCompacted(List<TextureUpload> journal, TextureUpload next) {
        Objects.requireNonNull(journal, "journal");
        Objects.requireNonNull(next, "next");
        for (TextureUpload existing : journal) {
            if (!existing.texture.equals(next.texture)) {
                throw new IllegalArgumentException("Replay journal contains a different texture ID");
            }
        }
        journal.removeIf(existing -> existing.mipLevel == next.mipLevel
            && existing.x == next.x && existing.y == next.y
            && existing.width == next.width && existing.height == next.height
            && existing.format == next.format);
        journal.add(next);
    }

    /**
     * Validates this transfer against the declaration before native upload.
     */
    public void validateAgainst(TextureDescriptor descriptor) {
        Objects.requireNonNull(descriptor, "descriptor");
        if (!texture.equals(descriptor.id())) {
            throw new IllegalArgumentException("Upload target does not match texture descriptor");
        }
        if (format != descriptor.format()) {
            throw new IllegalArgumentException("Upload format does not match texture descriptor");
        }
        if (!descriptor.hasUsage(TextureUsage.COPY_DESTINATION)) {
            throw new IllegalArgumentException("Texture does not declare COPY_DESTINATION usage");
        }
        int mipLevels = descriptor.mipmapped()
            ? 32 - Integer.numberOfLeadingZeros(Math.max(descriptor.width(), descriptor.height()))
            : 1;
        if (mipLevel >= mipLevels) {
            throw new IllegalArgumentException("Mip level is outside the declared texture");
        }
        int mipWidth = Math.max(1, descriptor.width() >> mipLevel);
        int mipHeight = Math.max(1, descriptor.height() >> mipLevel);
        if ((long) x + width > mipWidth || (long) y + height > mipHeight) {
            throw new IllegalArgumentException("Upload rectangle exceeds the selected mip level");
        }
    }

    /** Returns an independent read-only view over the immutable upload bytes. */
    public ByteBuffer pixelBytes() {
        return ByteBuffer.wrap(pixelBytes).asReadOnlyBuffer();
    }

    private static int bytesPerPixel(TextureFormat format) {
        return switch (format) {
            case R8 -> 1;
            case RGBA8, DEPTH32_FLOAT -> 4;
            case RGBA16_FLOAT -> 8;
        };
    }
}
