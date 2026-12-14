# UI Framework Design

## Component model

The UI layer is a retained component tree. A component has:

- stable runtime identity and explicit disposal;
- parent/child relationships with cycle prevention and safe reparenting;
- local bounds and preferred logical size;
- visibility, enabled state, and focusability flags;
- typed event listener registrations;
- an optional layout policy.

The current `UiElement` is deliberately renderer-neutral. It owns no GPU resources and does not reference Minecraft, Fabric, or NeoForge classes. Rendering adapters consume its state later.

### Current implementation

- `UiElement`: retained tree, visibility/enabled/focusable state, preferred size, layout assignment, and recursive layout traversal.
- `UiEvent`: typed event envelope with target/current-target, phase, payload, propagation control, and default-prevention state.
- `UiEventDispatcher`: capture, target, and bubble propagation.
- `FocusManager`: focus ownership, deterministic depth-first traversal, focus gained/lost events, and keyboard-event dispatch to the focused element.
- `UiHitTester`: nested local-coordinate hit testing, topmost sibling selection, per-element hit-test participation, and ancestor visibility/enabled checks.
- `UiPointerRouter`: hover transitions, pointer movement, press/release/click synthesis, scrolling, cancellation, and independent pointer IDs.
- `SpatialUiRouter`: nearest world-space scene hit to registered UI surface mapping, logical-coordinate conversion, and pointer routing across surfaces.
- `UiRenderExtractor`: immutable, backend-neutral render-command extraction from a retained tree.
- `UiPanel`, `UiText`, `UiImage`, and `UiButton`: initial visual widgets; buttons are focusable and synthesize their callback from click events.
- `UiPanel`, `UiText`, and `UiButton`: initial built-in visual components.
- `UiRenderExtractor`: parent-first extraction of immutable backend-neutral draw commands.
- `UiVisual` and `UiRenderCommand`: custom visual extension points; built-in commands cover fills, borders, text, and images.
- Listener registrations return an `AutoCloseable` subscription handle.

Pointer events use immutable `PointerEventData` and logical `PointerButton` values. Keyboard/text payloads are still future work.

## Layout

The first layout implementation is deterministic and intentionally small:

- absolute positioning by setting explicit element bounds;
- horizontal and vertical stack layout;
- preferred child sizes;
- spacing and container padding;
- cross-axis start, center, end, and stretch alignment;
- recursive parent-before-child layout traversal.

A child's bounds are expressed in its parent's local coordinate system. A layout policy arranges its children in the container's own local coordinate space, whose origin is (0, 0); the container's position in its parent must not leak into its children's coordinates.

The stack layout does not currently measure intrinsic text/image sizes, distribute remaining main-axis space, clip overflow, or implement percentage/flex constraints. Those features require explicit measurement contracts and will be added only after the first layout behavior is validated.

Layout runs before render extraction. A future runtime should snapshot the resulting layout state for a frame so render submission never mutates the component tree.

## State and thread ownership

Mutations are currently ordinary synchronous Java calls. The core module does not yet provide a scheduler or thread-affinity enforcement. Until the runtime adds one, the owner of a UI tree must serialize mutation and event dispatch on a single UI/client thread.

State changes must not trigger immediate GPU operations. They should invalidate layout/render data, which a later frame update consumes.

## Event model

Implemented event categories include pointer enter/exit/move/down/up, click, scroll, drag lifecycle, key down/up, text input, focus gained/lost, and custom events.

Propagation supports:

1. capture from root toward the target;
2. target capture listeners, then target non-capture listeners;
3. bubble from target parent toward root.

Handlers can stop propagation, stop remaining listeners on the current target, or prevent the default semantic action. Listener subscriptions can be closed independently.

Still planned:

- concrete immutable keyboard and text payload types;
- pointer capture and cancellation on scene lifecycle changes;
- default actions and event cancellation semantics for widgets;

## Focus and keyboard traversal

The current focus manager owns focus for one retained subtree, but does not own the subtree's lifecycle. Focus eligibility requires the target to be focusable and every ancestor to be visible and enabled. Traversal is depth-first in child insertion order and wraps at both ends. Focus changes dispatch `FOCUS_LOST` and `FOCUS_GAINED`; key events can be dispatched through the focused element and bubble through its ancestors.

Pointer capture, world-space surface selection, and platform keyboard integration are separate future systems.

## Built-in components

Implemented primitives currently include:
- `UiPanel`: a fill rectangle with configurable color and corner radius;
- `UiText`: text content, font size, color, and alignment;
- `UiButton`: a focusable click target with a callback and basic fill/text visuals.

Planned additional primitives include image, toggle, slider, text field, scroll view, tooltip, progress indicator, and list/repeater. Built-ins are conveniences, not mandatory base classes for custom content.

## Custom component escape hatches

A mod must be able to:

- implement a custom component;
- contribute custom layout measurement and arrangement;
- provide custom hit-test geometry;
- emit custom render primitives/material references;
- register semantic actions and accessibility descriptions;
- handle raw pointer events when standard widget behavior is insufficient.

Custom code must not bypass render lifecycle constraints or mutate the scene from a render submission callback.

## Styling and themes

Theme tokens will cover typography, spacing, corner radii, colors, borders, elevation, and motion. A theme is a default style system, not a global restriction. Components may override tokens locally. Material effects such as blur/glass are renderer capabilities and may degrade to a translucent fallback.

## Accessibility

Components will expose semantic role, label, value, and enabled state. Platform screen-reader integration is a later milestone; semantic metadata should be designed in from the start.
