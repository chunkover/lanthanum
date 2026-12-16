package dev.chunkover.lanthanum.api.client.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import dev.chunkover.lanthanum.core.render.resource.RenderPipelineDescriptor;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceCatalog;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceDescriptor;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceId;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceStore;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceValidationIssue;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceValidator;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Resolves portable pipeline declarations to loader-native Minecraft pipeline
 * declarations while keeping native pipeline creation/registration extensible.
 *
 * <p>Use {@link #withShaderSources(ShaderAwarePipelineResolver)} when pipeline
 * realization needs the fully resolved vertex and fragment source pair. The
 * source-aware path includes resolved source content in its internal
 * realization descriptor, so a resource-pack shader change invalidates and
 * rebuilds the affected native pipeline even when its public pipeline
 * descriptor is unchanged.</p>
 *
 * <p>The resulting GpuPipelineResource is non-owning. The native pipeline
 * remains owned by Minecraft or by the resolver.</p>
 */
public final class GpuPipelineResourceStore implements AutoCloseable {
    private final PipelineResolver resolver;
    private final ShaderAwarePipelineResolver shaderAwareResolver;
    private final RenderResourceStore<GpuPipelineResource> resources;

    public GpuPipelineResourceStore(PipelineResolver resolver) {
        this.resolver = Objects.requireNonNull(resolver, "resolver");
        this.shaderAwareResolver = null;
        this.resources = new RenderResourceStore<>(this::realize);
    }

    private GpuPipelineResourceStore(ShaderAwarePipelineResolver resolver) {
        this.resolver = null;
        this.shaderAwareResolver = Objects.requireNonNull(resolver, "resolver");
        this.resources = new RenderResourceStore<>(this::realize);
    }

    /** Creates a store whose resolver receives source-resolved shader stages. */
    public static GpuPipelineResourceStore withShaderSources(ShaderAwarePipelineResolver resolver) {
        return new GpuPipelineResourceStore(resolver);
    }

    /**
     * Validates and reconciles pipeline declarations using an immutable
     * catalog snapshot. This overload is for native resolvers that own their
     * shader loading and compilation path.
     */
    public RenderResourceStore.ReconcileResult reconcile(RenderResourceCatalog.Snapshot snapshot) {
        if (shaderAwareResolver != null) {
            throw new IllegalStateException(
                "A ResourceManager is required by the source-aware pipeline resolver"
            );
        }
        return resources.reconcile(validatedPipelineSnapshot(snapshot));
    }

    /**
     * Resolves shader sources from the active resource-pack stack before
     * realizing pipelines. Changed source contents participate in descriptor
     * equality, causing only pipelines with changed source pairs to rebuild.
     */
    public RenderResourceStore.ReconcileResult reconcile(
        RenderResourceCatalog.Snapshot snapshot,
        ResourceManager resourceManager
    ) throws IOException {
        if (shaderAwareResolver == null) {
            throw new IllegalStateException(
                "This store was not created with GpuPipelineResourceStore.withShaderSources"
            );
        }
        RenderResourceCatalog.Snapshot validated = validatedPipelineSnapshot(snapshot);
        List<RenderResourceDescriptor> resolved = validated.descriptors().stream()
            .map(RenderPipelineDescriptor.class::cast)
            .map(pipeline -> resolve(pipeline, snapshot, resourceManager))
            .map(value -> (RenderResourceDescriptor) value)
            .toList();
        return resources.reconcile(new RenderResourceCatalog.Snapshot(snapshot.revision(), resolved));
    }

    public Optional<GpuPipelineResource> find(RenderResourceId id) {
        return resources.find(Objects.requireNonNull(id, "id"));
    }

    public int size() {
        return resources.size();
    }

    public long revision() {
        return resources.revision();
    }

    @Override
    public void close() {
        resources.close();
    }

    private RenderResourceCatalog.Snapshot validatedPipelineSnapshot(
        RenderResourceCatalog.Snapshot snapshot
    ) {
        Objects.requireNonNull(snapshot, "snapshot");
        List<RenderResourceValidationIssue> issues = RenderResourceValidator.validate(snapshot);
        if (!issues.isEmpty()) {
            throw new IllegalArgumentException("Invalid render resource catalog: "
                + issues.stream()
                    .map(issue -> issue.code() + ": " + issue.message())
                    .toList());
        }
        List<RenderResourceDescriptor> pipelines = snapshot.descriptors().stream()
            .filter(RenderPipelineDescriptor.class::isInstance)
            .toList();
        return new RenderResourceCatalog.Snapshot(snapshot.revision(), pipelines);
    }

    private PipelineRealizationDescriptor resolve(
        RenderPipelineDescriptor pipeline,
        RenderResourceCatalog.Snapshot snapshot,
        ResourceManager resourceManager
    ) {
        Objects.requireNonNull(resourceManager, "resourceManager");
        try {
            ShaderSourceResolver.ResolvedPipelineShaders shaders =
                ShaderSourceResolver.resolvePipeline(pipeline, snapshot.descriptors(), resourceManager);
            return new PipelineRealizationDescriptor(pipeline, shaders);
        } catch (IOException failure) {
            throw new IllegalStateException("Could not load shader sources for pipeline " + pipeline.id(), failure);
        }
    }

    private GpuPipelineResource realize(RenderResourceDescriptor descriptor) throws Exception {
        RenderPipelineDescriptor pipeline;
        RenderPipeline nativePipeline;
        if (descriptor instanceof PipelineRealizationDescriptor realization) {
            pipeline = realization.pipeline();
            nativePipeline = Objects.requireNonNull(
                shaderAwareResolver.resolve(pipeline, realization.shaders()),
                "Shader-aware pipeline resolver returned null for " + pipeline.id()
            );
        } else if (descriptor instanceof RenderPipelineDescriptor declaration && resolver != null) {
            pipeline = declaration;
            nativePipeline = Objects.requireNonNull(
                resolver.resolve(pipeline),
                "Pipeline resolver returned null for " + pipeline.id()
            );
        } else {
            throw new IllegalArgumentException(
                "Unsupported pipeline realization descriptor: " + descriptor.getClass().getName()
            );
        }
        return GpuPipelineResource.wrap(pipeline.id(), nativePipeline);
    }

    /**
     * Internal descriptor whose equality includes the resolved shader source.
     * This lets the transactional resource store detect resource-pack changes
     * without changing the public, backend-neutral pipeline descriptor.
     */
    private record PipelineRealizationDescriptor(
        RenderPipelineDescriptor pipeline,
        ShaderSourceResolver.ResolvedPipelineShaders shaders
    ) implements RenderResourceDescriptor {
        private PipelineRealizationDescriptor {
            Objects.requireNonNull(pipeline, "pipeline");
            Objects.requireNonNull(shaders, "shaders");
            if (!pipeline.id().equals(shaders.pipelineId())) {
                throw new IllegalArgumentException("Resolved shader pair belongs to a different pipeline");
            }
        }

        @Override
        public RenderResourceId id() {
            return pipeline.id();
        }
    }

    @FunctionalInterface
    public interface PipelineResolver {
        RenderPipeline resolve(RenderPipelineDescriptor descriptor) throws Exception;
    }

    @FunctionalInterface
    public interface ShaderAwarePipelineResolver {
        RenderPipeline resolve(
            RenderPipelineDescriptor descriptor,
            ShaderSourceResolver.ResolvedPipelineShaders shaders
        ) throws Exception;
    }
}
