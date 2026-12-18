# Rendering Architecture

## Core rule

Lanthanum must render through the rendering abstractions supported by the selected Minecraft version and loader. It must not assume that direct OpenGL calls, a particular framebuffer API, or an old GUI callback is stable across Minecraft releases.

Minecraft's renderer has changed substantially across recent releases, including extraction/submission separation and render-state-oriented APIs. The rendering adapter therefore belongs behind a narrow interface and must be validated against the exact target version.

## Backend-neutral model

The core has a backend-neutral UI draw-command layer. `UiRenderExtractor` walks the retained tree parent-first and emits an immutable `UiRenderList`. `UiVisual` is the custom component escape hatch. In addition to built-in rectangle, text, and image commands, custom visuals can emit `CustomGeometryCommand`: an immutable indexed triangle mesh in absolute logical UI coordinates. Commands describe intent and never issue graphics calls.

`UiMeshBuilder` assembles arbitrary indexed triangles. `UiPathBuilder.strokePolyline` converts a logical polyline into a triangle mesh, including constant-width segment geometry and bounded miter joins. Quadratic and cubic Bézier helpers provide bounded sampling into the same tessellator. It is a convenience tessellator, not a restriction on the custom drawing model: a visual can still emit any valid indexed triangle mesh. Mesh vertices carry normalized UV coordinates and optional per-vertex RGBA colors. The current Fabric adapter uses per-vertex colors but does not yet sample textures from the UV attributes. Fabric and NeoForge both expose `UiTextureResolver`, which resolves a `RenderResourceId` through Minecraft's `TextureManager` to its current `TextureHandle`. The handle remains owned by Minecraft, so its existing resource reload and GPU retirement behavior is reused; Lanthanum does not close it. Image commands carry a typed `RenderResourceId` plus an immutable normalized `TextureRegion` with a top-left origin; `UiImage` can select atlas subregions. The built-in Fabric image sampling path is not implemented yet. The core now defines `RenderResourceId`, `TextureDescriptor`, `TextureFormat`, and `TextureSampling` as backend-neutral resource requirements. These describe identity, dimensions, storage format, sampling, and mipmap intent only; they do not allocate or own a texture. `TextureUpload` is an immutable, backend-neutral pixel transfer value: it identifies a texture and mip level, a destination rectangle, a texel format, row stride, and copied pixel bytes. It validates byte layout (including padded rows) and exposes read-only data. Backends remain responsible for checking the upload against the registered descriptor, performing staging/conversion when needed, and issuing the GPU transfer on the render thread. `RenderResourceCatalog` provides duplicate-safe registration, lookup, deterministic immutable snapshots, closeable registrations, and a monotonically increasing revision. A captured catalog snapshot remains stable when registrations later change. `RenderResourceDelta.between(previous, current)` classifies added, updated, and removed declarations in deterministic order; adapters can use it to reconcile native resources without rebuilding unchanged entries. Deltas contain declarations only and do not allocate, upload, or retire GPU objects. `RenderResourceStore<R>` now provides the transactional lifecycle layer for one backend: it stages added/replacement resources before committing a snapshot, preserves unchanged handles, retires removed/replaced handles after commit, and leaves the previous store intact if realization fails. A loader supplies the `ResourceRealizer` that creates its native resources and must call reconciliation on the thread required by its graphics backend. Retirement failures are reported after the new snapshot is committed; they do not pretend the old snapshot can be restored after some old handles may already have been released.

There are deliberately no built-in semantic presentation components such as callouts, annotations, charts, diagrams, or dashboards in the rendering architecture. Such presentations belong to consuming mods. The framework must not make any desired visual impossible merely because it is absent from a primitive catalog.

A custom `UiVisual` can emit multiple immutable commands. A custom command may represent any renderer-supported operation and may be handled by a platform adapter registered by the consuming mod. The indexed triangle mesh command and path tessellators are convenience facilities, not a universal intermediate representation and not a restriction that all content must become a mesh. The extension architecture must accommodate custom geometry, texture-backed drawing, shader/material selection, render targets, clipping, compositing, depth policies, native 3D content, and specialized rendering pipelines. Platform-specific GPU objects remain owned by the platform integration and must obey extraction, submission, and resource-retirement lifecycles.

The core resource model also includes `MaterialDescriptor` and the open `MaterialValue` interface and its built-in value records. A material references a pipeline by stable resource ID, binds named texture slots to texture resource IDs, and supplies named typed values (finite scalar, integer, boolean, 2–4 component vector, or 4×4 matrix). Duplicate slots and parameter names are rejected, and all collections are immutable. These declarations can be cataloged and snapshotted alongside their referenced resources. The descriptor model deliberately does not attempt to encode every possible shader interface: backend-native buffers, arrays, structures, bind groups, and specialized parameter types must remain possible through the loader extension surface.

Shader resources now have a typed `ShaderDescriptor`: stable shader ID, source ID, stage, entry point, and immutable preprocessor defines. For Minecraft 26.4 core pipelines, `source` is the shader program identifier without an extension (for example, `example:spatial/surface`); the loader resolves it through the active resource-pack stack to `assets/example/shaders/spatial/surface.vsh` or `.fsh` according to stage. It is not a literal resource path. Source loading and shader-language compatibility remain backend responsibilities. `RenderResourceValidator` checks the resource graph before GPU realization: pipeline vertex/fragment references must resolve to shader descriptors of the correct stage, material pipelines must resolve to pipeline descriptors, and material texture slots must resolve to texture descriptors. It returns structured, deterministic issues rather than attempting partial GPU setup or silently substituting missing resources.

The core resource model now also includes `RenderPipelineDescriptor`. It declares vertex/fragment shader resource IDs, primitive topology, a common blend preset, depth comparison/write intent, and face-culling intent without importing Minecraft or graphics-API classes. Pipeline descriptors can be registered in the same `RenderResourceCatalog` as textures and captured into immutable resource snapshots. These presets cover common cases only: they are not a limit on custom rendering. A loader integration must retain an escape hatch for native pipeline state, custom vertex layouts, arbitrary shader parameters, storage buffers, render targets, and other backend-specific features rather than forcing every effect into this descriptor.

