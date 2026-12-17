package dev.chunkover.lanthanum.core.render.resource;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Immutable dependency index for a render-resource catalog snapshot.
 *
 * <p>Edges point from a dependency to the resources that consume it. This
 * makes it possible to find every material/pipeline that must be re-resolved
 * when a shader, layout, texture, or pipeline declaration changes. The graph
 * contains declarations only and never owns native GPU handles.</p>
 */
public final class RenderResourceDependencyGraph {
    private final Map<RenderResourceId, List<RenderResourceId>> dependencies;
    private final Map<RenderResourceId, List<RenderResourceId>> dependents;
    private final List<RenderResourceId> declarationOrder;

    private RenderResourceDependencyGraph(RenderResourceCatalog.Snapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        Map<RenderResourceId, List<RenderResourceId>> dependencyIndex = new LinkedHashMap<>();
        Map<RenderResourceId, List<RenderResourceId>> dependentIndex = new LinkedHashMap<>();
        List<RenderResourceId> order = new ArrayList<>();
        for (RenderResourceDescriptor descriptor : snapshot.descriptors()) {
            RenderResourceId id = descriptor.id();
            order.add(id);
            List<RenderResourceId> refs = references(descriptor);
            dependencyIndex.put(id, refs);
            dependentIndex.computeIfAbsent(id, ignored -> new ArrayList<>());
            for (RenderResourceId dependency : refs) {
                dependentIndex.computeIfAbsent(dependency, ignored -> new ArrayList<>()).add(id);
            }
        }
        this.dependencies = immutableLists(dependencyIndex);
        this.dependents = immutableLists(dependentIndex);
        this.declarationOrder = List.copyOf(order);
    }

    public static RenderResourceDependencyGraph from(RenderResourceCatalog.Snapshot snapshot) {
        return new RenderResourceDependencyGraph(snapshot);
    }

    /** Direct resources consumed by the specified declaration, in descriptor order. */
    public List<RenderResourceId> dependenciesOf(RenderResourceId id) {
        return dependencies.getOrDefault(Objects.requireNonNull(id, "id"), List.of());
    }

    /** Direct consumers of the specified resource, in catalog declaration order. */
    public List<RenderResourceId> dependentsOf(RenderResourceId id) {
        return dependents.getOrDefault(Objects.requireNonNull(id, "id"), List.of());
    }

    /** Returns transitive consumers invalidated by changed declarations in deterministic catalog order. */
    public List<RenderResourceId> affectedDependents(RenderResourceDelta delta) {
        Objects.requireNonNull(delta, "delta");
        Set<RenderResourceId> visited = new LinkedHashSet<>();
        ArrayDeque<RenderResourceId> pending = new ArrayDeque<>();
        for (RenderResourceDescriptor descriptor : delta.added()) pending.add(descriptor.id());
        for (RenderResourceDelta.Updated update : delta.updated()) pending.add(update.current().id());
        for (RenderResourceDescriptor descriptor : delta.removed()) pending.add(descriptor.id());
        while (!pending.isEmpty()) {
            RenderResourceId changed = pending.removeFirst();
            for (RenderResourceId dependent : dependentsOf(changed)) {
                if (visited.add(dependent)) pending.addLast(dependent);
            }
        }
        List<RenderResourceId> ordered = new ArrayList<>();
        for (RenderResourceId id : declarationOrder) {
            if (visited.contains(id)) ordered.add(id);
        }
        for (RenderResourceId id : visited) {
            if (!declarationOrder.contains(id)) ordered.add(id);
        }
        return List.copyOf(ordered);
    }

    private static List<RenderResourceId> references(RenderResourceDescriptor descriptor) {
        if (descriptor instanceof RenderPipelineDescriptor pipeline) {
            List<RenderResourceId> refs = new ArrayList<>();
            refs.add(pipeline.vertexShader());
            refs.add(pipeline.fragmentShader());
            pipeline.vertexLayout().ifPresent(refs::add);
            return List.copyOf(refs);
        }
        if (descriptor instanceof MaterialDescriptor material) {
            List<RenderResourceId> refs = new ArrayList<>();
            refs.add(material.pipeline());
            material.textures().forEach(binding -> refs.add(binding.texture()));
            return List.copyOf(refs);
        }
        return List.of();
    }

    private static Map<RenderResourceId, List<RenderResourceId>> immutableLists(
        Map<RenderResourceId, List<RenderResourceId>> source
    ) {
        Map<RenderResourceId, List<RenderResourceId>> result = new LinkedHashMap<>();
        source.forEach((id, values) -> result.put(id, List.copyOf(values)));
        return java.util.Collections.unmodifiableMap(result);
    }
}