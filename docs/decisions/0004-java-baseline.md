# ADR-0004: Java 21 baseline for the initial core

- Status: Accepted for core only; Minecraft toolchain remains undecided
- Date: 2026-12-14

## Context

The core should use modern language/runtime features while remaining compatible with a broad range of currently maintained Minecraft mod toolchains. Choosing a Minecraft version now would prematurely constrain the whole repository.

## Decision

Use Java 21 for the standalone core module. This does not commit Minecraft modules to Java 21; the eventual Minecraft/loader baseline may require a newer JDK. The core build may be raised later if a concrete compatibility target requires it.

## Consequences

- The initial core is independent from Minecraft's Java requirement.
- Cross-module compatibility must be verified when loader modules are introduced.
- No Minecraft-specific Gradle plugin or mappings are pinned yet.