The Fabric and NeoForge modules expose matching developer-facing command-renderer registration APIs while keeping platform-native implementation details in their respective loader modules; identical API names are not achieved by moving loader-specific types into `common`. Both adapters now have extraction and custom-geometry submission hooks. The rendering adapters still need independent target-version validation and full material/resource realization.

A platform frame snapshot may additionally contain:
- surface batches with local dimensions and material references;
- text/image draw items;
- native mesh or primitive submissions;
- clipping and depth policies;
- transforms and opacity;
- resource handles rather than raw GPU objects.

The platform adapter translates this snapshot into the target renderer's supported render-state and submission model. Resource references use stable `RenderResourceId` values and immutable descriptors; they never carry native GPU objects across extraction.

## Minecraft 26.4 / Fabric lifecycle

The Fabric 26.4 adapter must use the current level-render lifecycle rather than older world-render callback examples:

1. Extract scene/UI state through `LevelExtractionEvents` and produce immutable, thread-safe frame data.
2. Keep references to live world objects out of the extracted frame data.
3. Consume the prepared data from an appropriate `LevelRenderEvents` render-pass callback.
4. Use the Minecraft GPU abstractions and pipeline contracts for the target version.
5. Retire GPU resources according to the renderer's lifecycle; do not release resources while submitted work may still be in flight.

The Fabric adapter consumes `SpatialFrameSnapshot` in `COLLECT_SUBMITS` and submits surface and UI geometry through the deferred custom-geometry path. The current prototype uses the debug-quad pipeline as a diagnostic material. Fabric and NeoForge implementations must be validated independently. NeoForge now has matching extraction and custom-geometry submission hooks through `ExtractLevelRenderStateEvent` and `SubmitCustomGeometryEvent`.

## Current Fabric adapter status

The Fabric client entrypoint registers extraction and submit hooks. The NeoForge client event subscriber captures the same immutable frame model and submits through its loader-specific adapter. Extraction updates the shared client runtime and captures an immutable `SpatialFrameSnapshot`; the submit phase consumes only that snapshot. Surface triangles, filled/stroked rectangles, and custom triangle meshes are submitted through Minecraft's deferred custom-geometry collector. The prototype uses a diagnostic cyan surface tint and debug-quad material.

Rectangle primitives are sampled on an 8 × 8 UV grid and mapped through the captured triangle mesh. Text commands are submitted through Minecraft's deferred text collector with logical font sizing, ARGB color, and start/center/end alignment. Text is currently placed on a tangent-aligned planar approximation at its starting UV. Image commands are extracted with typed resource IDs and atlas regions, but are not sampled by the built-in Fabric renderer. Custom renderer implementations can resolve their texture via `UiTextureResolver` during submit and use the returned texture view/sampler in a compatible deferred pipeline. Glyph-by-glyph curvature, clipping, rich formatting, real material selection, pointer input integration, and in-game validation remain outstanding.



## Loader-owned GPU textures

Fabric and NeoForge expose the same loader-local `GpuTextureResource` API, implemented against Minecraft 26.4's RenderPearl interfaces (`com.mojang.renderpearl.api.*`). `create(TextureDescriptor)` allocates a `GpuTexture`, its full-mip `GpuTextureView`, and a `GpuSampler`. `upload(TextureUpload)` validates the transfer against the descriptor, packs padded rows into the tightly packed byte layout expected by `CommandEncoder.writeToTexture`, and queues the transfer on the device's shared command encoder. It deliberately does not call `submit()`: RenderPearl returns the device-owned encoder and Minecraft owns frame submission. `close()` invalidates the public handle immediately and records a GPU fence in Minecraft's current device command encoder. Fabric and NeoForge poll the retirement queue during the next frame's extraction phase; sampler, view, and texture are closed in dependency order only after the fence signals. This is non-blocking and requires the resource to be closed after all commands that reference it have been recorded. All allocation, upload, access, and retirement scheduling calls require Minecraft's render thread.

`GpuTextureResourceStore` now connects the declaration catalog to actual loader-owned texture allocations. It filters each immutable catalog snapshot to `TextureDescriptor` entries while preserving the catalog revision, then delegates staged realization, replacement, and retirement to the core `RenderResourceStore`. Shader, pipeline, and material declarations are deliberately not misrepresented as textures; they remain owned by their respective future backend realizers. `find(id)` exposes the current realized texture handle, and closing the store retires all remaining allocations through the fence-backed queue. Texture usage is explicit: sampled binding, copy source, copy destination, and render attachment can be declared independently. The backwards-compatible constructor defaults to sampled + copy destination, and retains render-attachment usage for depth textures. Color render targets can declare RENDER_ATTACHMENT directly. The native adapter maps R8, RGBA8, RGBA16_FLOAT, and DEPTH32_FLOAT to the corresponding `GpuFormat` values. Minecraft 26.4 exposes clamp-to-edge and repeat address modes in its sampler API; mirrored-repeat is rejected explicitly. Mip levels are allocated but not generated automatically: callers must upload each desired mip level. Color render-target usage, automatic mip generation, wiring these handles into built-in image/material draws remains subsequent integration work.


## Surface rendering

Surface UI uses 2D logical coordinates. A renderer can rasterize the UI into a texture/render target and map that texture onto a 3D mesh.

Advantages:
- mature 2D layout model;
- straightforward text and widget composition;
- flat, curved, and custom parameterized surfaces can share content;
- local hit testing maps naturally to 2D coordinates.

Costs and risks:
- render-target allocation and resize management;
- text sharpness and resolution scaling;
- extra memory bandwidth and texture sampling;
- transparency ordering;
- synchronization with Minecraft's render extraction and GPU lifecycle.

