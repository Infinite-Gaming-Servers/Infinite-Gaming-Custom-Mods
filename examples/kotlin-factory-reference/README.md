# Kotlin factory reference

A small, executable source reference for the IGS factory architecture. Nothing here is an installable Minecraft mod, and no runtime dependency is added to an existing project.

- `common/`: a Java 17-targeted Kotlin player port, abstract factory and greeting service. The service sees only its own interfaces and UUIDs.
- `bridges/neo/`: Java 21-targeted Kotlin implementations wrapping the actual NeoForge/Minecraft player and server APIs. Player lookup and messaging must run on the server thread; the message is delivered only to the same currently registered native player instance.
- `common/src/test/`: fake platform implementation exercises the domain through the same factory interface independently of the game.

The composition root of a real mod would instantiate the concrete factory for its actual server lifecycle. This reference deliberately contains no entrypoint, no packaging of Kotlin runtime libraries, no new permissions and no deployment. Fire-and-forget native work must not be moved into an asynchronous Kotlin coroutine without returning to the game thread.

## Reproducing the compile

The qualification used the existing Gradle 9.2.1 distribution's Kotlin 2.2.20 embedded compiler and standard library, a Java 17 JDK for common and its tests, a Java 21 JDK for the NeoForge adapter, and the previously validated exact NeoForge named classpaths. Use your project's vetted local compiler/toolchain/dependency inputs. Do not substitute unverified latest dependencies or install a language-provider mod merely to run the reference.

From this directory, with `KOTLIN_LIB`, `JAVA17`, `JAVA21` pointing at the verified compiler library directory and JDK executables, and `NEO_CLASSPATH` pointing at a path-separated set of exact named game/compiler dependencies:

```sh
mkdir -p build/common build/tests build/neo
"$JAVA17" -cp "$KOTLIN_LIB/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler \
  -jvm-target 17 -no-stdlib -no-reflect \
  -classpath "$KOTLIN_LIB/kotlin-stdlib-2.2.20.jar" \
  -module-name igs_reference_common -d build/common \
  $(find common/src/main/kotlin -name '*.kt')
"$JAVA17" -cp "$KOTLIN_LIB/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler \
  -jvm-target 17 -no-stdlib -no-reflect \
  -classpath "build/common:$KOTLIN_LIB/kotlin-stdlib-2.2.20.jar" \
  -module-name igs_reference_tests -d build/tests \
  $(find common/src/test/kotlin -name '*.kt')
"$JAVA17" -cp "build/common:build/tests:$KOTLIN_LIB/kotlin-stdlib-2.2.20.jar" \
  com.infinitegamingservers.reference.PlayerGreetingFixtureKt
"$JAVA21" -cp "$KOTLIN_LIB/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler \
  -jvm-target 21 -no-stdlib -no-reflect \
  -classpath "build/common:$KOTLIN_LIB/kotlin-stdlib-2.2.20.jar:$NEO_CLASSPATH" \
  -module-name igs_reference_neo -d build/neo \
  $(find bridges/neo/src/main/kotlin -name '*.kt')
```

## Actual qualification (December 28, 2026)

- Kotlin JVM compiler 2.2.20 and target 17: 70 pure Kotlin assertions in ten independent runs.
- Common boundary checker: three Java 17 JVM classes; 17 resolved class references; no Minecraft/loader dependency. Kotlin module metadata preserved in the independently created common archive.
- Actual mapped NeoForge 1.21.1 .248, .250, .264 and .268 using JDK 21: all four compile outputs match byte-for-byte (two native JVM classes and one Kotlin module metadata file).
- No actual NeoForge startup, Kotlin language-provider/runtime integration, remap packaging, live player, or new client requirement evaluated. Forge and Fabric native adapters are not part of this reference; use their own supported implementation and loader bridge in an actual project.

Compiler JAR SHA-256: `1c6c3f810bfe6a41abcbc34b3a2ef639f1e3f4aeed3a953a4b0974eea4f41889`. Kotlin stdlib SHA-256: `8836ccffd3585fadda9901244b20d42901d2f3cd581058d8434e2ffabcf3a3e7`.
