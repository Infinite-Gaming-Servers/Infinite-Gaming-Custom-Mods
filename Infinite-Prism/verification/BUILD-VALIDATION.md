# Developer validation: native loader outputs

Run Gradle from the directory containing this document's parent `settings.gradle`.
Use Java 21 to start the Gradle wrapper. Install Java 17 as well when compiling
Forge 1.19.2 or 1.20.1. The wrapper checks the distributor's
[Gradle 9.2.1 binary ZIP digest](https://services.gradle.org/distributions/gradle-9.2.1-bin.zip.sha256).

With no selection, the existing four-project build remains the default. To
isolate one loader, set `prismTargets` as well as selecting its build task.
This prevents an unrelated loader's plugin from initializing in that build.

| Loader | Validation command |
| --- | --- |
| Forge 1.19.2 | `./gradlew -PprismTargets=forge119 :forge119:build` |
| Forge 1.20.1 | `./gradlew -PprismTargets=forge120 :forge120:build` |
| NeoForge 1.21.1 | `./gradlew -PprismTargets=neoforge :neoforge:build` |
| Fabric 1.21.1 | `./gradlew -PprismTargets=fabric :fabric:build` |

Comma-separated distinct target names select multiple projects. Misspellings,
duplicates and empty entries fail at settings evaluation. Windows users can run
the same commands with `gradlew.bat`. This selection changes the project graph,
not the native mod's features or mappings.

## Resolution and environment

Both NeoForge and LegacyForge use ModDevGradle 2.0.147. The
[LegacyForge marker](https://plugins.gradle.org/plugin/net.neoforged.moddev.legacyforge/2.0.147)
resolves to the same implementation artifact as the main plugin, under a
different plugin ID. See its [official setup](https://github.com/neoforged/ModDevGradle/blob/main/LEGACY.md).
Fabric uses the pinned remapping Loom plugin from the Fabric Maven repository.
If resolution fails, diagnose the first marker or dependency error, the effective
repository URL, and the environment's approved JVM proxy/trust configuration.
Do not disable TLS verification or substitute different plugin versions just to
silence an unresolved marker.

Some constrained build hosts prohibit the Unix-domain socket that Loom probes
during project configuration. An error in
`CurrentPlatform.isUnixDomainSocketsSupported` is an environment failure, not
a missing LegacyForge plugin. Select another loader independently, or use
`verification/portable-fabric-build.py --help` with the hash-locked SDK inputs
listed in `fabric-sdk-lock.json` for a separate Fabric compile/remap/package
check. This alternative does not count as a successful Loom build.

## Inspect the product, not the sources

With Python 3.11 or newer and the JDK’s `javap` on PATH or under JAVA_HOME, run
`python3 verification/check-distribution.py TARGET path/to/product.jar`. For
Forge, pass the final reobfuscated output, not the dev JAR. The checker reads
the actual archive, loader metadata, mixins, ClearLag classes, nested MariaDB
driver, and bundled component license texts. This is not a substitute for a
native game test, a live MariaDB round trip, or release qualification. No game
files, credentials, precompiled project classes, or acceptance of an EULA are
needed to run the archive checks.

To test the checker itself, pass a known-good Fabric product to
`python3 verification/check-negative-controls.py path/to/product.jar`.
The script first requires a passing baseline, then rejects fourteen deliberately
damaged temporary copies for specific reasons. It never edits the input.
The namespace check disassembles three actual game method invocations; old,
unused constant-pool entries left by a valid remapper do not cause a false failure.
