# Skillwork 1.21.1 shared gathering data

Fabric and NeoForge compile the same loader-independent [stock ore table](src/main/java/igs/skillwork/GatheringCatalog.java). Each loader still has its own gameplay hooks, provenance checks and test fixture. Sharing constants does not establish that other skills, perks or loaders are equivalent.

Mining XP is taken from the [pinned mcMMO experience configuration](https://github.com/mcMMO-Dev/mcMMO/blob/2b99a73b9e6bb3ebfcd13b56cc3a52df624bc749/src/main/resources/experience.yml). The source is GPL-3.0-only; see the [license text](../../NeoForge/1.21.1/LICENSE). The ordinary loot IDs and quantities are checked against Minecraft 1.21.1 resources supplied locally for verification, not redistributed.
