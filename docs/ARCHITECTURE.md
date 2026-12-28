# Infinite Gaming engineering architecture

Our mods support multiple incompatible Minecraft runtimes. A loader is a delivery bridge, not an excuse to duplicate gameplay rules.

## Required module boundary

- `common/`: Minecraft-independent implementation. Domain models, business rules, configuration validation, permission decisions, storage contracts and state transitions. This module must compile and test without Minecraft, Brigadier or loader libraries on its classpath. Use Java 17-compatible code for shared Forge 1.20.1 targets unless a deliberate supported module requires a later JVM.
- `minecraft-bridge/` (only if genuinely shared): narrow adapters to native Minecraft concepts that are identical across target APIs. It is **not** part of common.
- `forge/`, `fabric/`, `neoforge/`: composition roots, loader lifecycle/commands/events, native registry codecs, networking and the implementations of platform interfaces. Construct adapters through a factory using the actual server/runtime, not global mutable singletons.
- Keep one authority for each feature. Prefer interfaces and simple immutable value types, not elaborate class hierarchies. Never pass a native Minecraft object into the core's business rules.

Aim for approximately 90% portable logic and 10% loader bridges. This is an architectural target, not a fabricated line-count statistic. Native event semantics sometimes require more bridge code. Measure and report the remaining coupling honestly.

### Example: player port and factory (common module)

```java
public interface Player {
    UUID uniqueId();
    String name();
    void sendMessage(String message);
}

public abstract class PlayerFactory {
    public abstract Optional<Player> getPlayer(UUID uniqueId);
    public abstract List<Player> getPlayers();
}
```

A native `NeoForgePlayerFactory` binds a real `MinecraftServer`, obtains the current native online player and returns a `Player` implementation. Forge and Fabric have their own real factories. Effects such as kicking, teleporting, changing inventory or granting permissions require dedicated authorization and current-session checks in the bridge, even when the shared implementation requests them. Do not expose unguarded effect handles.

## Consistency and readability

- Classes, records, interfaces, enums: PascalCase.
- Methods, local variables, ordinary fields and properties: camelCase.
- Java and Kotlin constants and enum constants: UPPER_SNAKE_CASE.
- Package names: lowercase. Keep published mod IDs, configuration keys, network IDs and commands backward-compatible unless a documented migration is necessary.
- TypeScript: PascalCase types/components, camelCase values/functions, uppercase constants when their usage warrants it. Be consistent in a given module.
- Choose Java or Kotlin deliberately. Existing tested Java remains valid; Kotlin JVM common modules may use Java interop. Avoid gratuitous mixed conventions or a mandatory new runtime dependency merely for syntax. Pin the JVM target and package the Kotlin runtime only when required.
- Write first-party source comments and engineering documentation in English. Preserve third-party license, attribution and translated user-facing language resources.
- Use descriptive names, small reviewable responsibilities, clear error messages, and normal formatting. Consistency, readability and maintainability matter more than mechanically applying every design pattern.

## Loader versions and artifacts

| Target | Network minimum | Minecraft |
| --- | --- | --- |
| NeoForge | 21.1.248 | 1.21.1 |
| Forge | 47.4.26 | 1.20.1 |
| Fabric | 0.19.5 (and verified Fabric API) | 1.21.1 |

Use the lowest **actually supported** loader dependency floor for a Minecraft release (for example NeoForge `[21.1.248,)`), not an exact patch-version lock by default. Pin the Minecraft version or compatible patch line. One loader JAR is not interchangeable with another. Compile and test each actual in-use loader/runtime (NeoForge .248/.250/.264/.268). Do not widen a dependency range just to suppress a loader error: verify native method/field descriptors, loader metadata, data/registry compatibility and regression behavior. Future versions allowed by metadata remain **untested** until qualified. If a version genuinely requires a different adapter, use a verified factory or a separate artifact; do not disguise incompatibility.

## Release gates

1. Common module builds independently with an empty game classpath. Enforce the boundary with dependency inspection and a native-free test suite.
2. Bridge factories compile against actual publisher mappings/libraries for each applicable loader. Remap and package only what each runtime requires; preserve dependency licenses.
3. Build artifacts reproducibly; verify metadata, ZIP integrity, checksums and no duplicate domain classes. Validate minimum-version range and actual target APIs.
4. Run relevant domain and mapped native regression tests. Label counts correctly: fixture assertions, native starts and authenticated game cases are different results.
5. Native dedicated-server startup, configuration parsing, real player effects and shared databases require isolated acceptance. No production deployment or prohibited/unsafe effects to pass a test.
6. Push focused, verified source and receipts to the individual private organization repository. Publish beta downloads and concise setup guides only after their relevant gates pass. Preserve earlier builds and migrations; no unsolicited code review requests.

This is the engineering standard for future changes. Existing betas are retained and refactored incrementally on separate checkpoints; this document does not certify that every existing mod already meets the complete architecture.
