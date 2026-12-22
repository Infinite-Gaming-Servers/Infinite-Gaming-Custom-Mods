# Fabric natural-observer verification

Run `python3 verification/verify-natural-package.py <remapped-server-mod.jar>` to check metadata, all eight required mixins, the four distinct observers and writers, the existing ClearLag classes, and the unmodified nested Connector/J. These are package checks, not runtime tests.

The fixture in [gametest](gametest/) is separate from the mod and is not loaded by end users. Compile the Java class and its Fabric GameTest entry point against Minecraft 1.21.1 official mappings and Fabric GameTest API. Supply the validation JAR's SHA-256 as the JVM property `prism.expectedJarSha256`. Test only a **disposable** server and database; the fixture deliberately sets up synthetic blocks and weather. No player logs in.

The combined source was compiled with Java 21, remapped to Fabric intermediary names, and mounted on a held baseline with ClearLag unchanged. Two native scenarios ran on Fabric Loader 0.19.5, API 0.116.18, MariaDB 11.8.9 with TLS, and Connector/J 3.5.11:

1. Four independently configured writers. One source froze, snow fell at a second location, a four-layer snow block melted and one wheat age advanced. A beetroot matured normally but produced no record.
2. Fresh server test world, same scratch database: set `prism.qa.negative=selective`, give ice an untrusted CA, and leave snow-melt logging off. All vanilla changes still took place; only a new snowfall row and wheat row were added. Earlier ice and melt records remained the only rows in their tables.

Each run made 12 named native assertions. An independent MariaDB reader checked counts, unique event IDs, exact locations and payloads, and independent scope IDs (14 assertions per scenario). An initial rehearsal had no live database and correctly reported gaps; it is not included in the passes. This is evidence for the **combined observers** on a held base; it does not qualify an entire public-branch build, other loaders, or a production release.
