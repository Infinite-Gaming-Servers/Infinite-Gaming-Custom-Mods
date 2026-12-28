# Infinite Gaming engineering architecture

Our mods support multiple incompatible Minecraft runtimes. A loader is a delivery bridge, not an excuse to duplicate gameplay rules.

[Verified source checkpoint index](FACTORY-STATUS.md) · [Shared EditorConfig](../.editorconfig)

## Required module boundary

- `common/`: Minecraft-independent implementation. Domain models, business rules, configuration validation, permission decisions, storage contracts and state transitions. This module must compile and test without Minecraft, Brigadier or loader libraries on its classpath. Use Java 17-compatible code for shared Forge 1.20.1 targets unless a deliberate supported module requires a later JVM.
- `minecraft-bridge/` (only if genuinely shared): narrow adapters to native Minecraft concepts that are identical across target APIs. It is **not** part of common.
- `forge/`, `fabric/`, `neoforge/`: composition roots, loader lifecycle/commands/events, native registry codecs, networking and the implementations of platform interfaces. Construct adapters through a factory using the actual server/runtime, not global mutable singletons.
- Keep one authority for each feature. Prefer interfaces and simple immutable value types, not elaborate class hierarchies. Never pass a native Minecraft object into the core's business rules.

Aim for approximately 90% portable logic and 10% loader bridges. This is an architectural target, not a fabricated line-count statistic. Native event semantics sometimes require more bridge code. Measure and report the remaining coupling honestly.

### Example: player port and factory (common module, Kotlin)

```kotlin
import java.util.UUID

interface Player {
    val uniqueId: UUID
    val name: String
    fun sendMessage(message: String)
}

abstract class PlayerFactory {
    abstract fun getPlayer(uniqueId: UUID): Player?
    abstract fun getPlayers(): List<Player>
}
```

Domain services receive the factory through constructor injection. The factory is instantiated once per server lifecycle by that loader's entrypoint. A factory is responsible for constructing the appropriate implementation, not for deciding business policy. The interface is the boundary; the native adapter translates operations to Minecraft. Separate read and effect interfaces when the latter need additional permission or session checks. Do not cache native player wrappers beyond their valid session.

A native `NeoForgePlayerFactory` binds a real `MinecraftServer`, obtains the current native online player and returns a `Player` implementation. Forge and Fabric have their own real factories. Effects such as kicking, teleporting, changing inventory or granting permissions require dedicated authorization and current-session checks in the bridge, even when the shared implementation requests them. Do not expose unguarded effect handles.

## Consistency and readability

- Classes, records, interfaces, enums: PascalCase.
- Methods, local variables, ordinary fields and properties: camelCase.
- Java and Kotlin constants and enum constants: UPPER_SNAKE_CASE.
- Package names: lowercase. Keep published mod IDs, configuration keys, network IDs and commands backward-compatible unless a documented migration is necessary.
- TypeScript: PascalCase types/components, camelCase values/functions, uppercase constants when their usage warrants it. Be consistent in a given module.
- Kotlin-first for new modules on newer supported Minecraft versions, subject to toolchain and runtime qualification. Maintain proven Java code and migrate incrementally rather than rewriting solely for syntax. Use explicit interoperability boundaries.
- Write first-party source comments and engineering documentation in English. Preserve third-party license, attribution and translated user-facing language resources.
- Use descriptive names, small reviewable responsibilities, clear error messages, and normal formatting. Consistency, readability and maintainability matter more than mechanically applying every design pattern.

See the [compiled Kotlin factory reference](../examples/kotlin-factory-reference/README.md) for a real common service and mapped NeoForge adapter with ten pure fixture runs and four verified compiler targets. This is developer source, not a packaged mod.

## Common source layout and composition

Use the same logical module layout in every private project. Existing source trees may retain compatible physical names until moved under a tested migration; do not copy whole gameplay implementations into each loader.

| Boundary | Responsibilities | Example |
| --- | --- | --- |
| `common` | Domain rules, services, models, ports and pure persistence policies | `Player`, `PlayerFactory`, `PromotionService`, `RankPolicy` |
| `minecraft-bridge` | Shared native API translation, only when actual version signatures agree | Native item codecs, registry and component adapters |
| `bridges/forge`, `bridges/fabric`, `bridges/neo` | Loader lifecycle, event registration, packet/command binding and concrete factories | `NeoForgePlayerFactory` |
| `common/src/test` | JVM-only deterministic tests with fake ports | Promotion and economy rules |
| `test-fixtures` | Native mapped and dedicated-server compatibility tests | Loader event and integration contracts |

Dependency direction: loader bootstrap → native adapters → common ports/services. The common module must never depend on Minecraft, Brigadier, Fabric, Forge, NeoForge or loader-only service APIs. Domain decisions return typed results; adapters translate to native messages or enforce effects. Shared source is built once where possible, not duplicated per loader. Keep optional integrations behind narrow ports and explicit availability checks.

## Kotlin and JVM compatibility