A render target is an implementation option, not a promise that vanilla Screen rendering can be redirected into one without adaptation.

## Native spatial rendering

Native spatial content contributes 3D primitives or meshes with material and interaction metadata. It supports depth-aware buttons, radial controls, handles, indicators, and spatial decorations.

The API must permit arbitrary developer-defined geometry and materials. Built-in geometry is only a convenience layer; no primitive catalog may define the upper bound of possible content.

## Materials and effects

Texture resource descriptors are represented in the core independently of Minecraft resource classes and GPU handles. `UiTextureResolver` currently resolves ordinary Minecraft resource-pack textures through the loader's `TextureManager`; Minecraft owns their provider lifecycle, reload, and GPU retirement. This is lookup integration, not Lanthanum-managed allocation. A future loader-owned resource path will still need to validate descriptor/device compatibility, manage custom uploads, synchronize submissions, and retire its own allocations only after submitted work is complete. A missing or unsupported resource must be surfaced as a capability/resource failure rather than silently substituted.

Planned material capabilities:
- opaque and alpha-blended surfaces;
- rounded rectangles and borders;
- image and text materials;
- drop shadow and glow;
- optional blur/glass effect;
- custom shader/material registration.

Each effect declares required capabilities. If blur or another optional effect is unsupported, the backend uses a documented fallback or reports that the capability is unavailable. No silent promise of visual parity across GPUs/loaders.

## Render lifecycle

The intended lifecycle separates:
1. **Update:** mutate logical scene/UI state on the owning thread.
2. **Extract:** create immutable frame data; no GPU calls.
3. **Submit/render:** adapter consumes frame data in the valid Minecraft render phase.
4. **Retire:** release resources only when the platform says they are no longer in flight.

The exact hooks and object types are version-specific and must not leak into public cross-loader APIs.

## Coordinate mapping

A surface backend maps logical UI coordinates to normalized UV and then samples the same `SurfaceGeometry` parameterization used by input hit testing. Flat surfaces expose a direct local point mapping; custom surfaces may expose `pointAt(u, v)` for mesh generation. The same UV convention must be used by both rendering and ray intersection.

## Performance

- avoid one render target per tiny component;
- batch compatible surfaces and materials;
- avoid per-frame allocations in hot paths where profiling shows impact;
- cull invisible and off-screen scenes;
- scale texture resolution with projected screen size and quality settings;
- cache static layout and text where safe;
- instrument render-target count, pixel area, draw submissions, and CPU extraction time.

## Explicitly deferred

Advanced blur, temporal effects, arbitrary post-processing, VR-specific rendering, and cross-backend shader portability are deferred until a basic surface and native-geometry prototype works on the first target version.


## GPU buffers and arbitrary mesh data

The backend-neutral resource catalog also declares byte-addressable buffers through `BufferDescriptor`. A declaration can combine vertex, index, uniform, indirect, copy-source, and copy-destination roles; no native handle crosses the core boundary. `BufferUpload` is an immutable copied byte range with target, offset, and bounds/usage validation. Fabric and NeoForge expose matching `GpuBufferResource` and `GpuBufferResourceStore` APIs. The adapter allocates RenderPearl buffers with the requested usage flags, writes staged direct byte buffers through Minecraft's shared command encoder without submitting it, exposes bounded native slices for binding in custom render passes, and defers native destruction behind the same GPU-fence retirement queue as textures. This is a generic data path for custom vertex/index formats and other buffer-backed rendering, not a fixed mesh or widget API. Pipeline compilation and render-pass submission are still separate integration work.


## Vertex input layouts

The backend-neutral catalog now has `VertexLayoutDescriptor` and `VertexAttributeFormat`. A layout describes multiple interleaved buffer bindings, each with an explicit byte stride and named attributes with globally unique shader locations, byte offsets, scalar/vector storage formats, sizes, and alignment. Construction rejects duplicate bindings/locations, misaligned offsets, and attributes that exceed their binding stride. `RenderPipelineDescriptor` can optionally reference one of these layouts; the old constructor remains available for backend-default layouts. `RenderResourceValidator` verifies that an optional layout reference resolves to a vertex-layout descriptor. This is portable metadata for common vertex input; it does not constrain loader-native formats, instance data, packed encodings, or other GPU-specific input mechanisms.

## Native RenderPearl pipeline bridge

Fabric and NeoForge expose the same loader-local `GpuPipelineResource` API. It wraps a caller-created `com.mojang.renderpearl.api.pipeline.RenderPipeline` under a stable Lanthanum `RenderResourceId`, exposes the original declaration, and resolves its `CompiledRenderPipeline` against the active `RenderPassLayout.Subpass`. The non-blocking lookup variant returns no pipeline when the compiled variant is not already available; the required lookup delegates to Minecraft's pipeline cache and may trigger compilation. Both operations are render-thread-only.

`GpuPipelineFactory.create` now realizes the portable descriptor's shader pair, topology, culling, blend preset, depth comparison/write flag, and stage defines into a native Minecraft `RenderPipeline`. Stage defines are merged into the pipeline declaration; conflicting values across stages are rejected. Minecraft's current builder supports flag, integer, and finite floating-point defines, so other string-valued defines fail explicitly rather than being silently dropped. The factory overload accepting a native `VertexFormat` also applies the matching native primitive mode. The overload accepting a builder customizer remains the full escape hatch: callers can replace any portable default and configure bind groups, samplers, uniforms, attachments, push constants, and other native state. The `VertexLayoutDescriptor` overload accepts an explicit native `VertexFormat` per portable binding and installs each with Minecraft's `withVertexBinding`. It verifies that the layout ID matches the pipeline reference and that the supplied binding-index set is exact. This preserves multiple interleaved bindings without pretending that backend-neutral scalar formats have a universal Minecraft encoding. The application maps each portable binding to its intended native format; the builder customizer can still override or extend those bindings. The wrapper does not own or close the native pipeline or its compiled cache entry. Shader resources must be supplied through Minecraft's shader/resource loading contract. Material bind-group realization and a catalog-backed pipeline store remain separate work.

