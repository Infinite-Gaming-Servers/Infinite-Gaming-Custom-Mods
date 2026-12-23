# Network voting

Direct, server-only voting for Forge, NeoForge and Fabric. The gateway accepts Votifier v2 submissions against the configured listing provider; the bridge delivers previously recorded votes to the intended realm. The two services share a vote ledger on MariaDB, while each realm uses its own crate-key store. A modded server's native claimant tracks online players and requests delivery over the authenticated bridge. No proxy or client mod is required.

This is a **source checkpoint**, not a production release. Verified packaging, replay and local test evidence do not establish delivery to a genuinely signed-in player or operation on separate hosts. No live configuration, credentials, JARs or game data are included.

## Online delivery

Players on a direct authenticated session can run `/claimvotekey`. The command accepts no target. An impersonated source cannot claim for someone else. Automatic checks begin after login and respawn. A delivered or parked vote schedules another check after 20 ticks to handle a backlog. Empty results schedule the next check in 1200–1239 ticks. Bridge failures and a full worker queue back off from 40 to 1280 ticks with up to 39 ticks of per-player spread. Manual checks have a 40-tick cooldown. The server dispatches at most two scheduled rechecks per tick. Only the current player and connection can receive the callback.

## Native claimant modules

| Directory | Minecraft / loader | SDK variable |
| --- | --- | --- |
| forge-1.19.2 | 1.19.2 / Forge 43.5.2 | `FORGE119_HOME` |
| forge-1.20.1 | 1.20.1 / Forge 47.4.23 | `FORGE120_HOME` |
| neoforge-1.21.1 | 1.21.1 / NeoForge 21.1.250 | `NEO_SDK` |
| fabric-1.21.1 | 1.21.1 / Fabric Loader 0.19.5, Fabric API 0.116.18 | `FABRIC_SDK` |

The current claimant checksums are from repeat builds with the available Java 21 compiler on Windows and official loader runtimes. The gateway runtime pins remain the original Linux operator pins. For the original offline build environment, set `JAVA_HOME` to JDK 21.0.13 and, for Forge, `JDK17` to JDK 17.0.19. Supply the prepared official SDK matching the relative paths and SHA-256 values in that module's `*-INPUTS.sha256`. Use Bash and GNU coreutils. From the module directory run `bash build.sh`, then `sha256sum -c EXPECTED.sha256`. Each build compiles twice and compares the candidates. Forge also remaps into its native runtime namespace. The checksums identify engineering candidates only.

## Gateway, bridge and MariaDB

The service and schema sources are under [gateway/work](gateway/work). Fresh schema definitions are provided for developer review, not for application over existing data. Use [the pinned Maven coordinates](gateway/checkpoint/gateway/dependency-coordinates.txt) and their matching checksums to supply ten unchanged dependency JARs in an external directory. Set `VOTE_VENDOR` to its absolute path. Run `bash gateway/build-offline.sh` from this directory. The script compiles the included unchanged NuVotifier API/common source independently and builds the IGS service JAR with both service entry points. For byte comparison, match the runtime hashes in [the artifact manifest](gateway/ARTIFACTS.sha256). No server is started.

## Source, dependencies and notices

See [license scope and credits](LICENSE-SCOPE.md) and [COPYING](COPYING). The compiler expects separate SDK and dependency inputs under their own terms; no game libraries, binaries or executable fixtures are stored on this branch. The [packaging checker](tools/verify_inventory.py) compares a prepared artifact set to the source and notice manifests. It does not install software or authorize redistribution.

## Crate key contract

Set `reward.key` to the **literal virtual key ID** in the target Crates catalogue, not the display name, crate ID, or a namespaced item ID. The four native readers accept 1–32 ASCII characters: a lowercase letter first, then lowercase letters, digits, hyphens or underscores. The gateway rejects incompatible settings at startup; new votes with an incompatible key are rejected before a ledger row can be created. Matching syntax does **not** register a key, select a crate, authorize an opening or grant a physical item.

For existing databases, a committed receipt with the original delivery ID, owner, key and quantity can still finish acknowledgement without a second credit. A queued unsupported denomination with no matching receipt is held as a conflict. No rows are deleted, no balances are transferred, and identifiers are never normalized. See [the compatibility checks](tests/README.md).

### Undeliverable votes

An unissued grant with an unsupported key, a key absent from the authenticated realm's MariaDB catalogue, or a conflicting receipt is parked on the original delivery. Subsequent valid votes for the same player can proceed. Restarts, lease expiry, or re-adding a missing key do not release or convert that grant. Consult the [operator guide](gateway/KEY-HOLDS.md) for the required development-schema upgrade, read-only health command and interpretation of its counts.

For fresh versus existing MariaDB schemas, see [check, apply and preflight](gateway/SCHEMA-UPGRADE.md). The gateway and bridge refuse incompatible local schema shapes before binding; the bridge also validates each enrolled realm.

The [Linux operator kit](operator/README.md) validates an inactive, checksum-pinned stage, keeps gateway, bridge and monitoring credentials separate, and runs the migrated bridge preflight and aggregate hold report.

Before starting after any routing change, [check the configured player destinations against the enrolled realms](operator/README.md#check-that-routed-realms-are-enrolled). A typo in a destination is not reported by the key-hold count.
