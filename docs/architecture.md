# System Architecture

## Layer overview

Lanthanum is split into layers with one-way dependencies:

    Third-party mods
          |
    Public API / UI Framework
          |
    Spatial Runtime (placement, scene lifecycle, input routing)
          |
    Core Model (geometry, transforms, scene graph, bounds)
          |
    Platform Services (camera, world, render scheduling, resources)
          |
    Minecraft rendering adapter / loader adapter

The Core Model must not depend on Minecraft classes, loader APIs, GPU objects, or client singleton state. UI Framework may depend on Core Model. Spatial Runtime coordinates UI and platform services through interfaces. Platform modules implement those interfaces.

## Planned repository modules

| Module | Responsibility | Dependency policy |
|---|---|---|
| lanthanum-core | Math, transforms, rays, bounds, scene graph, hit testing | Java only |
| lanthanum-ui | Components, layout, state, focus, event routing, built-in widgets | Core |
| lanthanum-runtime | Scene lifecycle, placement, window manager, frame snapshots | Core + UI |
| lanthanum-render-api | Backend-neutral render commands, materials, resource handles | Core + UI |
| lanthanum-minecraft-common | Shared Minecraft-facing integration contracts | Runtime + render API |
| lanthanum-fabric | Fabric entrypoint and platform adapter | Common + Fabric APIs |
| lanthanum-neoforge | NeoForge entrypoint and platform adapter | Common + NeoForge APIs |
| lanthanum-testkit | Deterministic fake platform, scene and input test utilities | Core/runtime |

The exact module boundaries may be adjusted after a vertical-slice prototype. Do not create empty modules merely to match this table.

### Current repository layout

The repository currently has four Gradle modules: `lanthanum-core` (pure Java 21 core, including scene/UI/render-command packages), `common` (Minecraft 26.4 common bootstrap on Java 25), `fabric` (Fabric entrypoint and build adapter), and `neoforge` (NeoForge entrypoint and build adapter). The Fabric loader captures immutable spatial frame snapshots during extraction and consumes them in the submit phase through Minecraft's deferred collectors. Its current prototype submits surface triangles, filled/stroked UI rectangles, basic text, and custom indexed UI triangle meshes through the debug-quad path. The Fabric adapter also exposes a custom UI command renderer SPI and Minecraft-owned texture lookup. The NeoForge module has matching bootstrap, extraction, and custom-geometry submission hooks plus matching API declarations, but its world-render dispatch and runtime behavior still require independent validation. Interactive camera-ray input, built-in image sampling, production material/shader integration, full resource lifecycle validation, and in-game visual testing remain release blockers. The finer-grained `lanthanum-ui`, `lanthanum-runtime`, and `lanthanum-render-api` rows above remain logical decomposition targets, not separate artifacts.

## Dependency direction

- Public APIs must not expose internal renderer implementation classes.
- Core must never import a Minecraft package.
- UI must not directly issue GPU calls.
- Input routing must not depend on a concrete renderer; it consumes scene geometry and input snapshots.
- Rendering adapters must not mutate UI component state while submitting draw work.
- Loader-specific code must remain in loader modules.
- Optional integrations must be discovered through explicit capabilities, not hard casts to another mod's classes.

## Runtime data flow

1. A mod creates or updates a scene through the public API.
2. The UI/runtime layer processes state changes and layout on the designated client thread.
3. A frame extraction step creates immutable render and interaction snapshots.
4. The platform adapter submits render data through the supported Minecraft rendering lifecycle.
5. Input is converted into a world-space ray or equivalent pointer sample.
6. The core performs geometric hit testing; the UI router dispatches events to the selected component.
7. Any gameplay-affecting action is represented as a validated request to the authoritative game side.

## Two rendering backends

The framework supports two distinct but interoperable paths:

- **Surface backend:** UI content is represented in local 2D coordinates and displayed on a 3D surface. This is appropriate for text, lists, forms, menus, and conventional controls.
- **Native spatial backend:** components contribute 3D geometry and spatial interaction volumes. This is appropriate for manipulators, radial controls, world markers, and depth-aware interfaces.

A scene may combine them. A surface panel can contain native 3D decorations or controls, provided depth ordering and hit-test precedence are explicit.

## Architectural invariants

1. Rendering and input use the same scene transforms.
2. A node's local coordinate system is stable and documented.
3. GPU resources are created, used, and destroyed only in valid platform lifecycle phases.
4. UI state mutation is serialized on the UI/client thread unless an API explicitly documents otherwise.
5. Render snapshots are immutable after extraction.
6. No server-authoritative action is trusted solely because the client emitted a UI event.
7. Optional features are capability-gated and have graceful fallback behavior.