## Generic RenderPass command facade

Fabric and NeoForge provide the same `GpuRenderPass` facade over a caller-owned RenderPearl `RenderPass`. It binds `GpuPipelineResource`, vertex/index buffers, sampled textures, input attachments, uniform buffers or slices, push constants, viewport/scissor state, and direct or indirect draw commands. The facade validates basic argument invariants, declared buffer/texture usage roles, and render-thread access, but intentionally does not own or close the pass or any bound resources. `nativePass()` exposes the underlying RenderPearl interface for commands and backend features not yet wrapped by Lanthanum.

This is the first end-to-end command composition layer over the GPU resources already exposed. It is not a high-level UI abstraction: applications remain free to build their own render graphs, pass sequencing, shaders, materials, geometry, and interaction systems. Resource lifetime must still outlive every pass that references it.

## Material uniform-block packing

`MaterialUniformBlock.pack(MaterialDescriptor)` converts the built-in `MaterialValue` records into immutable bytes suitable for a shader uniform block. It uses std140-compatible alignment for 32-bit scalars, vec2/vec3/vec4, and column-major mat4 values; member offsets are exposed by name and the final block size is rounded to sixteen bytes. Integer values must fit a signed 32-bit shader integer and floating-point values must remain representable as finite 32-bit floats. Custom `MaterialValue` implementations are rejected by this portable packer rather than being guessed or coerced.

The packed bytes can be uploaded to a GPU buffer declared with `UNIFORM` and `COPY_DESTINATION`, then bound with `GpuRenderPass.bindUniformBuffer(blockName, buffer)`. Texture bindings in `MaterialDescriptor` remain separate named texture bindings and are supplied through `bindTexture`. This packer defines a predictable layout for Lanthanum's built-in value types; it does not reflect arbitrary shader source or claim to infer a shader's declared block layout. Consumers must declare a matching shader uniform block or use the native extension path for custom layouts, arrays, structs, storage buffers, and backend-specific binding models.


## Native material uniform blocks

`MaterialUniformBlock` in the core module packs the built-in scalar, integer,
boolean, vector, and mat4 material values into a deterministic std140-compatible
byte layout. Loader adapters expose `GpuMaterialUniformBlock` to allocate and
upload that data as a native uniform buffer:

```java
GpuMaterialUniformBlock block = GpuMaterialUniformBlock.create(
    new RenderResourceId("example", "panel_material"),
    material
);

// During a live render pass:
block.bind(pass, "LanthanumMaterial");
```

The shader block name is supplied by the caller and must match the shader
interface. The packed offsets are available through `offsets()`. Updating a
block is supported while its size and member offsets remain unchanged; a
changed layout requires a newly allocated block. The helper owns only its
uniform buffer. It does not own the material descriptor, shader pipeline,
textures, or render pass.

This is a convenience path for the built-in material value model, not shader
reflection and not a limit on custom rendering. Applications with custom
layouts, custom value encodings, multiple blocks, or backend-specific bindings
can continue to use `GpuBufferResource`, `GpuRenderPass.nativePass()`, and the
native RenderPearl APIs directly.


## Resolving and binding a material

When an application already owns its pipeline and texture resource stores, it
can resolve a material declaration into a non-owning binding object. Resolution
checks the pipeline identity, sampled texture availability, and packed uniform
layout before the material is used in a render pass:

```java
GpuMaterialResource materialBinding = GpuMaterialResource.resolve(
    materialDescriptor,
    pipelineResource,
    textureResourceStore,
    materialUniformBlock,
    "LanthanumMaterial"
);

// During a compatible live pass:
materialBinding.bind(pass);
```

The material binding object owns none of its dependencies. The application
must keep the pipeline, texture resources, and uniform block alive for as long
as the binding may be used. Re-resolve after replacing those resources or
changing the material's texture dependencies or parameter layout. Updating
uniform values with an unchanged layout can be done through
`GpuMaterialUniformBlock.update`.

This helper binds the pipeline and the material's named sampled textures,
then binds the parameter uniform block. It does not create a render pass,
choose render targets, infer shader interfaces, or limit custom rendering.
Native commands and custom resource arrangements remain available through
`GpuRenderPass.nativePass()` and the underlying RenderPearl API.


## Resolving portable pipeline declarations

`GpuPipelineResourceStore` reconciles pipeline declarations from a validated
resource catalog. Native pipeline creation and registration are deliberately
provided as a resolver because the loader/Minecraft registration lifecycle is
not treated as a backend-neutral contract:

```java
GpuPipelineResourceStore pipelines = new GpuPipelineResourceStore(
    descriptor -> registerOrResolveNativePipeline(descriptor)
);
pipelines.reconcile(catalog.snapshot());

GpuPipelineResource pipeline = pipelines.find(pipelineId).orElseThrow();
```

The resolver receives the full portable `RenderPipelineDescriptor` and is
responsible for producing or retrieving the corresponding native Minecraft
pipeline declaration. It can apply application-specific shader loading,
pipeline registration, fixed-function state, and native extensions. The store
validates shader stages and descriptor references against the complete catalog
before reconciliation. It does not claim to compile shader source by itself:
compilation remains tied to Minecraft's active render-pass layout and is
queried through `GpuPipelineResource.compiled` or
`compiledIfAvailable`.

The store and wrappers do not own native pipeline declarations. Resolver and
Minecraft pipeline-cache ownership remains unchanged when a catalog entry is
removed or replaced.


## Shader source resolution

