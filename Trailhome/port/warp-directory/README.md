# Trailhome: local warp directory

Trailhome is the Infinite Gaming Servers native port of HuskHomes. On a direct server, `/warps`, `/warplist` and `/warp` without a destination should show warps that the player can reach on that server, even when other servers share its MariaDB database.

This development source change applies the server filter **in the database query, before pagination**, using the exact configured server identifier. The direct directory reads current records rather than serving a cached menu. Ordinary permission filtering, the warp-list event, and upstream pagination remain in use. Reading the directory does not delete warps or change teleport history.

## Source

[0001-direct-mariadb-warp-directory.patch](0001-direct-mariadb-warp-directory.patch) contains the changes to the two common Java classes. It applies to the pinned [HuskHomes 4.11.2 source](https://github.com/WiIIiam278/HuskHomes/tree/e214eb17c6c45ea1388e62ce09eab447f876e328). From a clean checkout of that revision, run `git apply --check <path-to-patch>`, then `git apply <path-to-patch>`. The same patch was reapplied to the Trailhome predecessor and produced byte-identical source to the tested implementation.

## Verification scope

- **Fabric 1.21.1:** Ten new checks through native commands covered ordinary and operator browsing, aliases, page boundaries, state preservation and refreshed results after rollback, confirmed deletion and restart. The integrated session also exercised home, spawn, teleport requests and back history with real MariaDB. Actors were headless test fixtures, not signed-in players.
- **Forge 1.19.2 / 1.20.1 and NeoForge 1.21.1:** Eleven new directory cases per packaged target ran through the detached command adapter with real MariaDB. They included event cancellation and filtering, case-sensitive server IDs, and fresh results after database restart. The official loaders separately discovered each package; these checks did not establish gameplay on these loaders.
- **Distribution:** This is a reviewable source checkpoint, not a binary release or a complete distribution of the port. No deployment instructions or production certification are implied.

See [NOTICE](NOTICE) and the [Apache License 2.0](LICENSE).
