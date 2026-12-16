package dev.chunkover.lanthanum.api.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.chunkover.lanthanum.core.render.resource.BufferDescriptor;
import dev.chunkover.lanthanum.core.render.resource.BufferUpload;
import dev.chunkover.lanthanum.core.render.resource.BufferUsage;
import dev.chunkover.lanthanum.core.render.resource.MaterialDescriptor;
import dev.chunkover.lanthanum.core.render.resource.MaterialUniformBlock;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceId;

import java.util.EnumSet;
import java.util.Map;
import java.util.Objects;

/**
 * Owns the uniform buffer for one material parameter-block layout.
 *
 * <p>The material values are packed by the backend-neutral core model and
 * uploaded to a native uniform buffer. The shader block name remains an
 * explicit binding-time choice: Lanthanum does not impose a shader naming
 * convention or claim to reflect arbitrary shader layouts.</p>
 *
 * <p>The first update fixes the block's byte size and member offsets. Later
 * updates must preserve that layout; create a new resource when the shader
 * interface changes.</p>
 */
public final class GpuMaterialUniformBlock implements AutoCloseable {
    private final GpuBufferResource buffer;
    private final int sizeBytes;
    private final Map<String, Integer> offsets;
    private boolean closed;

    private GpuMaterialUniformBlock(GpuBufferResource buffer, MaterialUniformBlock packed) {
        this.buffer = buffer;
        this.sizeBytes = packed.sizeBytes();
        this.offsets = packed.offsets();
    }

    /** Allocates and uploads a uniform buffer for the material's built-in values. */
    public static GpuMaterialUniformBlock create(RenderResourceId bufferId, MaterialDescriptor material) {
        Objects.requireNonNull(bufferId, "bufferId");
        Objects.requireNonNull(material, "material");
        RenderSystem.assertOnRenderThread();
        MaterialUniformBlock packed = MaterialUniformBlock.pack(material);
        BufferDescriptor descriptor = new BufferDescriptor(
            bufferId,
            packed.sizeBytes(),
            EnumSet.of(BufferUsage.UNIFORM, BufferUsage.COPY_DESTINATION)
        );
        GpuBufferResource buffer = GpuBufferResource.create(descriptor);
        try {
            buffer.upload(new BufferUpload(bufferId, 0, packed.data()));
            return new GpuMaterialUniformBlock(buffer, packed);
        } catch (RuntimeException | Error failure) {
            buffer.close();
            throw failure;
        }
    }

    public RenderResourceId id() {
        ensureOpen();
        return buffer.id();
    }

    public int sizeBytes() {
        return sizeBytes;
    }

    public Map<String, Integer> offsets() {
        return offsets;
    }

    /** Updates values without reallocating; the packed member layout must remain identical. */
    public void update(MaterialDescriptor material) {
        Objects.requireNonNull(material, "material");
        RenderSystem.assertOnRenderThread();
        ensureOpen();
        MaterialUniformBlock packed = MaterialUniformBlock.pack(material);
        if (packed.sizeBytes() != sizeBytes || !packed.offsets().equals(offsets)) {
            throw new IllegalArgumentException(
                "Material update changes the uniform block layout; create a new GPU material block"
            );
        }
        buffer.upload(new BufferUpload(buffer.id(), 0, packed.data()));
    }

    /** Binds this block to the shader's explicitly named uniform binding. */
    public GpuRenderPass bind(GpuRenderPass pass, String shaderBlockName) {
        ensureOpen();
        Objects.requireNonNull(pass, "pass").bindUniformBuffer(
            Objects.requireNonNull(shaderBlockName, "shaderBlockName"),
            buffer
        );
        return pass;
    }

    @Override
    public void close() {
        RenderSystem.assertOnRenderThread();
        if (closed) return;
        buffer.close();
        closed = true;
    }

    private void ensureOpen() {
        if (closed) throw new IllegalStateException("GPU material uniform block is closed");
    }
}
