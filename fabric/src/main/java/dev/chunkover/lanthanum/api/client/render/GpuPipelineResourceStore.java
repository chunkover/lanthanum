package dev.chunkover.lanthanum.api.client.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import dev.chunkover.lanthanum.core.render.resource.RenderPipelineDescriptor;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceCatalog;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceDescriptor;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceId;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceStore;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceValidationIssue;
import dev.chunkover.lanthanum.core.render.resource.RenderResourceValidator;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Resolves portable pipeline declarations to loader-native Minecraft pipeline
 * declarations while keeping native pipeline creation/registration extensible.
 *
 * <p>The resolver is supplied by the application or a loader integration. It
 * may register pipelines through the relevant Minecraft/loader mechanism or
 * return an already registered pipeline. This store does not invent shader
 * compilation semantics or assume that Fabric and NeoForge expose identical
 * registration internals.</p>
 *
 * <p>The resulting {@link GpuPipelineResource} is a non-owning wrapper. The
 * native pipeline remains owned by Minecraft or by the resolver.</p>
 */
public final class GpuPipelineResourceStore implements AutoCloseable {
    private final PipelineResolver resolver;
    private final RenderResourceStore<GpuPipelineResource> resources;

    public GpuPipelineResourceStore(PipelineResolver resolver) {
        this.resolver = Objects.requireNonNull(resolver, "resolver");
        this.resources = new RenderResourceStore<>(this::realize);
    }

    /**
     * Validates the complete catalog, then transactionally reconciles only
     * pipeline descriptors from it. All required shader/layout descriptors
     * must be present in the supplied snapshot.
     */
    public RenderResourceStore.ReconcileResult reconcile(RenderResourceCatalog.Snapshot snapshot) {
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
        return resources.reconcile(new RenderResourceCatalog.Snapshot(snapshot.revision(), pipelines));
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

    private GpuPipelineResource realize(RenderResourceDescriptor descriptor) throws Exception {
        if (!(descriptor instanceof RenderPipelineDescriptor pipeline)) {
            throw new IllegalArgumentException(
                "GpuPipelineResourceStore only realizes RenderPipelineDescriptor: " + descriptor.id()
            );
        }
        RenderPipeline nativePipeline = Objects.requireNonNull(
            resolver.resolve(pipeline),
            "Pipeline resolver returned null for " + pipeline.id()
        );
        return GpuPipelineResource.wrap(pipeline.id(), nativePipeline);
    }

    @FunctionalInterface
    public interface PipelineResolver {
        RenderPipeline resolve(RenderPipelineDescriptor descriptor) throws Exception;
    }
}
