package dev.chunkover.lanthanum.api.client.render;

import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TexelFormat;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceId;
import dev.chunkover.lanthanum.core.render.resource.TextureDescriptor;
import dev.chunkover.lanthanum.core.render.resource.TextureFormat;
import dev.chunkover.lanthanum.core.render.resource.TextureSampling;
import dev.chunkover.lanthanum.core.render.resource.TextureUpload;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Objects;
import java.util.OptionalDouble;

/**
 * Owns one Lanthanum-managed Minecraft GPU texture, its view, and its sampler.
 *
 * <p>All methods that touch GPU state must be called on Minecraft's render
 * thread. Unlike {@link UiTextureResolver}, this class owns its allocations:
 * callers must close the resource when it is no longer needed.</p>
 *
 * <p>Minecraft 26.4 exposes clamp-to-edge and repeat address modes. A
 * mirrored-repeat declaration is rejected rather than silently changed.</p>
 */
public final class GpuTextureResource implements AutoCloseable {
    private final TextureDescriptor descriptor;
    private final GpuTexture texture;
    private final GpuTextureView textureView;
    private final GpuSampler sampler;
    private boolean closed;

    private GpuTextureResource(TextureDescriptor descriptor, GpuTexture texture,
                               GpuTextureView textureView, GpuSampler sampler) {
        this.descriptor = descriptor;
        this.texture = texture;
        this.textureView = textureView;
        this.sampler = sampler;
    }

    /** Allocates the native texture, full-mip view, and sampling state. */
    public static GpuTextureResource create(TextureDescriptor descriptor) {
        Objects.requireNonNull(descriptor, "descriptor");
        RenderSystem.assertOnRenderThread();
        GpuDevice device = RenderSystem.getDevice();

        int mipLevels = mipLevels(descriptor);
        int usage = GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING;
        if (descriptor.isDepthTexture()) {
            usage |= GpuTexture.USAGE_RENDER_ATTACHMENT;
        }

        GpuTexture texture = null;
        GpuTextureView view = null;
        GpuSampler sampler = null;
        try {
            texture = device.createTexture(
                "lanthanum:" + descriptor.id(),
                usage,
                nativeFormat(descriptor.format()),
                descriptor.width(),
                descriptor.height(),
                1,
                mipLevels
            );
            view = device.createTextureView(texture);
            sampler = device.createSampler(
                nativeAddressMode(descriptor.sampling().addressU()),
                nativeAddressMode(descriptor.sampling().addressV()),
                nativeFilter(descriptor.sampling().minification()),
                nativeFilter(descriptor.sampling().magnification()),
                1,
                descriptor.mipmapped()
                    ? OptionalDouble.of(mipLevels - 1)
                    : OptionalDouble.empty()
            );
            return new GpuTextureResource(descriptor, texture, view, sampler);
        } catch (RuntimeException | Error failure) {
            closeQuietly(sampler);
            closeQuietly(view);
            closeQuietly(texture);
            throw failure;
        }
    }

    public RenderResourceId id() {
        return descriptor.id();
    }

    public TextureDescriptor descriptor() {
        return descriptor;
    }

    /** Returns the owned native texture view for pipeline binding. */
    public GpuTextureView textureView() {
        ensureOpen();
        return textureView;
    }

    /** Returns the owned native sampler for pipeline binding. */
    public GpuSampler sampler() {
        ensureOpen();
        return sampler;
    }

    /** Uploads a tightly packed or row-padded pixel region into this texture. */
    public void upload(TextureUpload upload) {
        Objects.requireNonNull(upload, "upload");
        RenderSystem.assertOnRenderThread();
        ensureOpen();
        upload.validateAgainst(descriptor);

        int bytesPerPixel = bytesPerPixel(upload.format());
        int tightRowBytes = Math.multiplyExact(upload.width(), bytesPerPixel);
        int totalBytes = Math.multiplyExact(tightRowBytes, upload.height());
        ByteBuffer packed = ByteBuffer.allocateDirect(totalBytes).order(ByteOrder.nativeOrder());
        ByteBuffer source = upload.pixelBytes();
        for (int row = 0; row < upload.height(); row++) {
            source.position(row * upload.rowStrideBytes());
            source.limit(row * upload.rowStrideBytes() + tightRowBytes);
            packed.put(source);
            source.limit(upload.pixelBytes().limit());
        }
        packed.flip();

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.writeToTexture(
            texture,
            packed,
            upload.mipLevel(),
            0,
            upload.x(),
            upload.y(),
            upload.width(),
            upload.height()
        );
        // Minecraft owns the frame submission boundary; do not flush its shared encoder here.
    }

    @Override
    public void close() {
        RenderSystem.assertOnRenderThread();
        if (closed) return;
        closed = true;
        RuntimeException failure = null;
        failure = closeCollecting(sampler, failure);
        failure = closeCollecting(textureView, failure);
        failure = closeCollecting(texture, failure);
        if (failure != null) throw failure;
    }

    private void ensureOpen() {
        if (closed || texture.isClosed() || textureView.isClosed() || sampler.isClosed()) {
            throw new IllegalStateException("GPU texture resource is closed: " + descriptor.id());
        }
    }

    private static int mipLevels(TextureDescriptor descriptor) {
        return descriptor.mipmapped()
            ? 32 - Integer.numberOfLeadingZeros(Math.max(descriptor.width(), descriptor.height()))
            : 1;
    }

    private static TexelFormat nativeFormat(TextureFormat format) {
        return switch (format) {
            case R8 -> TexelFormat.R8_UNORM;
            case RGBA8 -> TexelFormat.RGBA8_UNORM;
            case RGBA16_FLOAT -> TexelFormat.RGBA16_FLOAT;
            case DEPTH32_FLOAT -> TexelFormat.D32_FLOAT;
        };
    }

    private static AddressMode nativeAddressMode(TextureSampling.AddressMode mode) {
        return switch (mode) {
            case CLAMP_TO_EDGE -> AddressMode.CLAMP_TO_EDGE;
            case REPEAT -> AddressMode.REPEAT;
            case MIRRORED_REPEAT -> throw new UnsupportedOperationException(
                "Minecraft 26.4 does not expose mirrored-repeat sampler addressing"
            );
        };
    }

    private static FilterMode nativeFilter(TextureSampling.Filter filter) {
        return switch (filter) {
            case NEAREST -> FilterMode.NEAREST;
            case LINEAR -> FilterMode.LINEAR;
        };
    }

    private static int bytesPerPixel(TextureFormat format) {
        return switch (format) {
            case R8 -> 1;
            case RGBA8, DEPTH32_FLOAT -> 4;
            case RGBA16_FLOAT -> 8;
        };
    }

    private static void closeQuietly(AutoCloseable resource) {
        if (resource == null) return;
        try {
            resource.close();
        } catch (Exception ignored) {
            // Preserve the original allocation failure.
        }
    }

    private static RuntimeException closeCollecting(AutoCloseable resource,
                                                    RuntimeException previous) {
        try {
            resource.close();
        } catch (Exception exception) {
            if (previous == null) return new IllegalStateException("Failed to retire GPU texture resource", exception);
            previous.addSuppressed(exception);
        }
        return previous;
    }
}
