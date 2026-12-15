# Rendering Architecture

## Core rule

Lanthanum must render through the rendering abstractions supported by the selected Minecraft version and loader. It must not assume that direct OpenGL calls, a particular framebuffer API, or an old GUI callback is stable across Minecraft releases.

Minecraft's renderer has changed substantially across recent releases, including extraction/submission separation and render-state-oriented APIs. The rendering adapter therefore belongs behind a narrow interface and must be validated against the exact target version.

## Backend-neutral model

The core has a backend-neutral UI draw-command layer. `UiRenderExtractor` walks the retained tree parent-first and emits an immutable `UiRenderList`. `UiVisual` is the custom component escape hatch. In addition to built-in rectangle, text, and image commands, custom visuals can emit `CustomGeometryCommand`: an immutable indexed triangle mesh in absolute logical UI coordinates. Commands describe intent and never issue graphics calls.

`UiMeshBuilder` assembles arbitrary indexed triangles. `UiPathBuilder.strokePolyline` converts a logical polyline into a triangle mesh, including constant-width segment geometry and bounded miter joins. Quadratic and cubic Bézier helpers provide bounded sampling into the same tessellator. It is a convenience tessellator, not a restriction on the custom drawing model: a visual can still emit any valid indexed triangle mesh. Mesh vertices carry normalized UV coordinates and optional per-vertex RGBA colors. The current Fabric adapter uses per-vertex colors but does not yet sample textures from the UV attributes.

The built-in `UiCallout` presentation component composes a card with a connector line. Its connector is tessellated into the same backend-neutral indexed-mesh command used by arbitrary custom visuals, so it is not a renderer-specific decoration. Callout placement can be explicit or delegated to `UiCalloutPlacement`, a deterministic renderer-independent solver. It tests the four cardinal sides, clamps each card to a supplied viewport, and minimizes occupied-rectangle overlap before considering anchor distance and the preferred side. For groups, `UiCalloutPlacement.placeAll(...)` applies the same solver in input order and adds each accepted card to the obstacle set for subsequent cards. This is a deterministic greedy strategy rather than a global optimum; 3D projected-anchor placement remains future work. The first Fabric consumer maps custom mesh positions through the surface UV mapping and submits triangles through Minecraft's deferred custom-geometry collector. This supports arbitrary 2D triangle silhouettes, line art, diagrams, connector paths, and tessellated illustrations on flat or curved UI surfaces. Custom command types can be handled by Fabric mods through `FabricUiRenderers.register(...)` and `FabricUiCommandRenderer<C>`. The registered handler receives the immutable command, captured surface/UI snapshots, transformed `PoseStack`, and deferred `SubmitNodeCollector`; it can submit its own geometry, text, or other supported render nodes. Registration is explicit and disposable, duplicate exact command classes are rejected, and the first compatible registration wins. This is a Fabric-specific SPI, not yet a cross-loader contract. Custom shader/material resource registration, texture sampling, depth layers, and native 3D renderer registration remain future extensions. A custom `UiVisual` can emit multiple commands to layer shapes and colors.

A platform frame snapshot may additionally contain:
- surface batches with local dimensions and material references;
- text/image draw items;
- native mesh or primitive submissions;
- clipping and depth policies;
- transforms and opacity;
- resource handles rather than raw GPU objects.

The platform adapter translates this snapshot into the target renderer's supported render-state and submission model.

## Minecraft 26.4 / Fabric lifecycle

The Fabric 26.4 adapter must use the current level-render lifecycle rather than older world-render callback examples:

1. Extract scene/UI state through `LevelExtractionEvents` and produce immutable, thread-safe frame data.
2. Keep references to live world objects out of the extracted frame data.
3. Consume the prepared data from an appropriate `LevelRenderEvents` render-pass callback.
4. Use the Minecraft GPU abstractions and pipeline contracts for the target version.
5. Retire GPU resources according to the renderer's lifecycle; do not release resources while submitted work may still be in flight.

The Fabric adapter consumes `SpatialFrameSnapshot` in `COLLECT_SUBMITS` and submits surface and UI geometry through the deferred custom-geometry path. The current prototype uses the debug-quad pipeline as a diagnostic material. Fabric and NeoForge implementations must be validated independently.

## Current Fabric adapter status

The Fabric client entrypoint registers extraction and submit hooks. Extraction updates the shared client runtime and captures an immutable `SpatialFrameSnapshot`; the submit phase consumes only that snapshot. Surface triangles, filled/stroked rectangles, and custom triangle meshes are submitted through Minecraft's deferred custom-geometry collector. The prototype uses a diagnostic cyan surface tint and debug-quad material.

Rectangle primitives are sampled on an 8 × 8 UV grid and mapped through the captured triangle mesh. Text commands are submitted through Minecraft's deferred text collector with logical font sizing, ARGB color, and start/center/end alignment. Text is currently placed on a tangent-aligned planar approximation at its starting UV. Glyph-by-glyph curvature, clipping, rich formatting, image commands, real material selection, pointer input integration, and in-game validation remain outstanding.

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

The API should permit custom geometry and materials. Built-in geometry is only a convenience layer.

## Materials and effects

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
