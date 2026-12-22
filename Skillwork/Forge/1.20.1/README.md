# Skillwork · Forge 1.20.1

This server-only developer module targets **Minecraft 1.20.1 and Forge 47.4.23**. It implements ordinary oak/birch Woodcutting, not the complete mcMMO skill set, Tree Feller or a production release. The Forge code is not interchangeable with NeoForge or Forge 1.19.2.

A native Survival break must originate in a newly generated stock-noise chunk and retain the same admitted player, tool slot, plain vanilla axe and single native log drop. The observer checks the 47.4.23 break event, exact successful removal, normal axe wear, the original loot insertion and the visible item entity after insertion. It does not create or alter loot, damage tools, or mint combat XP. Ambiguous, canceled or nested work, an old/reloaded or rewritten log site, an unseen pending entity, and a tool on its last use earn no credit. These conservative gates may undercount legitimate harvests.

Ordinary oak gives 70 XP; birch gives 90. The source shares the [fenced MariaDB ledger and asynchronous worker](../../NeoForge/1.21.1/src/main/java/igs/skillwork/) with NeoForge. A stable world, dimension and position identify a one-time credit independent of a player's UUID or log replacement. XP, revision and receipt commit together. There is no file or SQLite fallback. By default the writer is off. `/skillwork status` reports availability; `/skillwork woodcutting` reports only the requesting player's committed XP.

For isolated development, provision the shared [InnoDB schema](../../NeoForge/1.21.1/schema.sql), a world row at revision zero, and a least-privilege application user. The dedicated server requires `SKILLWORK_FORGE_TIMBER_PREVIEW=1`, `SKILLWORK_WORLD` and `SKILLWORK_MARIADB_HOST`, `PORT`, `SCHEMA`, `USER`, `PASSWORD` and `CA` (the last six have the same `SKILLWORK_MARIADB_` prefix). Use a CA valid for the selected host. No runtime schema creation and no credentials belong in the repository.

## Developer verification

The offline Linux `build-native.sh` uses only the pinned Forge installer's official server libraries, mapping files and reobfuscation tool. Supply `FORGE_LIBRARIES`, `JAVA17_HOME`, `JAVA21_HOME`, and the original `MARIADB_CONNECTOR_JAR`. It validates the SDK inputs and optionally reuses verified mapping artifacts through `SKILLWORK_MAPPING_CACHE`. It writes a development jar to `build/`; Minecraft assets, Forge jars, proprietary mappings and the JDBC binary are not part of this source tree.

The source tests in `src/test/java` distinguish detached stock Minecraft item/registry and source-trust checks from actual database tests. The stock Forge launcher recognized the mod and selected its mixin configuration. The unchanged EULA guard stopped the disposable stock run before world startup: **actual Forge player harvests and XP delivery on a running server have not been verified**. Native Fabric/NeoForge tests are not counted as Forge gameplay evidence.
