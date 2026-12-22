# Skillwork · Fabric 1.21.1

Native noncombat progression for Fabric dedicated servers, using MariaDB for durable awards. The normal woodcutting path observes the result of a vanilla harvest: a naturally generated oak or birch log cut with a plain stock axe keeps its ordinary item drop and tool wear. A confirmed harvest records the pinned base value against the player's Woodcutting profile. Replacing a log at the same coordinates does not grant another award.

This branch contains development source, not a production release. Its narrow native paths do not implement all of mcMMO. Multi-block Tree Feller, all log species and tools, gameplay parity on other loaders, and acceptance on a live server are separate. No combat skills or combat XP are included.

## Ordinary ore Mining

The MariaDB-backed gathering preview covers all 18 Minecraft 1.21.1 `*_ore` blocks plus Ancient Debris. Overworld coal, copper, iron, gold, redstone, lapis, diamond and emerald each have a separate stone/deepslate payout. Nether quartz gives 300, Nether gold gives 1,300 and Ancient Debris gives 7,777 Mining XP. Fabric and NeoForge compile the [same upstream-derived ore table](../../Common/1.21.1/src/main/java/igs/skillwork/GatheringCatalog.java).

Use a plain vanilla pickaxe of a tier that can harvest the ore. A successful Survival break of an untouched deposit in a newly generated stock-noise chunk must produce the original native item entity and quantity and cost one durability. A normal redstone brightness change is not a placement. Old or reloaded chunks, replacements, modified or enchanted tools, final-use tools, and edited or rejected drops grant no ordinary ore XP. That also applies to marked repair-preview tools. Vanilla drops, orbs and tool breakage remain vanilla. The separate optional Super Breaker preview stays scoped to its existing iron-pickaxe coal path.

## Developer inputs

Use Java 21, the Minecraft 1.21.1 **intermediary** dedicated-server classes, Fabric Loader 0.19.5, Fabric API 0.116.18+1.21.1 compiled for the same mappings, MixinExtras, and the external compile dependencies. `build-native.sh` takes the intermediary server JAR, an independently prepared Fabric compile classpath and the unmodified MariaDB Connector/J 3.5.11 JAR. No vendor JAR, credentials, or production configuration are checked in. See [notices](NOTICE.md).

### Native ore verification

The Fabric test uses the official GameTest runner and in-process synthetic actors, not a signed-in player. It mines untouched Overworld and Nether deposits, checks an unmined reserve after the world is saved/reloaded, then mines the original coordinates again in a fresh same-seed game world against the recovered MariaDB ledger. It does not accept a EULA, deploy a server, or require a real account.

Run `tests/verify-ores.sh` with the development-build inputs above, `FABRIC_RUNTIME` pointing to the pinned prepared Fabric 1.21.1 server runtime (including its API and GameTest modules), and `MARIADB_TOOLCHAIN` pointing to an unpacked MariaDB 11.8.9 Debian distribution. A local temporary database, TLS material, actors and test worlds are created for the run. The fixture classes never enter the normal mod JAR.
