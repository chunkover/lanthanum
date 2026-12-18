# Spatial Input and Interaction

## Input abstraction

The core input abstraction is a pointer ray in world space plus `PointerSource` metadata. The source categories are `MOUSE`, `TOUCH`, `PEN`, `CONTROLLER`, `TRACKED_DEVICE`, `SYNTHETIC`, and `OTHER`. Each active pointer ID identifies one source stream and must remain associated with the same source until cancelled; IDs are unique across active streams. The framework does not assume that every Minecraft platform exposes touch or VR input.

## Surface hit testing

For a flat panel, `FlatSurfaceGeometry` intersects local Z = 0. For a curved or custom panel, a mod supplies `SurfaceGeometry.intersect`, which returns the local hit point and normalized UV coordinates. `SpatialUiRouter` maps those UVs into logical UI coordinates; v=1 maps to the top (logical Y=0). Rendering and hit testing must share the same surface parameterization.

For curved or custom surfaces, `SurfaceGeometry` supplies ray intersection and UV mapping. It may also expose `pointAt(u, v)` so a renderer can sample the parameterized surface when building its mesh.

## UI-tree hit testing (implemented core primitive)

Once a surface hit has been converted to a logical 2D point, `UiHitTester` can resolve that point against a retained `UiElement` tree.

- Child bounds are local to their parent.
- Nested hit tests subtract each child's local offset before descending.
- Later siblings are treated as visually topmost.
- Hidden or disabled ancestors block descendant hits.
- Overflow is currently allowed; clipping and clip-aware hit testing are not implemented.

`UiPointerRouter` now consumes these root-local coordinates and dispatches pointer enter/exit/move/down/up/cancel, click, and scroll events through the event dispatcher. It tracks pointer IDs independently and tracks every held logical button independently within each pointer; overlapping primary/secondary/middle or auxiliary button presses do not overwrite one another. Press, release, click, cancellation, and drag state are associated with the originating button, while pointer capture remains pointer-wide. The runtime router accepts a complete held-button set and computes transitions deterministically (releases before presses); the single-button overload remains for simpler adapters. It only synthesizes click when press and release resolve to the same element. Pointer capture can be assigned during an active press: move/up events are delivered to the captured element while hover and click eligibility still follow actual hit testing. Capture ends on explicit release, pointer release, cancellation, or router shutdown. Drag start/move/end events are synthesized using a configurable threshold (4 logical units by default); release coordinates are checked too, so a missing final move sample cannot accidentally turn a drag into a click. The router also synthesizes drag start/move/end events after a configurable movement threshold (four logical units by default); a drag suppresses click synthesis.

The core layer now selects the nearest surface through `SpatialScene`, routes only when that nearest surface is registered as a UI surface, and treats an unregistered nearer surface as an occluder. `SpatialRuntimeInputRouter.scroll` also routes finite scroll deltas to the nearest registered surface after refreshing pointer hover at the supplied ray; both loader adapters now provide wheel sampling and suppress the corresponding vanilla hotbar/scroll action when the spatial UI surface handles it. Flat panels use `FlatSurfaceGeometry`; custom surfaces can provide their own `SurfaceGeometry` implementation, including curved parameterizations. The Fabric and NeoForge adapters create a first-person camera-forward ray only while the player is in a world, the Minecraft window is active, and Minecraft has captured the mouse. Both adapters observe `Minecraft.isWindowActive()` as the authoritative window-focus state. On a focused-to-unfocused transition they drain a pointer cancellation and quarantine the pointer; while unfocused they do not poll held buttons or route wheel/button events. After focus returns, the complete held-button snapshot must become empty before a new press can be accepted, protecting against native release callbacks that were not delivered while the window was inactive. Fabric captures discrete mouse-button press/release events through a Fabric-only mixin at the head of `MouseHandler.onButton` and hands them to `PointerInputQueue`; NeoForge uses its pre-processing mouse-button event for the same purpose. Both adapters submit per-tick movement samples and retain held-binding polling as a compatibility/recovery path. A `CANCEL` is enqueued only on the transition from an available ray to an unavailable ray, rather than once per tick while the cursor is released. The current adapters map the primary, secondary, and middle mouse buttons because their held-state recovery path can authoritatively observe those three; auxiliary mouse buttons remain available in the core event model but are not yet exposed by the platform bridges. Wheel input is routed through Fabric's hotbar-scroll allow hook and NeoForge's mouse-scrolling event; a scroll sample is consumed by Minecraft only when it intersects a registered spatial UI surface. Vanilla attack suppression and end-to-end interaction behavior still require in-game verification in both loaders. When Minecraft releases mouse capture for a screen or other UI, the spatial pointer is cancelled and keyboard/text input remains under Minecraft's normal handling. Window focus loss is handled separately from mouse-capture loss: focus loss quarantines the pointer until all physical buttons are observed released after focus restoration.

