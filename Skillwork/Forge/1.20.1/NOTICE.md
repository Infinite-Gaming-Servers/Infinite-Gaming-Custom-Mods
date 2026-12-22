# Attribution

Skillwork is an independent native noncombat port by Infinite Gaming Servers and is not an official mcMMO release. Its source carries GPL-3.0-only identifiers and the complete GPL license. The upstream mcMMO authors are credited for the progression design and resource XP values: [pinned mcMMO source](https://github.com/mcMMO-Dev/mcMMO/tree/2b99a73b9e6bb3ebfcd13b56cc3a52df624bc749) and [experience configuration](https://github.com/mcMMO-Dev/mcMMO/blob/2b99a73b9e6bb3ebfcd13b56cc3a52df624bc749/src/main/resources/experience.yml).

The MariaDB Connector/J 3.5.11 dependency remains an unmodified nested jar; its LGPL-2.1 text is in licenses/. [Exact MariaDB source release](https://github.com/mariadb-corporation/mariadb-connector-j/releases/tag/3.5.11). Minecraft, Forge and their mappings are external developer/runtime prerequisites and are not redistributed here.

The Forge 47 Java 17 ledger and worker are pinned to the IGS implementation at [a2727ae](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/tree/a2727ae/Skillwork/NeoForge/1.21.1/src/main/java/igs/skillwork). Keeping those sources beside this adapter prevents future NeoForge-only APIs from silently changing the Forge build. Ordinary Mining uses the common Skillwork catalog; the loader adapter and tests do not redistribute Mojang's registry or loot data.