Fabric and NeoForge expose the same `ShaderSourceResolver` API. It resolves
a `ShaderDescriptor.source()` identifier through the caller's active
Minecraft `ResourceManager`, so the caller can use the current resource-pack
stack after reload. The resolver strips an optional UTF-8 BOM and injects
descriptor defines in deterministic order, placing them after an initial
`#version` directive when present. It returns immutable source metadata
(shader ID, source ID, stage, entry point, and expanded source text).

This is the source-loading boundary, not a compiler. The returned source can
be passed into the target Minecraft shader/pipeline registration mechanism or
a custom backend compiler. Compilation, reflection, and native pipeline cache
ownership remain with that integration; the resolver does not silently assume
that every shader stage or source language is accepted by every driver.


## Shader source resolution

Fabric and NeoForge expose the same \`ShaderSourceResolver\` API. It resolves
a \`ShaderDescriptor.source()\` identifier through the caller's active
Minecraft \`ResourceManager\`, so the caller can use the current resource-pack
stack after reload. The resolver strips an optional UTF-8 BOM and injects
descriptor defines in deterministic order, placing them after an initial
\`#version\` directive when present. It returns immutable source metadata
(shader ID, source ID, stage, entry point, and expanded source text).

This is the source-loading boundary, not a compiler. The returned source can
be passed into the target Minecraft shader/pipeline registration mechanism or
a custom backend compiler. Compilation, reflection, and native pipeline cache
ownership remain with that integration; the resolver does not silently assume
that every shader stage or source language is accepted by every driver.


Define expansion is implemented in the backend-neutral
`ShaderSourcePreprocessor` core utility and covered by unit tests. It handles
leading whitespace/comments before a GLSL `#version` directive, preserves
caller-specified define order, and rejects multiline values. It is explicitly
a GLSL-like textual preprocessing helper, not a universal source-language
transformer; non-GLSL backends should bypass it.


### Resolving pipeline shader pairs

Both loader modules expose ShaderSourceResolver.resolvePipeline. It accepts a RenderPipelineDescriptor, the descriptor collection from one catalog snapshot, and the active Minecraft ResourceManager. It validates both shader references and their vertex/fragment stages before loading either source, then returns one immutable ResolvedPipelineShaders value. Missing or incorrectly staged declarations fail before a partial result is produced. This is a source-resolution boundary, not a compiler: Minecraft's registered RenderPipeline path still owns shader-language compilation, reflection, and GPU pipeline creation. Native pipeline integrations remain free to use their own shader stages and compilation flow.


### Source-aware pipeline realization

`GpuPipelineResourceStore.withShaderSources(...)` creates a source-aware realization path in both loader modules. Its `reconcile(snapshot, resourceManager)` resolves and validates the vertex/fragment source pair from the same catalog snapshot, then passes that immutable pair to the supplied `ShaderAwarePipelineResolver`. The resolver owns the native Minecraft pipeline registration/compilation strategy. Resolved source content participates in an internal realization descriptor's equality, so a resource-pack edit invalidates and rebuilds the affected pipeline even when the public `RenderPipelineDescriptor` did not change. The ordinary `PipelineResolver` path remains available for integrations that own shader loading themselves. The source-aware path does not claim to compile arbitrary shader languages: the callback must translate the source pair using a supported native or external compiler path and return a registered Minecraft `RenderPipeline`.


## Creating native Minecraft pipelines

Both loader modules expose the same `GpuPipelineFactory`. It turns a validated
`RenderPipelineDescriptor` and its source-resolved shader pair into a native
Minecraft `RenderPipeline` declaration, then wraps it as a
`GpuPipelineResource`:

```java
GpuPipelineResourceStore pipelines = GpuPipelineResourceStore.withShaderSources(
    (descriptor, shaders) -> GpuPipelineFactory.create(
        descriptor,
        shaders,
        builder -> builder
            .withVertexBinding(0, myVertexFormat)
            .withColorTargetState(myColorTargetState)
            .withDepthStencilState(myDepthStencilState)
            .withBindGroupLayout(myBindGroupLayout)
    ).pipeline()
);
```

The factory supplies a stable pipeline identifier, resolves the Minecraft
shader-program identifiers, maps triangle/line/point topology, applies the
portable back-face-culling intent, and translates the portable blend and depth
presets into RenderPearl state. Alpha uses Minecraft's translucent blend
function, additive uses its additive blend function, and multiplicative uses
a destination-color modulation equation. Depth comparisons map directly to
RenderPearl compare operations; DISABLED maps to ALWAYS_PASS while preserving
the separately declared depth-write flag.

The builder customizer owns shader-interface-dependent settings: vertex
formats, bind-group layouts, attachment formats, color write masks, stencil
state, push constants, and any other native pipeline features. It runs after
portable state has been applied, so it can deliberately override those
defaults. This keeps the convenience descriptor from becoming an expressive
limit.

Minecraft's pipeline declaration is compiled for a particular render-pass
subpass when `GpuPipelineResource.compiled(subpass)` is requested. The factory
does not register the declaration in a loader-global pipeline registry or
precompile it during resource reload. Callers must ensure the native pipeline
location is unique within their application and should arrange compilation
outside latency-sensitive rendering where their integration permits it.
The source-aware resolver continues to validate and track resource-pack shader
contents; the native pipeline builder references the corresponding Minecraft
shader-program identifiers, while custom backends can consume the resolved
source text directly.


## Coordinating GPU resource stores

Fabric and NeoForge expose the same `GpuRenderResourceSet` coordinator. It
owns the buffer, texture, and pipeline stores supplied to its constructor,
validates the complete immutable catalog snapshot before mutation, and
reconciles the typed stores in dependency order. The source-aware overload
also resolves pipeline shader resources against the active Minecraft
`ResourceManager`:

```java
GpuRenderResourceSet resources = new GpuRenderResourceSet(
    new GpuBufferResourceStore(),
    new GpuTextureResourceStore(),
    GpuPipelineResourceStore.withShaderSources((descriptor, shaders) ->
        GpuPipelineFactory.create(descriptor, shaders, nativeVertexFormat).pipeline()
    )
);

GpuRenderResourceSet.ReconcileResult result =
    resources.reconcile(catalog.snapshot(), resourceManager);
```

