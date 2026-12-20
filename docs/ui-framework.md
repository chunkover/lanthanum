# UI Framework Design

## Component model

Lanthanum uses a retained, renderer-neutral UI tree. Each `UiElement` owns its logical identity, parent/child relationships, local bounds, preferred size, visibility/enabled/focusable state, event subscriptions, optional layout policy, and optional visual emitter. It owns no GPU resources and has no Minecraft/Fabric/NeoForge dependencies.

Tree operations prevent cycles, support reparenting, and dispose descendants recursively. Consumers must not retain disposed elements. The current core is synchronous; callers must serialize tree mutation and event dispatch on one owning UI/client thread.

## Implemented core systems

- `UiElement`: retained tree, lifecycle, layout and visual attachment.
- `StackLayout`: horizontal/vertical arrangement using preferred sizes, spacing, padding, and cross-axis alignment.
- `UiEvent` / `UiEventDispatcher`: capture, target, and bubble propagation; stop-propagation, immediate-stop, and prevent-default controls.
- `FocusManager`: focus ownership, depth-first traversal with wrapping, focus gained/lost, and key-event dispatch.
- `UiHitTester`: nested local-coordinate hit testing, reverse-sibling z-order, per-element hit-test participation, and effective visibility/enabled checks.
- `UiPointerRouter`: independent pointer IDs, hover transitions, move/down/up, click synthesis, scroll, cancellation, and pointer capture.
- `SpatialUiRouter`: nearest world-space scene hit to registered UI surface mapping, logical-coordinate conversion, and pointer routing across surfaces.
- `UiRenderExtractor`: parent-first extraction of immutable backend-neutral render commands.
- `UiVisual` / `UiRenderCommand`: custom visual extension points.
- Listener registrations return an `AutoCloseable` subscription handle.

Pointer events use immutable `PointerEventData` and logical `PointerButton` values. Keyboard and text input still use the generic event payload and need concrete immutable payload types.

## Layout

The first layout implementation supports:
- explicit absolute bounds;
- horizontal and vertical stack layouts;
- preferred child sizes;
- spacing and container padding;
- cross-axis start, center, end, and stretch alignment;
- recursive parent-before-child layout traversal.

A child's bounds are expressed in its parent's local coordinate system. Layout arranges children in the container's own local coordinate space, whose origin is (0, 0). Parent position must not be added to child-local bounds by the layout policy.

Not yet supported: intrinsic text/image measurement, flexible main-axis distribution, percentage constraints, clipping, and virtualized lists. These require explicit measure and invalidation contracts.

## Event and pointer semantics

Events propagate through capture, target, and bubble phases. The dispatcher snapshots the ancestor path before invoking listeners: detaching or reparenting the target during a dispatch does not redirect that in-flight event to a new tree. A detached but still-live target continues along the original path. Elements disposed before their turn are skipped; disposing the target terminates the remaining target and bubble phases, and disposal during a listener stops further listeners on that element. Listener subscriptions can be closed independently. Pointer click is synthesized only when press and release resolve to the same element with the same logical button and movement has not crossed the configured drag threshold. The default drag threshold is four logical UI units; callers can configure it when constructing the router. Crossing the threshold emits `DRAG_START`, subsequent movement emits `DRAG_MOVE`, and release emits `DRAG_END`. Pointer routing revalidates the pointer and individual press after `POINTER_MOVE`, `DRAG_START`, and `DRAG_MOVE` callbacks; cancellation or reentrant press replacement aborts the remaining drag events for the superseded sample. A completed press is retired before `CLICK` or `DRAG_END` callbacks, so a new press started by those callbacks cannot be erased by the outer release. A cancellation callback that supersedes the pointer also aborts the outer press operation. Hover transitions are reentrancy-safe: if a `POINTER_EXIT` listener cancels the pointer or performs a newer nested move, the superseded sample does not emit a stale `POINTER_ENTER` or continue routing movement to its old target. Cancelling during `POINTER_ENTER` immediately clears hover and emits the corresponding exit.

Pointer capture can be assigned while a pointer has an active press. Subsequent move and up events are delivered to the captured element, even when the pointer leaves its hit bounds. Hover and click eligibility still follow actual hit testing. Capture is released explicitly, on pointer release, cancellation, or router shutdown. Individual cancellation detaches and retires its pointer state before notifying listeners; all cancellation and exit notifications are attempted even if a listener throws. `cancelAll()` snapshots and detaches the states present at invocation before callbacks, so reentrant input can create a fresh state without it being accidentally removed by the outer cancellation. Shutdown follows the same best-effort notification policy while permanently closing the router. Router shutdown first detaches all pointer states and retires their press/capture/hover state, then delivers best-effort cancellation and exit notifications. If listeners throw, shutdown continues notifying the remaining pointers and rethrows the first failure with later failures suppressed; repeated or reentrant close calls are harmless. Capture targets must remain visible, enabled, and inside the active root. Reparenting a capture target within that root preserves capture; detaching it, moving it outside the root, hiding/disabling it, or disposing it invalidates capture and cancels it on the next pointer sample. If a cancellation listener cancels the pointer reentrantly, the in-flight sample is abandoned rather than continuing with stale pointer state.

The core does not yet synthesize drag lifecycle events automatically. Scene/window lifecycle owners must call router cancellation when their surfaces are removed or their input source disconnects.

## Render extraction

The core emits an immutable ordered `UiRenderList` containing backend-neutral commands for filled rectangles, stroked rectangles, text, and images. Extraction is parent-first and preserves child insertion order. Child bounds are converted from parent-local coordinates into root-local logical coordinates; the root's minimum is normalized to (0, 0), and its width/height define the logical canvas.

The core does not rasterize glyphs, resolve texture identifiers, allocate render targets, or issue GPU calls. Platform adapters own those operations. A custom `UiVisual` can emit immutable commands but must not perform platform rendering during extraction.

## Built-in widgets

Implemented:
- `UiPanel`: fill, corner radius, and optional border.
- `UiText`: text content, font size, color, and alignment.
- `UiImage`: resource identifier and tint; actual texture resolution is delegated to the platform renderer.
- `UiButton`: focusable click target with callback and basic fill/text visuals.

Planned: toggle, slider, text field, scroll view, tooltip, progress indicator, and list/repeater. Built-ins are optional conveniences, not mandatory base classes for custom content.

## Custom component escape hatches

A mod can implement a custom component, provide custom layout, custom hit-test geometry, and emit custom render primitives/material references. Custom components can handle raw pointer events when standard widget behavior is insufficient. Custom code must not bypass render lifecycle constraints or mutate the scene from a render submission callback.

## Styling, materials, and accessibility

Theme tokens are planned for typography, spacing, radii, colors, borders, elevation, and motion. Components may override tokens locally. Blur/glass are renderer capabilities and must have documented fallbacks.

Semantic role, label, value, and enabled-state metadata are planned. Platform screen-reader integration is a later milestone; the metadata model should be designed before the public API stabilizes.
