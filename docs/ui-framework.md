# UI Framework Design

## Component model

The UI layer is a retained component tree. A component has:

- identity and lifecycle;
- parent/child relationships;
- layout constraints and measured size;
- local visual bounds;
- visibility and enabled state;
- focusability and accessibility metadata;
- event handlers or an overridable behavior object;
- optional renderer contribution.

Components do not own GPU resources directly. They describe visual state and produce backend-neutral render data.

## Layout

The initial layout system should support:

- absolute positioning for precision;
- horizontal and vertical stacks;
- padding, margin, alignment, and spacing;
- intrinsic measurement for text and images;
- min/max constraints;
- clipping and scroll containers.

Layout runs before render extraction. Layout results are immutable for a frame. Percentage sizing and complex constraint solvers are deferred until basic measurement behavior is proven.

## State

State changes are applied on the UI thread. Components should expose explicit setters or observable state handles rather than rely on hidden global state. State updates schedule layout/render invalidation; they must not force an immediate GPU operation.

## Event model

Events are typed and carry stable context:

- pointer enter/exit/move/down/up/cancel;
- click and double-click (if the platform can provide reliable timing);
- scroll;
- drag start/move/end;
- focus gained/lost;
- key down/up and text input;
- component lifecycle and custom semantic events.

Event propagation should support capture, target, and bubble phases. Pointer capture allows a drag to continue after the pointer leaves the original component. Cancellation must be delivered when a scene closes or the input source disappears.

## Built-in components

Planned primitives include panel, text, image, button, toggle, slider, text field, scroll view, tooltip, progress indicator, and list/repeater. These are optional conveniences, not mandatory base classes for custom content.

## Custom component escape hatches

A mod can:
- implement a custom component;
- contribute custom layout measurement;
- provide custom hit-test geometry;
- emit custom render primitives/material references;
- register semantic actions and accessibility descriptions;
- handle raw pointer events when standard widget behavior is insufficient.

Custom code must not bypass render lifecycle constraints or mutate the scene from a render submission callback.

## Styling and themes

Theme tokens cover typography, spacing, corner radii, colors, borders, elevation, and motion. A theme is a default style system, not a global restriction. Components may override tokens locally. Material effects such as blur/glass are renderer capabilities and may degrade to a translucent fallback.

## Focus and accessibility

Focus is explicit and independent of hover. Keyboard navigation uses a documented traversal order. Components expose semantic role, label, value, and enabled state. Accessibility integration with platform screen readers is a later milestone; semantic metadata should be designed in from the start.