The returned result reports changes independently for buffers, textures, and
pipelines. Complete-catalog validation happens before any store is changed.
Each typed store retains its own transactional realization behavior; the
coordinator does not claim a cross-store atomic commit if a later native
allocation or pipeline resolver fails. Close the set on the render thread:
it closes pipeline, texture, and buffer stores in reverse dependency order.
The native buffer and texture allocations still enter the shared fence-backed
retirement queue, so closing a store does not synchronously destroy resources
that may still be referenced by submitted GPU work.


## Coordinator failure boundaries and retries

`GpuRenderResourceSet.reconcile(...)` is an ordered coordinator, not a transaction spanning all GPU stores. A failure in a later stage does not roll back stores that have already committed:

1. Buffers reconcile first.
2. Textures reconcile next.
3. Pipelines reconcile after textures.
4. Materials reconcile last, after dependency invalidation has been calculated.

Each store independently stages additions and replacements before committing its own map. A realization failure leaves that particular store's previous map intact, but earlier stores in the coordinator may already reflect the requested catalog snapshot. A retirement failure is different: the store has already committed its new map, and the exception reports that retirement of one or more old handles failed.

After a coordinator failure, callers should retain the desired immutable catalog snapshot and retry reconciliation against that same snapshot once the underlying failure has been addressed. Store-level reconciliation is designed to be repeatable: stores that already committed the snapshot will see no declaration delta on retry, while stores that did not commit will continue from their own last committed state. Do not infer the commit state of every store from the coordinator's exception type or from `lastSnapshot`; that field tracks the last snapshot completed by the coordinator, not a global GPU transaction.

If a texture, pipeline, or material stage fails, the coordinator invalidates cached material wrappers because their borrowed dependencies may no longer represent a coherent set. A material-stage retirement failure is the exception: the material store has already committed its replacement map, so those newly committed wrappers remain valid and the coordinator advances its snapshot bookkeeping before rethrowing the retirement error.

This behavior intentionally favors explicit partial progress and safe invalidation over pretending that native GPU allocations can be rolled back atomically. Applications should treat reconciliation failure as "the requested snapshot is not yet fully coordinated", not as proof that every underlying store still contains its previous state.


## Store-local realization generations

Each `RenderResourceStore` assigns a monotonically increasing, store-local generation to every newly realized entry. `findVersioned(id)` returns the current ID, generation, and borrowed resource together. An unchanged declaration preserves its generation; replacement and explicit device-loss recreation receive a newer generation. Removing and later re-adding an ID also receives a new generation.

Generations identify realization instances within one store lifetime; they are not catalog revisions, globally unique IDs, or GPU completion fences. They let callers distinguish an old borrowed wrapper from the current realization, but do not extend the wrapper's lifetime. The returned resource remains borrowed and must not be used after replacement, removal, store closure, or device loss. Generation overflow fails explicitly rather than wrapping and accidentally reusing an identity.

## Dependency invalidation

The core `RenderResourceDependencyGraph` indexes declaration dependencies: pipelines depend on their vertex/fragment shaders and optional vertex layout; materials depend on their pipeline and sampled textures. When a catalog snapshot changes, `GpuRenderResourceSet.ReconcileResult.invalidatedDependents()` reports the transitive consumers of added, changed, or removed declarations. The result includes consumers discovered from both the previous and new snapshots, so removing a dependency does not erase the information needed to invalidate its former consumers.

This is an invalidation signal, not an implicit material cache. Applications that cache resolved material bindings should discard and resolve the reported material IDs again after reconciliation. The framework does not retain stale GPU handles on behalf of application-owned material caches.


A pipeline's internal realization identity also includes the resolved vertex-layout declaration. Changing a layout therefore forces its native pipeline resolver to run again even when the pipeline descriptor continues to reference the same layout ID.


## Catalog-backed material binding cache

Both loader adapters provide `GpuMaterialResourceStore`. Configure it with the pipeline and texture stores and a resolver that returns `GpuMaterialResource.resolve(...)`; pass it to the four-argument `GpuRenderResourceSet` constructor. Reconciliation runs buffers, textures, pipelines, then materials, ensuring material resolution sees current dependencies. The cache rebuilds bindings when material declarations change. Dependency invalidations are also exposed through `ReconcileResult.invalidatedDependents()` for application-owned caches and auxiliary state.

The store owns binding wrappers only. `GpuMaterialResource.close()` does not close borrowed pipelines, textures, or uniform blocks. A resolver that allocates uniform blocks or other auxiliary GPU objects must manage their replacement and retirement itself; shader block names and custom layouts remain application-defined.

If texture, pipeline, or material reconciliation fails after dependency stores have begun changing, the coordinator closes cached material wrappers from both the attempted and previously committed snapshots before propagating the failure. This prevents callers holding a cached wrapper from binding dependencies that may already have been replaced or retired. The next successful reconciliation advances material invalidation generations and resolves fresh wrappers; it does not claim to roll back native resources across stores.


## GPU retirement and orderly shutdown