- Shared modules spanning Forge 1.20.1 / 1.19.2 must target Java 17. Newer 1.21.1 native modules may target Java 21. Align Kotlin `jvmTarget`, Java target and Gradle JVM toolchain; set these explicitly.
- Pin verified Kotlin compiler and dependency versions per project. Do not assume the latest Kotlin language-provider build supports an older Minecraft branch.
- On Fabric, [Fabric Language Kotlin](https://github.com/FabricMC/fabric-language-kotlin) is an available loader adapter. On Forge/NeoForge, use the version-appropriate [Kotlin for Forge](https://github.com/thedarkcolour/KotlinForForge) provider if the project needs a Kotlin entrypoint. Alternatively retain a Java entrypoint with a qualified Kotlin implementation and appropriate runtime delivery. Verify metadata, remapping, Kotlin module/package handling, licenses and classloader behavior for the exact targets.
- No new required client-side library for a server-only mod. Prefer a compatible existing runtime or a proven server-side packaging mechanism, and check for duplicate runtime classes and module conflicts. Do not ship an untested relocated Kotlin runtime or replace a pack's existing provider.
- Use immutable values and explicit nullable types where useful; handle Java platform nullability at the adapter boundary. Kotlin coroutines do not make unsafe Minecraft calls thread-safe: marshal native effects to the correct game thread and tie workers to server shutdown.

References: [Kotlin coding conventions](https://kotlinlang.org/docs/coding-conventions.html), [Kotlin JVM Gradle configuration](https://kotlinlang.org/docs/gradle-configure-project.html), [Java interoperability](https://kotlinlang.org/docs/java-interop.html), [Java naming conventions](https://docs.oracle.com/javase/specs/jls/se17/html/jls-6.html), [Gradle toolchains](https://docs.gradle.org/current/userguide/toolchains.html), [NeoForge 1.21.1 mod metadata](https://docs.neoforged.net/docs/1.21.1/gettingstarted/modfiles/).

## Loader versions and artifacts

| Target | Network minimum | Minecraft |
| --- | --- | --- |
| NeoForge | 21.1.248 | 1.21.1 |
| Forge | 47.4.26 | 1.20.1 |
| Forge (Communications legacy target only) | Project-specific verified 43.x | 1.19.2 |
| Fabric | 0.19.5 (and verified Fabric API) | 1.21.1 |

Use the lowest **actually supported** loader dependency floor for a Minecraft release (for example NeoForge `[21.1.248,)`), not an exact patch-version lock by default. Pin the Minecraft version or compatible patch line. One loader JAR is not interchangeable with another. Compile and test each actual in-use loader/runtime (NeoForge .248/.250/.264/.268). Do not widen a dependency range just to suppress a loader error: verify native method/field descriptors, loader metadata, data/registry compatibility and regression behavior. Future versions allowed by metadata remain **untested** until qualified. If a version genuinely requires a different adapter, use a verified factory or a separate artifact; do not disguise incompatibility.

## Shared offline verification

The organization repository contains a reusable [common artifact boundary checker](../tools/architecture/check_common_boundary.py). Each project should run it against the compiled common artifact, its verified common-only dependencies and each assembled native artifact. This requires Python 3 and the matching JDK, with no network access.

```sh
python tools/architecture/check_common_boundary.py \
  --jdeps /path/to/jdk17/bin/jdeps --java 17 \
  --common /path/to/common.jar \
  --dependency /path/to/verified-common-dependency.jar \
  --artifact /path/to/forge.jar \
  --artifact /path/to/fabric.jar \
  --artifact /path/to/neoforge.jar
python -m unittest discover -s tools/architecture
```

Repeat the dependency and artifact arguments for each relevant file. Do not include Minecraft jars on the common-only classpath. The check rejects native class references, unresolved dependencies, a classfile above the JVM floor, duplicate archive entries and missing/differing embedded common classes or Kotlin module metadata. It complements, rather than substitutes for, source review, runtime and loader-specific tests. It cannot establish behavior implemented via reflection or dynamic service loading. The checker passed ten regression cycles (90 test executions) and verified the actual common artifact embedded byte-for-byte across all six Progression 1.0.9 target builds.

## Release gates

1. Common module builds independently with an empty game classpath. Enforce the boundary with dependency inspection and a native-free test suite.
2. Bridge factories compile against actual publisher mappings/libraries for each applicable loader. Remap and package only what each runtime requires; preserve dependency licenses.
3. Build artifacts reproducibly; verify metadata, ZIP integrity, checksums and no duplicate domain classes. Validate minimum-version range and actual target APIs.
4. Run relevant domain and mapped native regression tests. Label counts correctly: fixture assertions, native starts and authenticated game cases are different results.
5. Native dedicated-server startup, configuration parsing, real player effects and shared databases require isolated acceptance. No production deployment or prohibited/unsafe effects to pass a test.
6. Push focused, verified source and receipts to the individual private organization repository. Publish beta downloads and concise setup guides only after their relevant gates pass. Preserve earlier builds and migrations; no unsolicited code review requests.

This is the engineering standard for future changes. Existing betas are retained and refactored incrementally on separate checkpoints; this document does not certify that every existing mod already meets the complete architecture.
