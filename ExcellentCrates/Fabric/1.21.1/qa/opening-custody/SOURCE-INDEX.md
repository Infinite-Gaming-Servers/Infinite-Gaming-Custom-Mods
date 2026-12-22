# Fabric opening custody: isolated test source

This directory contains the actual Java and MariaDB code exercised by the opening/recovery GameTest. It is intentionally **not** compiled into the server mod. Do not install it on a game server, apply these SQL files to a running database, or enable a crate opening command. The adjacent Fabric module contains the command and menu implementation. This fixture is not a deployment model.

| Source | What is exercised | What it does not prove |
|---|---|---|
| `src/dev/igs/recovery/WeightedPolicy.java` | Two-stage rarity/reward selection delegates to the Fabric module's actual `RewardBuckets`; permission/DAILY filters, fixed or permanent opening limits, pinned item/count. | Its bounded text fixture is not a general upstream YAML importer. |
| `MixedCustodyProof.java`, `Maria.java`, `sql/` | Three ordered generations (free virtual, item cost, issued key), durable InnoDB reservation, SQL-committed reward quote, and paired receipts. Connection uses verify-full TLS with a caller-provisioned CA. | Not an upgrade migration or an audited production permission setup. |
| `NativeMixedWitness.java`, `MixedFreeze.java` | Checks actual stock save file pairs and bounded slot contents; an absent or ambiguous witness cannot complete delivery. | Not a universal barrier against external mod writers. |
| `StockCustody.java`, `SyntheticOwner.java`, `mixin/` | Synthetic owner only, native inventory/save handoff and restart. No login, network connection, or real player's data. | No signed-in owner identity or production inventory custody proof. |
| `WeightedOpeningGameTest.java`, `resources/`, `fixtures/` | QA-only Fabric entry point with explicitly generated item/key, timing, permission, and weighted examples. | Not part of the live mod and not user/server configs. |
| `verify-pinned-upstream.py`, `verify-pinned-stock.py` | Read-only checks for expected ABI/ordering against operator-supplied pinned artifacts. | Static checks are not a game session. |

**Last independent native evidence for this source:** a disposable Fabric 1.21.1 GameTest, MariaDB 11.8.9 and Connector/J 3.5.11 verified three opening modes on one synthetic owner; the final receipt followed stock primary/backup readback. Twice restarting both the game and DB preserved the bound reward without a second debit or award. Sixteen equal-weight cases and three separate real menu checks passed. The unchanged normal server stops at `eula=false`; no signed-in test was performed. The lab's testing-only clock and test-only identities are not part of the live mod.

### Reproduction boundaries

Use JDK 21, Minecraft 1.21.1 Fabric Loader 0.19.5/API 0.116.18, a disposable Linux user+network namespace with **only loopback**, and fresh temporary storage. Set `FABRIC_SDK` to a provisioned SDK containing `server-intermediary.jar`, `server.jar`, `libraries/`, `versions/`, `launcher-libs/`, `compile-fabric/`, and `mods/` (Fabric API/GameTest). Supply `MARIADB_TOOLS` pointing to the extracted Linux amd64 MariaDB toolchain and `CONNECTOR` to the unmodified connector JAR. Set `ORIGINAL_NET_NS` to the outer namespace identity before entering isolation, and `ADMISSION_CANDIDATE` to the built read-only module. Run `bash run-native.sh` **only in that namespace**. It creates an empty transient database and fresh per-run secrets. There is no external DB target. GameTest JVMs and the disposable MariaDB process are intentionally halted as part of restart checks. No upstream/game/dependency binaries, credentials, save files, logs or databases are distributed here.

**Pinned companion mod for this checkpoint:** parent commit `b55f8165beedeb55ad8ddce754fdb7908d9511f7`, read-only candidate SHA-256 `2fe1e587ebc76c6dea522fc9119a19609e7a84f4fc87363f7e1f2642d974101c`. Isolated test companion class/JAR digest `f5ba783f9673313f68475d45149294068e6047bf2a13f1d9f609db93347c2f6f`. These are identities, not downloads.

### Attribution

IGS native compatibility and test source: GPL-3.0-only; see [COPYING](COPYING). Compatibility target: [ExcellentCrates 6.6.1](https://github.com/nulli0n/ExcellentCrates-spigot/tree/d9ba2393a5dc812368379acc907f61a34aabb7bb) by its upstream authors, with NightCore 2.10.0. No official affiliation. Maria.java and the two baseline SQL files are retained unchanged from IGS's earlier commit `5aaecb65e8225f55b2e0f8f54b380b58c517f756`. No third-party classes or source archives are included.