Lanthanum-owned buffers and textures are retired through a render-thread-only FIFO queue. A close request immediately invalidates the wrapper and enqueues the native allocation, but does not create a fence immediately: at the next end-of-extraction collection boundary, the queue groups consecutive retirements owned by the same device and creates one shared fence for the whole group. This avoids RenderPearl's prohibition on creating a fence while a render pass is open and avoids one fence allocation per resource. Minecraft 26.4's FrontendGpuDevice returns its shared frame encoder, and the fence tracks the current submission index; therefore the shared fence covers all commands recorded in that submission before the collection boundary. Normal frame extraction polls the oldest batch fence without blocking and releases every allocation in that batch only after completion. FIFO polling is valid because retirements are inserted into the same ordered device command stream. Fabric's ClientLifecycleEvents.CLIENT_STOPPING and NeoForge's ClientStoppingEvent invoke a non-blocking finalization pass on the render thread before Minecraft destroys its GPU device. The pass closes only resources whose already-created fences have signaled. It does not create new fences or wait: a shutdown callback can occur after the final frame submission, and a fence created at that point could target a submission Minecraft will never submit. Unsealed or incomplete retirements are dropped from Lanthanum's bookkeeping without closing their native handles; Minecraft's subsequent device teardown owns those remaining allocations and fences. Normal frame collection remains non-blocking and continues to release resources as soon as their fences signal. This queue manages Lanthanum-owned buffers and textures only; borrowed Minecraft pipelines and texture-manager handles remain owned by their respective providers.


## Render-pass wrapper lifetime

`GpuRenderPass.wrap(pass)` captures the GPU device active at the time the
wrapper is created. The wrapper is a borrowed facade, not an owner or lifetime
extension for the native `RenderPass`: discard it when the creating pass scope
ends, never close the pass through the wrapper, and never carry it across GPU
device replacement. Its device check runs when entering facade methods. The
`nativePass()` escape hatch intentionally bypasses those checks for direct
RenderPearl access; native references obtained from it inherit the native
pass's lifetime and must not be retained or used after that pass is closed.
Lanthanum cannot police calls made directly through an escaped native reference.

## GPU device loss and resource-set recovery

A `GpuRenderResourceSet` records the identity of the RenderSystem device used for its first reconciliation. If the active device identity changes, ordinary reconciliation fails fast instead of reusing native handles created by the previous device.

After the old device has actually been destroyed and Minecraft exposes a replacement device, call `recreateAfterDeviceLoss(snapshot)` (or its `ResourceManager` overload for source-aware pipelines). Recovery abandons old buffer and texture handles without attempting to close them through the replacement device, invalidates cached material binding wrappers, and re-realizes buffers, textures, pipelines, and materials from the immutable catalog. The method requires a different active device identity; it is not a way to recover from a device-loss exception while Minecraft still exposes the failed device.

This is an explicit recovery boundary, not an automatic device-reset hook. Minecraft 26.4's public RenderSystem API exposes the active device but does not provide Lanthanum with a general-purpose device-recreated lifecycle event or guarantee that the client can continue after a backend device-loss failure. The host application must own that lifecycle and invoke recovery only after old-device teardown. Resources allocated by application callbacks outside Lanthanum's stores must be recreated by those callbacks. The retirement queue tags every pending fence and deferred close action with the device that created it. Normal collection and orderly shutdown drain reject a queue head belonging to another active device rather than polling or closing it through the replacement. During explicit device-loss recovery, the resource set removes only the lost device's pending retirement records without awaiting or closing their fences/resources; destruction of the lost device is responsible for native teardown. This abandonment is intentionally not a general-purpose cleanup operation and must only run after old-device destruction. No recovery path may wait on old-device fences or close old-device allocations through the new device.


## Retained GPU upload data

The buffer and texture resource stores expose `upload(...)` methods that perform an upload and retain the immutable CPU-side upload value. If reconciliation replaces a native allocation, or the owning device is lost and the resource set is explicitly recreated, the store replays retained uploads in their original order after realizing the replacement resource. This restores the last state represented by the retained upload sequence, including partial byte/pixel updates.

Replay data is intentionally opt-in and consumes CPU memory for the bytes needed to reconstruct the last uploaded state. Buffer uploads whose byte ranges overlap or touch are compacted into one range, with later writes taking precedence; texture uploads to the exact same mip and rectangle replace the earlier journal entry. This prevents repeated updates to the same regions from growing the journal indefinitely, while distinct texture rectangles remain separate entries. Call `clearReplayData(id)` when the application no longer needs automatic restoration; the current GPU contents remain unchanged, but future replacements start without that replay history. Direct calls to `GpuBufferResource.upload` or `GpuTextureResource.upload` bypass the store journal and are not recoverable. Dynamic resources whose contents are produced continuously should use the store upload path or rebuild them from application-owned source data after recovery. Upload replay occurs on the render thread as part of store reconciliation and does not make device-loss recovery automatic.

## Device ownership of resource handles

Lanthanum buffer and texture wrappers retain the identity of the GPU device that created their native allocations. Every operation that exposes or updates a native handle verifies that the same device is still active. A wrapper from a previous device therefore fails fast instead of being passed to the replacement device's command encoder. Device-loss recovery must go through the owning `GpuRenderResourceSet` and its explicit `recreateAfterDeviceLoss` path; callers must not retain native slices, views, or buffers across that boundary.


## Borrowed native GPU handles

The native objects returned by `GpuBufferResource.nativeBuffer()`,
`GpuTextureResource.textureView()`, and `GpuTextureResource.sampler()`
are borrowed handles. The Lanthanum resource wrapper remains their sole
owner; callers must not close those native objects independently.

A borrowed handle is valid only while its originating wrapper is open and
the GPU device that created it is still the active device. Do not cache a raw
handle beyond that interval, pass it to work recorded against another device,
or use it after calling `close()`. Closing the wrapper invalidates the
Lanthanum API immediately and schedules native destruction through the
retirement queue; fence-deferred destruction does not extend the public
lifetime of the borrowed handle.

The wrapper can enforce its checks only when callers use wrapper methods.
Once a raw RenderPearl object has escaped, Lanthanum cannot intercept calls
made through it or revoke references retained by application code. This
escape hatch is intentional for advanced integrations, but its lifetime
contract is the caller's responsibility. If an integration needs to retain
resource identity across frames or device recreation, retain the
`RenderResourceId` or application-owned source data and resolve a fresh
wrapper from the resource store instead of retaining the native handle.


## Stable logical GPU resource references

