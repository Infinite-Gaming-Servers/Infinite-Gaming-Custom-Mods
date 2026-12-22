# Packaging the direct-server qualification builds

These are developer builds, not distribution downloads. The supported test targets are Minecraft 1.19.2 / Forge 43.5.2, 1.20.1 / Forge 47.4.23, 1.21.1 / NeoForge 21.1.250 and 1.21.1 / Fabric Loader 0.19.5. No earlier Trailhome JAR is a build input.

## Inputs

Use a clean checkout of the HuskHomes commit named in the [source overlay instructions](README.md), run `apply.py` and use a JDK 21 toolchain with Python 3.11 or newer. Common Fabric code and both older Forge adapters target Java 17. The NeoForge and Fabric native adapters target Java 21. The supplied generators read exact dependency versions from `fabric-compile-inputs.sha256` and `native-inputs.json`; an input with different bytes is refused.

* Fabric base: the original HuskHomes 4.11.2 Fabric 1.21.1 distribution, including its unmodified nested common library; Minecraft 1.21.1 server mapped to intermediary by Fabric Loader 0.19.5; ASM 9.10.1; MariaDB Connector/J 3.5.11; and JSON-java 20260814.
* Native base: the locked common library, Adventure serializers/platform API, commons libraries, configuration dependencies and compile-only LuckPerms API. Exact native input filenames and SHA-256 hashes are in `native-inputs.json`. The nested / extracted Fabric libraries must retain their original bytes, including Loom metadata when present. Do not replace them with same-version Maven JARs without requalifying.
* Native SDK: the applicable official server installer’s processed `libraries/` tree. Forge additionally uses its server and vanilla libraries mapped to Mojang names and the matching Mojang-name-to-SRG mapping. The builder verifies the target-specific hashes and uses the official Forge AutoRenamingTool for the final remap. An SDK built differently may not be byte-identical even if nominal versions match; do not bypass a failed hash check.
* Both native builders use ASM and ASM Commons 9.10.1. Do not install vendor game artifacts or SDKs in this source repository.

`stage_inputs.py --output STAGED vendor1.jar vendor2.jar ...` assembles the locked API and native library subsets from explicit vendor JARs, including nested Fabric libraries. It writes nothing to the destination unless all hashes match. Obtain any missing component from its original release or Maven repository. The tool never downloads or substitutes a dependency.

## Compile and verify

Run from the directory containing these scripts. Capitalized paths below identify your prepared inputs.

```sh
python3 fabric_build.py --source PATCHED_UPSTREAM --upstream-jar HUSKHOMES_FABRIC_JAR \
  --api-dir STAGED/api --game FABRIC_INTERMEDIARY_SERVER_JAR --asm ASM_JAR \
  --json-java STAGED/json-java.jar --java-home JDK_21 --output OUT/fabric.jar
python3 native_build.py --target neoforge121 --source PATCHED_UPSTREAM --stock OFFICIAL_SERVER \
  --libraries STAGED/libraries --api-dir STAGED/api --asm ASM_JAR --asm-commons ASM_COMMONS_JAR \
  --json-java STAGED/json-java.jar --java-home JDK_21 --output OUT/neoforge.jar
```

For Forge, use `--target forge119` or `--target forge120` with the respective stock server and add `--named-loader NAMED_FORGE_JAR --named-game NAMED_MINECRAFT_JAR --mapping NAMED_TO_SRG_FILE`. Use a separate output file for each target. The native builder links every referenced game/loader member in the packaged adapters against that target’s stock runtime before writing the JAR. This is a bytecode compatibility check, not a login or gameplay test.

Run `python3 verify_package.py TARGET CANDIDATE_JAR STAGED/api/mariadb.jar STAGED/json-java.jar` with `TARGET` set to `fabric121`, `forge119`, `forge120` or `neoforge121`. This checks actual nested resources/classes, not just artifact names. For a reproducibility check, use a second clean checkout of the same pinned source, apply the manifest again, rebuild using the same SDK/JDK/Python and compare output files byte-for-byte.

## Database and attribution

Generated configuration now defaults to MariaDB and hostname-verifying TLS. Supply a MariaDB service account and password before first start, with the appropriate trust configuration. A blank password fails locally, without opening a pool. Existing configurations are not silently migrated. These direct-server builds do not qualify cross-server travel.

Only the MariaDB JDBC driver is bundled. Forge and NeoForge retain the unmodified Maven driver as a nested JAR. On Fabric the nested library adds the loader’s generated `fabric.mod.json`; its vendor entries, including bytecode and resources, match the original distribution individually, but the enclosing ZIP does **not** have the Maven JAR checksum. The old transitive JSON-java namespace in DesertWell is replaced in full, not stacked with a second copy. Original HuskHomes Apache-2.0 terms and attribution accompany these sources. Vendor distribution obligations still need review before publishing any binary.
