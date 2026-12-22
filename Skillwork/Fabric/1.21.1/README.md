# Skillwork · Fabric 1.21.1

Native noncombat progression for Fabric dedicated servers, using MariaDB for durable awards. The normal woodcutting path observes the result of a vanilla harvest: a naturally generated oak or birch log cut with a plain stock axe keeps its ordinary item drop and tool wear. A confirmed harvest records the pinned base value against the player's Woodcutting profile. Replacing a log at the same coordinates does not grant another award.

This branch contains development source, not a production release. Its narrow native paths do not implement all of mcMMO. Multi-block Tree Feller, all log species and tools, gameplay parity on other loaders, and acceptance on a live server are separate. No combat skills or combat XP are included.

## Developer inputs

Use Java 21, the Minecraft 1.21.1 **intermediary** dedicated-server classes, Fabric Loader 0.19.5, Fabric API 0.116.18+1.21.1 compiled for the same mappings, MixinExtras, and the external compile dependencies. `build-native.sh` takes the intermediary server JAR, an independently prepared Fabric compile classpath and the unmodified MariaDB Connector/J 3.5.11 JAR. No vendor JAR, credentials, or production configuration are checked in. See [notices](NOTICE.md).