## Event routing

The planned complete route is:
1. resolve the topmost eligible spatial surface using scene ordering and depth policy;
2. map the surface hit to logical 2D coordinates;
3. resolve the topmost eligible UI element with `UiHitTester`;
4. update hover/enter/exit state;
5. dispatch pointer events through capture, target, and bubble phases;
6. optionally capture the pointer for drag interactions;
7. update focus only according to explicit focus rules;
8. cancel active interactions when the scene closes, target is disposed, or source disconnects.

## Discrete input hand-off

`PointerInputQueue` is the bounded, thread-safe hand-off for platform callbacks that run outside the runtime update phase. It records immutable `MOVE`, `PRESS`, `RELEASE`, `CANCEL`, and internal `OVERFLOW_CANCEL` events with a monotonically increasing sequence and drains them in FIFO order. Adapters can use `enqueueMove` to replace only an adjacent trailing movement sample for the same pointer/source; transitions and cancellation are never coalesced, and movement samples cannot cross a transition. `SpatialRuntimeInputRouter.processQueuedInput(queue)` consumes that snapshot on the runtime/UI thread and applies each transition in order, sharing per-pointer held-button state with the polling API. A press/release pair between ticks therefore produces both events instead of disappearing in a sampled snapshot. Button transitions require a world-space ray captured by the platform callback; `MOVE` may carry an empty ray to indicate that no pointer ray is currently available. The queue coalesces adjacent movement samples for the same pointer/source to prevent stale movement backlog, while never discarding or merging button transitions or cancellation. This is connected to both loader adapters: Fabric uses a narrowly scoped `MouseHandler.onButton` mixin, while NeoForge uses its pre-processing input event. The default queue is capped at 4,096 pending events and 64 pending pointer streams. If an event cannot be accepted because the event capacity is exhausted, the queue removes that pointer's pending events, emits an out-of-band `OVERFLOW_CANCEL`, and rejects further events for that pointer until the next drain. The runtime quarantines that pointer until its complete held-button set becomes empty, preventing the polling recovery path from immediately recreating a press that overflow just cancelled. Later ordinary cancellation events do not clear this quarantine. While quarantined, queued MOVE/PRESS/RELEASE events are ignored because they do not carry a complete physical button snapshot; only the adapter's complete held-button polling update can clear the quarantine after all buttons are released. Explicitly cancelling one pointer through the router API also clears its quarantine. The no-argument `cancel()` is a full input-session reset: it clears all active pointers and quarantines and is intended only for lifecycle boundaries where the platform has discarded the previous physical input state. Scroll routing is suppressed for quarantined pointers as well. Overflow may intentionally lose a click, but it fails closed rather than leaving a stuck press; exceeding the pending pointer-stream limit is an explicit error. This is bounded backpressure, not a guarantee that input transitions are never lost. In-game verification is still required, and this does not establish multi-device platform support.

## Keyboard and text input

The core `FocusManager` provides focus ownership for one retained UI subtree, depth-first traversal with wrapping, focus gained/lost events, and dispatch of key events to the focused element. `SpatialRuntimeFocusManager` extends this to one keyboard-focus owner across all interactive UI roots in a spatial runtime. It discovers roots from scene nodes, traverses focusable elements deterministically across roots, releases focus when a root is removed or disposed, and routes key-down, key-up, and text-input payloads independently. Tab and Shift+Tab can be represented with `FocusTraversalKey` and are handled as global focus traversal, including when no element currently owns focus. Text input is distinct from key presses so platform adapters can pass committed text or IME composition data without synthesizing key events. This is a platform-neutral core API; Fabric/NeoForge keyboard and IME lifecycle integration is not yet implemented or verified.

## Multiple pointers

The model does not assume one pointer forever. Core routing supports independent pointer IDs and per-pointer state now; the initial Minecraft adapters still expose only the mouse-derived pointer. Controller, tracked-device, and multi-touch source adapters remain future integrations.

## Input safety

A UI event is not proof of permission to perform a gameplay action. The client may request an action, but the server validates permissions, target identity, distance, state preconditions, rate limits, and payload bounds.

## Testing

Core input tests use deterministic local coordinates and synthetic UI trees. They cover pointer capture, cancellation, focus transitions, nested coordinate mapping, transformed/overlapping spatial surfaces, runtime-wide nearest-scene selection, and click synthesis. Minecraft integration tests must still verify actual camera/input ray behavior, vanilla attack suppression, and alignment with the rendered surface in both loaders.
