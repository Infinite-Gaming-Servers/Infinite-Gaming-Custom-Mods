# Skillwork · Forge 1.19.2

This server-side module is pinned to Forge **43.5.2** and Minecraft **1.19.2**. It can observe where an ordinary oak or birch trunk was placed during world generation, and read a player's existing Woodcutting balance from MariaDB. Both functions are off by default. **It does not grant XP, enable perks, import profiles, or implement combat.** This is a development source checkpoint, not a production install.

## What counts as a generated trunk?

In this Forge version, the chunk load event cannot distinguish newly generated terrain. Even an empty protochunk is not proof: both a missing chunk and a failed read can produce one. Skillwork therefore checks the **specific log**, not the entire chunk:

1. During the native FEATURES pass, the vanilla noise generator decorates its actual center protochunk.
2. The registry identifies the configured feature as oak or birch. Its stock tree feature and straight trunk placer offer the corresponding vertical log to an air cell. The stock chunk setter must actually write that state and return the prior air.
3. The tree and its enclosing decoration must complete. Only confirmed positions transfer, once, from the same in-memory protochunk to its full chunk.

A later write at the position, even an identical replacement, invalidates the observation. Unload, restart, a loaded older chunk, a neighboring chunk, an unsupported tree, or exhausted tracking capacity cannot be used to infer origin. No tags are written to the world. This is evidence of an observed stock trunk-writing path, **not** an assertion that an entire biome, data pack, or saved world is unchanged. It is not a reward authorization mechanism.

## Commands and configuration

- `/skillwork status` reports the configured modes. Enabling the observer does not enable awards.
- `/skillwork origin <position>` is for a player with operator permission level 2, within three blocks of an already loaded position. Enable the diagnostic explicitly with `SKILLWORK_FORGE119_ORIGIN=1`.
- `/skillwork woodcutting` shows only the requesting player's committed Woodcutting XP for the configured world. Use `SKILLWORK_FORGE119_READONLY=1` and supply the world UUID in `SKILLWORK_WORLD`, plus the `HOST`, `PORT`, `SCHEMA`, `USER`, `PASSWORD`, and `CA` environment variables under the `SKILLWORK_MARIADB_` prefix. Keep deployment values outside the repository.

The reader requires MariaDB with verified TLS, an existing Skillwork schema, and a service account with only the SELECT privileges needed on `skillwork_world` and `skillwork_xp`. Unknown worlds or connection failures are reported as unavailable; no local balance or database write is substituted. Reads run on a bounded background queue.

## Verification boundary

The included `verify-origin.sh` runs 15 static checks of official Forge/Minecraft callsites and the reobfuscated hooks, plus 21 detached checks against stock registries, a real vanilla protochunk, and the coordinate-tracking state machine. It uses the same pinned SDK and environment inputs as `build-native.sh`. Neither command downloads dependencies or starts a server.

A separate, disposable TLS MariaDB 11.8.9 fixture exercised 17 read, permission, isolation, and crash/reopen conditions with Connector/J 3.5.11, including an independent database fingerprint. The stock launcher found the packaged mod and prepared the five mixins before the ordinary EULA gate. It did **not** run world generation, promote a live observed chunk, or test an authenticated player's commands. No production JAR is provided. Observe natural generation, mutation and promotion on an authorized server before relying on this diagnostic; keep rewards disabled until end-to-end break, placement and receipt behavior is independently proven.
