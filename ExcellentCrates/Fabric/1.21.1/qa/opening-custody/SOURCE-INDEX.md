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

**Original equal-weight checkpoint (historical):** parent commit `b55f8165beedeb55ad8ddce754fdb7908d9511f7`, read-only candidate SHA-256 `2fe1e587ebc76c6dea522fc9119a19609e7a84f4fc87363f7e1f2642d974101c`. Isolated test companion class/JAR digest `f5ba783f9673313f68475d45149294068e6047bf2a13f1d9f609db93347c2f6f`. These are identities, not downloads.

## Copied YAML to durable quote

The companion mod now projects a narrowly representable offer from the same validated Minecraft registry and YAML parser used by its menu. It accepts a positive fixed window and cap, one virtual key, and supported plain gold/diamond/emerald stacks. Multiple-key prices, incompatible items or active milestones cannot enter this projection. The digest includes the crate and key IDs, timing, reward and rarity weights, native item IDs and quantities. Reordered rows, display-only text and unreferenced rarities are not economic changes. An offer is **not** admission, a key debit, or delivery permission.

The dedicated `CopiedCatalogueCheck.java` test generates a fresh upstream-format copy, loads it through the actual read-only server mod, and feeds its typed terms into the independently scoped MariaDB planning engine. It never installs a new command, authenticates a player, spends a key, creates an opening intent or delivers the item. The legacy three-mode synthetic opening test shares the loader and database tooling; its richer synthetic permissions/timers do not imply full YAML authoring support.

**18 distinct native/DB checks (CY01–CY18):** native terms; displayed rarity shares; native item IDs/counts; reordered YAML; unused rarity; changed cooldown; changed cap; refusal of a two-key price; refusal of unrepresentable iron; changed reward quantity; absent catalog authority; persisted first quote with exactly two draws; edits cannot reroll; independent one-plan/no-debit SQL read; unchanged source and fixture inventory; fresh Fabric process after MariaDB SIGKILL retrieves the earlier four-diamond plan; later approved digest still distinct after restart; no reward issued on recovery. The full integration also repeats the three-mode native custody/restart checks separately; repeats are not counted as new.

Module SHA-256: `f4db7f83826896e26d57581646bb4d78c248acc7f24300ff412df022fcba7def`. Separate QA-only companion SHA-256: `40057ad6de5d4d1cd2c7774e566cd36cefec4eff91065985e72656a58e186ecf`. The published [build recipe](../../build-fabric.sh) recreates the module from the canonical SnakeYAML Engine 2.10 input; it documents the wrapper and preserves all 263 upstream entries, adding only the Fabric descriptor. No binary is included.

### Attribution

IGS native compatibility and test source: GPL-3.0-only; see [COPYING](COPYING). Compatibility target: [ExcellentCrates 6.6.1](https://github.com/nulli0n/ExcellentCrates-spigot/tree/d9ba2393a5dc812368379acc907f61a34aabb7bb) by its upstream authors, with NightCore 2.10.0. No official affiliation. Maria.java and the two baseline SQL files are retained unchanged from IGS's earlier commit `5aaecb65e8225f55b2e0f8f54b380b58c517f756`. No third-party classes or source archives are included.
