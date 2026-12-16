# Public Mod API and Extension Points

## API stability

The API is pre-1.0 and may evolve. Public packages must be separated from internal implementation packages. Breaking changes before 1.0 are allowed but must be documented in release notes and migration notes.

## Desired developer flow

A typical future integration should look conceptually like this (illustrative only; names are not yet a stable contract):

    SpatialScene scene = lanthanum.scenes().create();
    scene.root().add(new PanelComponent(/* layout and content */));

    lanthanum.presentation().attach(
        scene,
        Placement.world(position, rotation, scale)
    );

    scene.onEvent(ButtonPressed.class, event -> {
        // Send a validated request through the owning mod's game integration.
    });

This snippet describes the intended high-level integration, not a currently implemented facade API. The platform-independent core does already provide lower-level prototype classes described below.

## Implemented core prototype

The following classes exist in the internal `core` module, but are not yet a stable public API. They demonstrate the retained UI, event, layout, render extraction, and spatial input model:

```java
import dev.chunkover.lanthanum.core.geometry.Bounds2;
import dev.chunkover.lanthanum.core.ui.UiElement;
import dev.chunkover.lanthanum.core.ui.layout.Size2;
import dev.chunkover.lanthanum.core.ui.render.ColorRgba;
import dev.chunkover.lanthanum.core.ui.render.CustomGeometryCommand;
import dev.chunkover.lanthanum.core.ui.render.UiMeshBuilder;
import dev.chunkover.lanthanum.core.ui.render.UiMeshVertex;
import dev.chunkover.lanthanum.core.ui.render.UiPathBuilder;
import dev.chunkover.lanthanum.core.ui.render.UiPoint;
import dev.chunkover.lanthanum.core.ui.render.UiRenderExtractor;
import dev.chunkover.lanthanum.core.ui.render.UiRenderList;
import dev.chunkover.lanthanum.core.ui.widget.UiButton;
import dev.chunkover.lanthanum.core.ui.widget.UiPanel;
import dev.chunkover.lanthanum.core.ui.widget.UiText;

public final class ExampleUi {
    public static UiRenderList createFrameCommands() {
        UiElement root = new UiElement()
            .setBounds(new Bounds2(0, 0, 320, 180))
            .setHitTestEnabled(false);

        UiPanel panel = new UiPanel(
            new Size2(320, 180), new ColorRgba(0.08, 0.10, 0.14, 0.92), 12
        );
        panel.setBounds(new Bounds2(0, 0, 320, 180));

        UiText heading = new UiText(
            "Lanthanum", new Size2(240, 32), 20, ColorRgba.WHITE
        );
        heading.setBounds(new Bounds2(16, 16, 256, 48));

        UiButton button = new UiButton("Continue", new Size2(120, 36))
            .setOnClick(() -> { /* enqueue this mod's action */ });
        button.setBounds(new Bounds2(16, 120, 136, 156));

        root.addChild(panel);
        panel.addChild(heading).addChild(button);

        UiRenderList commands = new UiRenderExtractor().extract(root);
        root.close();
        return commands;
    }
}
```

A `SpatialNode` may associate one retained UI root with its surface using `setUiRoot(uiRoot)`. This is a non-owning association: the scene node does not close or otherwise manage the UI tree. During `SpatialFrameExtractor.extract(runtime)`, the extractor copies its logical dimensions and immutable `UiRenderList` into the surface's `SpatialUiSnapshot`. UI coordinates map to normalized surface UVs. The core also provides `SpatialUiRouter` to map a scene ray hit to a registered UI root. Registration requires root bounds to begin at (0, 0) and match the logical width/height. `SpatialNode.setSurfaceBounds` installs a flat local-Z=0 surface; `setSurfaceGeometry` accepts a custom `SurfaceGeometry` that returns a local hit point and normalized UV coordinates. The renderer's surface parameterization must use the same UV convention.

The Fabric adapter exposes a shared client runtime through `LanthanumCommon.clientRuntime()`. Call it on the client thread, create a `SpatialInstance` with a placement strategy, then configure its scene root with a surface and optional UI root. The Fabric submit phase consumes immutable snapshots from this runtime and currently renders surface meshes, filled/stroked rectangles, custom triangle meshes, and basic text through prototype deferred render paths. Image commands carry typed resource IDs and normalized source regions. Both loader artifacts now expose the identically named `UiTextureResolver.resolve(RenderResourceId)` / `resolve(String)` API, which delegates lookup to Minecraft's `TextureManager` and returns its `TextureHandle`. The returned handle remains Minecraft-owned; callers must not close it. This establishes texture lookup and inherits Minecraft's resource reload/retirement lifecycle, but the built-in image sampling path is still outstanding. Production materials, input integration, and in-game validation also remain outstanding. A click callback must not assume server authority; gameplay-changing requests still require server validation.

## Public API categories

- Scene creation, attachment, visibility, and disposal.
- Node transforms and hierarchy.
- UI component construction and layout.
- Theme and style tokens.
- Custom component and layout registration.
- Custom surface mapping and hit testing.
- Custom renderer/material registration.
- Stable resource identifiers and immutable texture requirements.
- Placement policies.
- Input/event subscriptions.
- Capability discovery and diagnostics.
- Optional synchronization helpers.

## Presentation policy

Lanthanum does not prescribe semantic UI presentations such as callouts, charts, dashboards, diagrams, editors, or tooltips. These are application-level compositions owned by the consuming mod. Built-in widgets and drawing helpers are optional conveniences, never the ceiling of what a mod can render.