Fabric and NeoForge resource stores expose `reference(RenderResourceId)`
for buffers, textures, pipelines, and materials. A `GpuResourceReference`
retains only the backend-neutral resource ID and resolves the store's current
realization on each `resolve()` or `require()` call. Keep this logical
reference across ordinary catalog reconciliation and explicit GPU-device
recreation instead of caching a realized wrapper.

The value returned by `resolve()` or `require()` is still a borrowed
realization. It can become stale immediately after a later reconciliation,
resource replacement, store close, or device replacement. Resolve close to
the point of use and do not keep the returned wrapper as long-lived state.
A reference does not pin a resource, prevent retirement, or make native
handles safe to retain. It also does not make a missing resource appear:
`resolve()` returns an empty optional and `require()` throws when the ID
is not currently realized. Material wrappers invalidated after a failed
cross-store reconciliation are treated as unavailable by the material
store's `find()` and logical references, even if their internal cache entry
is retained until the next successful reconciliation.

For consumers that use several resources as one unit, both loader integrations
also expose `GpuResourceDependencySnapshot`. Build one by capturing each
`GpuResourceReference` used by the operation. Capturing and validation are
render-thread-only; unrealized references fail immediately and duplicate IDs
are rejected. `isCurrent()` provides a point-in-time query,
`staleDependencies()` returns replaced or removed logical IDs in capture
order, and `requireCurrent()` throws with those IDs when any dependency is stale.

A `GpuRenderPass` can enforce this snapshot at its facade boundary:
call `pass.trackDependencies(snapshot)` before binding resources. The pass
validates immediately and again before every later facade operation, including
draw calls. When a binding uses an ID present in the snapshot, the facade also
checks that the exact captured wrapper is being bound; passing an older wrapper
for the same logical ID is rejected even if the caller retained it. IDs not in
the snapshot remain permitted, allowing application-owned resources such as
standalone uniform blocks to coexist with catalog-managed resources. Include
every catalog-managed dependency whose lifetime must be checked. Replacing the
tracked snapshot replaces the previous one. The check remains point-in-time and
does not pin resources, prevent reconciliation, or make a successful check a
lifetime lease. Do not reconcile concurrently with render commands; use the
facade synchronously on the render thread. Direct calls through `nativePass()`
bypass dependency validation, so applications using that escape hatch remain
responsible for checking and respecting resource lifetimes themselves.

A captured versioned resolution can be checked with
`isCurrent(resolution)`, or refreshed conditionally with
`resolveIfCurrent(resolution)`. These methods compare the logical ID, store-local
generation, and realized wrapper identity in one current lookup. A mismatch
returns `false` or an empty optional rather than treating a replaced wrapper
as current. This is only a point-in-time validation: it is not a lock, does not
prevent a subsequent reconciliation, and does not extend the borrowed
wrapper's lifetime. Call it on the required render thread and use the returned
resolution immediately; callers must still obey the wrapper/device lifetime
rules above.

The resource-set coordinator also compares pipeline realization generations,
not wrapper object references, when deciding whether dependent materials need
re-resolution. This makes dependency invalidation explicitly follow the
store's realization identity, including source-aware shader reloads and device
recreation.

A stable `GpuResourceReference` can now expose this identity without pinning a
native wrapper. `resolveVersioned()` returns an optional resolution containing
the logical resource ID, the store-local generation, and the current borrowed
wrapper; `requireVersioned()` provides the throwing form. The existing
`resolve()` and `require()` methods remain convenience APIs that return only
the borrowed wrapper. Resolve again after reconciliation or device recreation.


## Render-pass resource-use inventory

`GpuRenderPass.referencedResourceIds()` returns distinct logical resource IDs successfully bound through the facade, preserving first-use order. `referencedResources()` additionally returns `ResourceUse` entries containing the ID and, when that ID was included in the tracked dependency snapshot, its captured store-local realization generation. An empty generation means the resource was not captured (for example, an application-owned binding). This is a pass-local inventory intended for diagnostics and application-level submission bookkeeping. It contains logical identity only: it does not retain wrappers, prevent resource replacement, pin native allocations, or establish that a GPU submission has completed. Repeated bindings appear once, at their first successful bind; the inventory does not attribute resources to individual draw calls. Bindings issued through `nativePass()` are intentionally invisible to the inventory. Do not use this list as a substitute for fence-backed retirement or as proof that a resource is safe to destroy.

## Submission-group resource inventory

Fabric and NeoForge expose `GpuSubmissionResourceTracker` for applications that
need to aggregate the logical resource inventories of several
`GpuRenderPass` instances into one host-defined submission group. Create a
tracker on the render thread, call `record(pass)` for each pass contributing
commands to that group, and call `finish()` to obtain an immutable
`Snapshot`. Resource IDs are deduplicated in first-use order.

When a logical ID is observed with two different captured generations,
`record` rejects the pass rather than silently describing a mixed
realization. If any observation for an ID has no captured generation, the
aggregate generation is reported as unknown. Recording is atomic per pass: a
generation conflict does not partially add that pass's inventory. A tracker
belongs to the GPU device active at construction and cannot cross device
replacement; create a new tracker for the replacement device.

A finished snapshot can be compared with a current
`GpuResourceDependencySnapshot` using `staleResources(...)` and
`isFullyCurrentAgainst(...)`. This checks captured generations against the
current realized dependencies; `unverifiedResources()` lists application-owned
or otherwise uncaptured bindings. A snapshot is fully current only when there
are no stale or unverified entries. This is a point-in-time validation, not a
lease, and it does not prevent a later reconciliation.

The grouping boundary is supplied by the host application. The tracker does
not submit commands, inspect Minecraft's internal submission scheduler, create
GPU fences, retain native resources, or establish GPU completion. Its snapshot
is diagnostic/application bookkeeping only. Continue to use the fence-backed
retirement queue for native allocation lifetime, and do not treat a recorded
resource ID or generation as proof that a resource is safe to destroy.
