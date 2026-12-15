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
import dev.chunkover.lanthanum.core.ui.widget.UiCallout;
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

The Fabric adapter exposes a shared client runtime through `LanthanumCommon.clientRuntime()`. Call it on the client thread, create a `SpatialInstance` with a placement strategy, then configure its scene root with a surface and optional UI root. The Fabric submit phase consumes immutable snapshots from this runtime and currently renders surface meshes, filled/stroked rectangles, custom triangle meshes, and basic text through prototype deferred render paths. Image resources, production materials, input integration, and in-game validation remain outstanding. A click callback must not assume server authority; gameplay-changing requests still require server validation.

## Public API categories

- Scene creation, attachment, visibility, and disposal.
- Node transforms and hierarchy.
- UI component construction and layout.
- Theme and style tokens.
- Custom component and layout registration.
- Custom surface mapping and hit testing.
- Custom renderer/material registration.
- Placement policies.
- Input/event subscriptions.
- Capability discovery and diagnostics.
- Optional synchronization helpers.

## Built-in presentation callout

`UiCallout` is a retained presentation component for an anchored annotation card. Build it with `UiCallout.builder(cardBounds, anchor)` and configure `title`, `description`, `connector`, `border`, and text styles before `build()`. The card and connector are emitted as backend-neutral commands; the connector is tessellated into a custom triangle mesh and terminates at the nearest point on the card edge. The anchor uses the containing surface's logical coordinate space. Callouts also support automatic placement through the overloaded `UiCallout.builder(anchor, cardSize, viewport, occupied, preferredSide, gap, margin)`. `UiCalloutPlacement` evaluates the four cardinal sides, clamps candidates to the viewport, scores overlap against occupied rectangles, and returns the least-obstructed placement. If every candidate is obstructed, it returns the best available position rather than failing. For coordinated groups, `UiCalloutPlacement.placeAll(requests, viewport, occupied)` places requests in stable input order and treats each earlier placement as an obstacle for later cards. The returned list is immutable and corresponds positionally to the input requests. This is deterministic greedy 2D placement, not a global optimum; it does not yet project 3D anchors or wrap text. Example:

```java
UiCallout callout = UiCallout.builder(
        new Bounds2(180, 32, 340, 112), new UiPoint(92, 148))
    .title("Energy output")
    .description("Stable at the current load")
    .build();
root.addChild(callout);
```

## Extension points

### Components

A component defines measurement, semantics, state, and optional render contribution. It may provide custom hit geometry.

A custom visual can emit a `CustomGeometryCommand` containing `UiMeshVertex` values and triangle indices. `UiMeshBuilder` assembles indexed triangle lists. `UiPathBuilder.strokePolyline(...)` tessellates an arbitrary logical 2D polyline into an immutable triangle mesh with constant width, miter joins, and bounded miter length. `strokeQuadraticBezier(...)` and `strokeCubicBezier(...)` sample Bézier curves into the same path pipeline with an explicit, bounded segment count. The path uses butt end caps; rounded caps can be composed from additional geometry. Positions are absolute logical UI coordinates. Mesh vertices also carry normalized UV coordinates and optional RGBA color (falling back to the command color when absent). This supports custom silhouettes, line art, diagrams, connector segments, callout outlines, and tessellated curves without requiring a built-in widget for each shape.

The Fabric adapter maps mesh positions onto the spatial surface and submits per-vertex colors. For command types beyond the built-in core commands, Fabric mods can register a `FabricUiCommandRenderer<C>` with `FabricUiRenderers.register(MyCommand.class, renderer)`. The callback receives the immutable command, captured `SpatialSurfaceSnapshot` and `SpatialUiSnapshot`, the current transformed `PoseStack`, and Minecraft's `SubmitNodeCollector`. It should submit through Minecraft's deferred collector and must not issue immediate GPU calls. Registrations return an `AutoCloseable` handle and duplicate registrations for the same command class are rejected. The first registered compatible handler receives the command.

Example (illustrative; a mod defines its own immutable `UiRenderCommand` implementation and actual render submission):

```java
FabricUiRenderers.register(MyArcCommand.class, (command, surface, ui, poseStack, collector) -> {
    collector.submitCustomGeometry(poseStack, myRenderType(),
        (pose, vertices) -> emitArc(command, pose, vertices));
});
```

This is a Fabric-specific extension point; a matching NeoForge adapter remains to be implemented. UV texture sampling, shader/material resource management, and native 3D renderer registration are not implemented yet. Custom visuals and custom commands must contain immutable extraction data and must not retain live Minecraft world, scene, or UI objects.

### Layout

A layout implementation measures children and assigns local rectangles. It must be deterministic for identical inputs.

### Surface mapping

A custom surface defines mapping from logical 2D coordinates to 3D geometry and inverse ray intersection. Visual and input mappings must be paired.

### Renderer/material

A renderer emits backend-neutral render items. A material declares capabilities and resource requirements. Platform-specific GPU objects remain private.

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
