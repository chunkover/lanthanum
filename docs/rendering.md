# Rendering Architecture

## Core rule

Lanthanum must render through the rendering abstractions supported by the selected Minecraft version and loader. It must not assume that direct OpenGL calls, a particular framebuffer API, or an old GUI callback is stable across Minecraft releases.

Minecraft's renderer has changed substantially across recent releases, including extraction/submission separation and render-state-oriented APIs. The rendering adapter therefore belongs behind a narrow interface and must be validated against the exact target version.

## Backend-neutral model

The core now has a small backend-neutral UI draw-command layer. `UiRenderExtractor` walks the retained tree parent-first and emits an immutable `UiRenderList`. `UiVisual` is the custom component escape hatch; the built-in command types currently represent filled rectangles, stroked rectangles, text, and images. These commands describe intent and do not issue graphics calls.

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
4. Use the Minecraft/RenderPearl GPU abstractions and pipeline contracts for the target version.
5. Retire GPU resources according to the renderer's lifecycle; do not release resources while submitted work may still be in flight.

The exact callback and pipeline integration remains platform code. The Fabric and NeoForge implementations must be validated independently. The Fabric adapter now consumes `SpatialFrameSnapshot` in `COLLECT_SUBMITS` and submits its surface meshes through Minecraft's deferred custom-geometry path. The implementation currently uses the debug-quad pipeline as a prototype material.

## Current Fabric adapter status

The Fabric client entrypoint registers two lifecycle hooks:
- `LevelExtractionEvents.END_EXTRACTION` advances the extracted-frame sequence after vanilla render-state extraction;
- `LevelRenderEvents.COLLECT_SUBMITS` records the latest extracted sequence and submits a diagnostic quad through `LevelSubmitContext.submitNodeCollector().submitCustomGeometry(...)`.

The diagnostic is a small, opaque, camera-relative quad placed in front of the current view. It uses Minecraft's built-in `RenderTypes.debugQuads()` pipeline and the deferred submit path; it does not issue immediate GPU calls. This remains a renderer smoke test, not yet a Lanthanum scene: it is not world-anchored, does not consume `SpatialFrameSnapshot` or `UiRenderList`, and has no input handling or user-facing API. The core now produces the immutable scene and UI snapshots described below; the next adapter step is to consume those snapshots in the Fabric submit path and replace this hard-coded quad.

## Immutable spatial frame extraction

The core now provides `SpatialFrameExtractor`, which traverses available runtime instances and captures visible surface geometry into an immutable `SpatialFrameSnapshot`. Each `SpatialSurfaceSnapshot` contains a node identifier, the resolved world transform, interactivity metadata, local-space vertices with normalized UVs, and triangle indices. No live scene node or custom geometry object is retained in the snapshot.

The default tessellation is 16 × 16 segments per surface and can be configured per extractor (1–256 segments per axis). A custom `SurfaceGeometry` is renderable through this generic path only when its `pointAt(u, v)` method supplies a complete parameterization. Geometry that is hit-testable but does not expose points is deliberately omitted from rendering. This keeps input-only shapes valid without inventing a visual mesh.

Tessellation currently runs during extraction on the runtime's owning thread. The resulting values are safe to hand to a platform submission phase. A node may now reference a retained UI root through `SpatialNode.setUiRoot`. The node does not own the UI tree's lifecycle; the caller remains responsible for closing it. During frame extraction, the extractor captures the root's logical width/height and an immutable `UiRenderList` into `SpatialUiSnapshot`. The snapshot contains only value data and commands, never live `UiElement` references. The logical UI rectangle maps to the surface's normalized UV domain. This completes the core-side association. The Fabric submit adapter now consumes the snapshots for surface geometry and rectangle UI primitives; it does not yet render text or image commands.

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