The framework's responsibility is to expose extensible scene, surface, input, extraction, and rendering contracts. A mod must be able to introduce its own immutable render-command types and route them to platform rendering implementations. The command model must not be limited to the built-in rectangle, text, image, or triangle-mesh commands.

## Extension points

### Components

A component defines measurement, semantics, state, and optional render contribution. It may provide custom hit geometry.

A custom visual can emit one or more immutable `UiRenderCommand` implementations. `CustomGeometryCommand`, `UiMeshBuilder`, and `UiPathBuilder` are convenience tools for indexed triangle geometry and common path tessellation; they are not the complete rendering model or a requirement to express every visual as triangles. A mod may define higher-level commands for its own rendering needs, including specialized geometry, texture-backed content, custom materials, shader effects, render targets, clipping, compositing, depth behavior, or native 3D submissions. The platform adapter must provide an extension route for those commands rather than forcing them through a fixed list of primitive types.

The Fabric adapter maps mesh positions onto the spatial surface and submits per-vertex colors. For command types beyond the built-in core commands, Fabric and NeoForge mods register a `UiCommandRenderer<C>` with the loader-local `UiRenderers.register(MyCommand.class, renderer)`. The two loader modules intentionally publish the same fully qualified API names from their own source sets; no loader-native renderer types are moved into `common`. Registrations may specify a priority. Dispatch selects the highest-priority compatible renderer, then the most specific command type, preserving registration order for ties. The callback receives the immutable command, captured `SpatialSurfaceSnapshot` and `SpatialUiSnapshot`, the current transformed `PoseStack`, and Minecraft's `SubmitNodeCollector`. It should submit through Minecraft's deferred collector and must not issue immediate GPU calls. Registrations return an `AutoCloseable` handle and duplicate registrations for the same command class are rejected. The first registered compatible handler receives the command.

Example (illustrative; a mod defines its own immutable `UiRenderCommand` implementation and actual render submission):

```java
FabricUiRenderers.register(MyArcCommand.class, (command, surface, ui, poseStack, collector) -> {
    collector.submitCustomGeometry(poseStack, myRenderType(),
        (pose, vertices) -> emitArc(command, pose, vertices));
});
```

The identical `dev.chunkover.lanthanum.api.client.render.UiCommandRenderer`, `UiRenderers`, and `UiTextureResolver` types are compiled independently in the Fabric and NeoForge artifacts. The callback currently uses Minecraft's shared deferred submission types; each loader owns its registry implementation and integration lifecycle. Fabric dispatch is connected to the active spatial renderer. NeoForge registration is now exposed, while its world-render dispatch remains pending validation against the 26.4 NeoForge render lifecycle. Texture sampling, shader/material resource management, render-target integration, advanced compositing, and native 3D renderer registration are not implemented yet. Custom visuals and custom commands must contain immutable extraction data and must not retain live Minecraft world, scene, or UI objects.

### Texture lookup

`UiTextureResolver.resolve(RenderResourceId)` and its `String` overload are available from `dev.chunkover.lanthanum.api.client.render` in both loader artifacts. They resolve the identifier through `Minecraft.getInstance().getTextureManager().getTexture(...)` and return a `net.minecraft.client.renderer.texture.TextureHandle`, exposing the current `textureView()` and `sampler()` for a loader-native deferred pipeline. Call from the render submission phase. The returned handle is owned by Minecraft and must never be closed by the caller. This uses Minecraft's provider/reload lifecycle and its missing-texture fallback; it does not yet implement Lanthanum-owned texture allocation, custom texture uploads, or the built-in `ImageCommand` sampling renderer.

### Layout

A layout implementation measures children and assigns local rectangles. It must be deterministic for identical inputs.

### Surface mapping

A custom surface defines mapping from logical 2D coordinates to 3D geometry and inverse ray intersection. Visual and input mappings must be paired.

### Renderer/material and resources

A renderer emits backend-neutral render items. A material declares capabilities and resource requirements. The core resource package provides `RenderResourceId` for stable namespaced identity, `TextureDescriptor` for immutable texture requirements, `TextureFormat` for requested storage, and `TextureSampling` for sampler policy. These types deliberately contain no Minecraft resource classes, native GPU handles, or mutable allocation state. `RenderResourceCatalog` manages descriptor registration and produces immutable snapshots for render extraction; registration handles are closeable and duplicate IDs are rejected. Platform-specific GPU objects remain private to the loader adapter, which resolves descriptors and owns upload, reload, synchronization, and retirement. Descriptor acceptance does not imply that a particular format or size is supported on every device; adapters must report unsupported capabilities explicitly.

### Placement

A placement strategy maps a scene's local transform into world space each update. It must be deterministic and avoid world access from render submission callbacks.

### Input source

An input adapter converts platform input into pointer rays and key/text events. Optional sources are capability-gated.

## Compatibility contract

- Public API types should avoid Fabric/NeoForge types.
- Minecraft-specific convenience adapters may be published separately.
- Optional capabilities are queried, not assumed.
- Third-party mods must be able to run without optional effects or input providers.
- No undocumented reliance on private fields or mixin injection into unrelated mods.

## Naming and packaging

Root package: dev.chunkover.lanthanum.

Public packages should use api namespaces; implementation packages should use internal. The initial core package is intentionally small and may be reorganized before 1.0.
