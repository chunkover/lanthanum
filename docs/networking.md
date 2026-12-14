# Networking, Authority, and Security

## Default principle

A spatial GUI is a client presentation surface. It does not grant authority over the game world, inventory, entities, permissions, or server-owned state.

## Separation of concerns

- **Presentation state:** local position, animation, hover, focus, visual effects. Normally client-only.
- **Replicated view state:** data intentionally sent by the server for display. Read-only from the client's perspective unless a protocol explicitly allows requests.
- **Action request:** a client request to perform a gameplay operation.
- **Authoritative result:** server-validated outcome and updated state.

## Validation requirements

A server-side handler must validate:
- sender identity and permission;
- target entity/block identity and existence;
- world/dimension consistency;
- distance and line-of-sight where relevant;
- action preconditions and current server state;
- payload length, collection size, numeric range, and enum validity;
- request frequency and replay behavior.

Never trust client-supplied coordinates, prices, inventory slots, permission flags, or success claims without server-side verification.

## Protocol design

Lanthanum may eventually provide transport-neutral message helpers, but gameplay semantics belong to the owning mod. Messages should be versioned, bounded, and explicit. Do not serialize arbitrary Java objects or class names from untrusted peers.

## Multiplayer behavior

- A client-only decorative scene should not require server installation unless its content depends on server data.
- A server-backed interactive scene requires a mod-defined protocol and compatible server-side handler.
- The framework must not silently synchronize arbitrary component trees or executable callbacks.
- Server-to-client UI data must be treated as untrusted input and validated before rendering.

## Privacy

Lanthanum should not collect telemetry or transmit UI content by default. Any diagnostics upload or analytics feature would require a separate explicit design and opt-in.
