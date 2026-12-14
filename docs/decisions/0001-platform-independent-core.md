# ADR-0001: Platform-independent core first

- Status: Accepted
- Date: 2026-12-14

## Context

Geometry, transforms, scene ownership, and hit testing are independent of Minecraft. Coupling these concerns to loader APIs would make correctness tests slower and force the public API to inherit platform churn.

## Decision

Implement lanthanum-core as a pure Java library with no Minecraft, Fabric, NeoForge, Architectury, or GPU dependencies.

## Consequences

- Core behavior can be tested with ordinary JVM unit tests.
- Loader adapters must translate Minecraft state into core values.
- The project may need explicit conversion types at the platform boundary.
- The core can be reused by tooling or other runtimes in the future.
