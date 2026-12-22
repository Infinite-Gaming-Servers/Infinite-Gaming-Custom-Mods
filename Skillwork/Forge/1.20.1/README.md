# Skillwork · Forge 1.20.1

This dedicated-server module targets **Minecraft 1.20.1 / Forge 47.4.23**. It observes ordinary Mining and oak/birch Woodcutting. It does not add combat XP, change vanilla drops, or implement active abilities such as Super Breaker or Tree Feller. It is a developer module, not an installable production release.

**Mining.** The [shared ore table](../../Common/1.21.1/src/main/java/igs/skillwork/GatheringCatalog.java) covers the stone and deepslate variants of coal, copper, iron, gold, redstone, lapis, diamond and emerald; Nether quartz ore and Nether gold ore; and ancient debris. The adapter accepts only a stock, unenchanted pick of a sufficient vanilla tier. It checks the original offered item type and count, native insertion result and the resulting registered item. Raw ore storage blocks, modded ores and replacement loot do not grant XP. Lit/unlit redstone changes alone are not replacements.

**Woodcutting.** Ordinary oak gives 70 XP; birch gives 90. Both require a plain stock axe and a single matching log drop.

For either skill the observer requires the same Survival player, connection, slot and tool, a normal point of wear, one successful removal and an unchanged visible drop. Only new chunks identified by Forge's native generation flag and exact stock noise-generator class are eligible. Unloaded, pre-existing or previously rewritten sites, nested/canceled operations and last-use tools do not earn credit. This deliberately undercounts ambiguous events. The generator-class gate is not an attestation of installed datapacks or of every mod's world-generation behavior.

## MariaDB and commands

The version-pinned Java 17 worker writes to the shared [InnoDB schema](../../NeoForge/1.21.1/schema.sql) asynchronously. A stable world, dimension and position identify a one-time credit regardless of who breaks the block. XP, revision and receipt commit together. No local file or SQLite fallback is used.

Both skills are off by default. In an isolated development server, set `SKILLWORK_FORGE_MINING_PREVIEW=1` for ores, `SKILLWORK_FORGE_TIMBER_PREVIEW=1` for timber, or both. Pre-provision a world row at revision zero and a least-privilege application user. Provide `SKILLWORK_WORLD` and the `SKILLWORK_MARIADB_` settings `HOST`, `PORT`, `SCHEMA`, `USER`, `PASSWORD` and `CA`; the CA must validate the selected database hostname. Do not commit credentials. `/skillwork status` reports writer availability. `/skillwork mining` and `/skillwork woodcutting` read only the requesting player's committed balance for the enabled skill.

## Developer verification

- On Linux, `bash build-native.sh --verify-ores` reobfuscates the Java 17 mod with the pinned Forge installer libraries. Set `FORGE_LIBRARIES`, `JAVA17_HOME`, `JAVA21_HOME` and `MARIADB_CONNECTOR_JAR`. `SKILLWORK_MAPPING_CACHE` is optional. The verifier checks real 1.20.1 registry identities, original loot rules and tool-tier tags; it separately checks the patched Forge producer, stock break/loot callsites and reobfuscated redirect descriptors. These are detached checks, not player/game tests.
- After building, `sh tests/verify-ore-ledger.sh` runs the exact mod's award factory and ledger with its embedded driver against a temporary TLS-only MariaDB on loopback. Provide `MARIADB_TOOLCHAIN` (an unpacked Linux MariaDB distribution in Debian's usr layout), `JAVA17_HOME` and `JAVA21_HOME`. The fixture starts a fresh database, exercises 19 synthetic sites, kills and reopens only that fixture daemon, and compares every ledger row after replay. It does not connect to a deployment.
- The unchanged stock Forge EULA gate stops the dedicated GameTest launch before a world or player exists. **An actual Forge player mining, receiving XP and reading that balance in game is unverified.** Results on Fabric/NeoForge do not substitute for that check. Forge 1.19.2 is a different target.
