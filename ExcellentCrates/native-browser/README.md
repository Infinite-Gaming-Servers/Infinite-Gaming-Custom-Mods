# ExcellentCrates native browser

This source checkpoint adds an inspectable contents grid to the native read-only reward and milestone menus. The development module now includes opt-in ledger openings.

ExcellentCrates 6.6.1 selects the first reward item by default. With `Custom_Preview: true`, the reward and milestone views use `PreviewData` instead. The actual reward content, count, configured odds and opening thresholds remain unchanged. The browse menu also supports plain vanilla item bundles of one to 27 stacks. It validates every item in a contiguous-index export, keeps the actual input order (including repeated items), and shows each stack, in order, in a read-only contents screen. Click a bundle or explicitly enabled custom icon to see the actual reward, not its advertising icon. Back returns to the same reward page or milestone page. Small bundles retain their short contents tooltip. The displayed icon remains the first configured stack unless a validated custom icon is selected. Unsupported data and invalid or oversized bundles are refused rather than silently truncated. The optional staff key service accesses MariaDB. Reward and milestone previews remain read-only.

## Opt-in ledger openings for development

Keep this disabled on production servers. The protected-save research route stays disabled. The separate ledger route uses ordinary native inventory updates and a durable MariaDB inbox. A successful inventory update does **not** prove that Minecraft has persisted it to disk.

On an isolated authenticated dedicated server, configure the key service below. Have a migration account install `opening.sql` and `reconcile.sql` once after the voting key schema and `admin-keys.sql`. Grant the runtime account SELECT, INSERT and UPDATE on crate_order, crate_progress and crate_voucher. Reserve reconciliation access for a separate operator. Set `IGS_CRATES_PLAY=enabled` before startup. Grant `igs.crates.play` to participating players in LuckPerms. An explicit denial wins, an undefined node falls back to operator level 2, and staff grants do not implicitly grant play. Commands require a direct connected player.

Use a new full UUID for each purchase or withdrawal. Reuse the same UUID on retry. For multiple enabled prices include the 1-based option number in preview order. A price may require up to four distinct keys. All entries are debited together.

```text
/igscrates play open <crate> <request-uuid> [price]
/igscrates play withdraw <key> <request-uuid>
/igscrates play physical <crate> <request-uuid> [price]
/igscrates play inbox
/igscrates play claim <request-uuid>
```

Open spends the configured quantity. Withdraw converts one virtual key into a claimable, owner-bound tripwire hook. Claim it and hold it in your main hand to substitute it for the first entry costing one matching key. Other entries are charged to virtual balances. The server records one redemption per serial. Copies and stale hooks cannot buy another reward. This is a native voucher format. Arbitrary hooks are refused.

Each purchase records the chosen stacks and any milestone before a claim. Limits use a fixed window from its first purchase, or a lifetime cap when no cooldown is configured. A bundle and its milestone must fit in 36 slots. Empty one slot per stack before claiming. A full inventory returns the claim to READY without inserting a partial bundle. Inbox lists up to ten outstanding requests. Retrying a completed purchase returns its prior state.

### Legacy physical keys

Import a trusted inventory export only after freezing transfers and retiring the corresponding legacy units. Give each unit a stable, unique UUID in that export. Retain that manifest for reruns. For example, a stack of three requires three different unit UUIDs. Never accept a client-provided manifest, a plain item name or a screenshot as proof of ownership.

Install `import-physical.sql` once using the migration account. Register the key ID in the realm catalogue. For each unit bind the realm, original unit UUID, authenticated owner UUID and key ID to the following procedure on a dedicated migration connection. Keep execution rights away from the gameplay account.

```sql
CALL crate_import_unit(@realm, @legacy_unit_uuid, @owner_uuid, @key_id);
```

A successful call creates one owner-bound voucher in the player's inbox. An identical retry returns the same order. Conflicting reassignment is refused. The original carrier is replaced by a serialized native hook. Copied key YAML accepts `Virtual: false` with supported single-unit vanilla ItemData. Use it as the first price entry with amount 1. It requires the physical command and may be followed by up to three virtual entries.

### Automatic login recovery

For upgrades from the original opening schema, stop all writers, back up the database and apply `upgrade-recovery.sql` once. Fresh installations use the updated `opening.sql`. Do not mix old and new writers. All servers sharing player data must use the same realm and key database.

Every claim reserves its frozen order before dispatch. On authenticated login, a reservation that never dispatched returns to READY. A delayed worker cannot issue a recovered reservation. Inventory insertion records a unique attempt tag on the native player. Login recovery confirms an interrupted ISSUING order only when the player and saved attempt receipt match. It neither rerolls the reward nor inserts it again. Tag cleanup runs on the server thread after the recovery transaction commits. A failed database connection or a full queue defers recovery to a later login.

The worker does not force a player save. Unconfirmed deliveries with no persisted receipt cannot safely be classified as lost, because items can move between players or containers. No timeout triggers a replacement.

### Recovery after interruption

READY survives restart. Claim the original request. ISSUING means the worker reserved delivery but final acknowledgement is uncertain. DELIVERED means inventory insertion was acknowledged. A server crash before a player save can still lose that change. Never blindly retry an uncertain delivery or issue a replacement key.

Stop all writers in the affected realm. Compare the order, player save, transfer history and backups. Leave the order untouched if the evidence is inconclusive. With a separate recovery account inspect the identifiers and call the procedure with the precise values and incident record. Only use REQUEUE for verified loss, or CONFIRM for verified delivery of an ISSUING order.

```sql
SELECT HEX(player), HEX(request_id), HEX(attempt), state, outcome, updated_at
FROM crate_order WHERE request_id = UNHEX(REPLACE(@request_uuid, '-', ''));
CALL crate_resolve(@realm, @owner_uuid, @request_uuid, @attempt_uuid, @decision, @incident_reference);
```

The procedure checks realm, owner, order and attempt and records the operator and evidence. Requeue restores the original frozen outcome without a reroll or another debit. A spent voucher remains spent. These exceptional cases require manual review because inventory and MariaDB have separate persistence boundaries.

## Virtual key administration

Grant `igs.crates.admin.keys` or the existing `igs.crates.admin` node to trusted operators. Use the target player's canonical UUID. Supply a different request UUID for each intentional change. Reuse the original request UUID and identical arguments from the same admin account after an uncertain result. A replay returns the historical result, even if subsequent transactions changed the balance.

```text
/igscrates browse keys balance <player-uuid> <key>
/igscrates browse keys give <player-uuid> <key> <amount> <request-uuid>
/igscrates browse keys take <player-uuid> <key> <amount> <request-uuid>
```

The optional service uses the existing Network Voting MariaDB realm schema. Back up the schema and apply [admin-keys.sql](admin-keys.sql) once before use. The runtime needs SELECT on crate_realm and virtual_key_catalog, SELECT/INSERT/UPDATE/DELETE on virtual_key_balance and SELECT/INSERT on crate_admin_receipt. Use InnoDB and a dedicated account. Retain receipts for replay protection. Key IDs must already exist in virtual_key_catalog.

Set server process variables `IGS_CRATES_ENDPOINT` (host:port/schema), `IGS_CRATES_REALM`, `IGS_CRATES_USER`, `IGS_CRATES_PASSWORD` and `IGS_CRATES_DRIVER` (absolute path to the unmodified Maven Central org.mariadb.jdbc:mariadb-java-client:3.5.11 JAR outside mods). Connector/J uses verify-full TLS. The driver is loaded on demand and is distributed separately under LGPL-2.1-or-later. Keep credentials out of Git. These commands write real balances. Use only an isolated development schema during qualification.

## Staff permissions

Grant `igs.crates.admin.keys.balance` for inspection, `igs.crates.admin.keys.give` for credit or `igs.crates.admin.keys.take` for debit. Each action checks its own node first, then `igs.crates.admin.keys`, then `igs.crates.admin`, then the operator fallback. An explicit denial ends the lookup.

For LuckPerms servers, grant the admin group access with `/lp group admin permission set igs.crates.admin true`. For status alone, grant `igs.crates.admin.status` for `/igscrates browse status`.

Use `/igscrates browse reload` with `igs.crates.admin.reload` to read the copied configuration again. Invalid input retains the previous catalogue. Reloading replaces the preview snapshot and invalidates old menus.
Use `/igscrates browse validate` with `igs.crates.admin.validate` to check the entire copy without installing it.

Run staff commands directly as a connected player. The current contextual action permission takes priority over the admin node. If both are undefined, or LuckPerms is absent, the player and command source need Minecraft permission level 2. An unavailable installed provider, missing user or missing context denies access. Ordinary browsing needs no staff grant. Key administration changes virtual balances only.

For compilation set `LUCKPERMS_API_JAR` to the Maven Central `net.luckperms:api:5.4` JAR. The API is compile-only.

## Read-only offer API

The three modules expose a typed native reader for the one-virtual-key fixed-window subset. The [separate held planning library](../native-custody/offer-planner/README.md) uses those terms with the existing protected MariaDB weighted-plan schema. Browsing does not connect to it, and a plan cannot authorize a payment or a reward. The rest of the valid preview catalogue stays read-only.

### Matching reward odds across loaders

The native reward menu now uses the [same configured-odds contract](shared/ODDS-CONTRACT.md) as the pinned Fabric catalogue. The three loader builds compile one shared implementation. This fixes different six-decimal percentages for the same YAML in rare rounding cases and removes dependence on input ordering when summing many small weights.

### Viewing opening prices

In `/igscrates browse preview <crate>`, choose **View configured payment options**. Each slot in the price view represents **one alternative**; its tooltip lists **all the keys** that option requires. It shows the configured name and representable icon (or a neutral paper icon when omitted). The screen never checks player balances, takes a key, or opens the crate. Use **Back to reward previews** to return.

The supported subset is at most nine options with one to four distinct virtual keys per option; a key may be reused in a different alternative. Disabled options are validated but not displayed. A completely disabled catalogue entry, ambiguous duplicate key within one option, currency or physical keys, or unsupported/invalid entries refuse the crate preview rather than changing the price. An empty, unpriced crate remains viewable and has no price button. This is not the upstream purchasing/affordability screen.

| Module | Target | Runtime |
| --- | --- | --- |
| forge119 | Forge 43.5.2, Minecraft 1.19.2 | Java 17 |
| forge120 | Forge 47.4.23, Minecraft 1.20.1 | Java 17 |
| neo | NeoForge 21.1.250, Minecraft 1.21.1 | Java 21 |

## Checks

Against the [Fabric menu contract](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/commit/04c567bc36f702b0fd0c0ec41ddb9547bf7528f3), GD01–GD18 pass on all three target SDKs: 18 distinct cases, repeated three times. Tests render the real vanilla 9×6 container using an ownerless detached inventory. They exercise the same pure navigation reducer that authorized clicks use; every click type from an invalid actor remains blocked. Checks cover returning to reward page two or the triggering milestone, all 27 quantities in an out-of-order contiguous export, registry IDs with digits, native stack limits and non-takeable items. They do not substitute for a signed-in click or real client rendering. Forge ran against the exact reobfuscated SRG modules on Java 17, NeoForge against its official-name Java 21 module. No live server/EULA probe was rerun for these new hashes.

Display expansion does not add payable contents: the old single-stack, noncustom shape and original material/metadata restrictions remain required for virtual-key and item-currency planning. A bundle or active custom icon may be inspected, not spent. Price menus and key definitions retain their previous registry allowlist.

Eighteen new price-option cases (PO01–PO18) ran on each exact loader package, covering native navigation items and tooltips, single versus compound/alternative pricing, independent quantities and display icons, disabled and genuinely free inputs, refusal cases, unchanged player inventory, and transitions between price, milestone and reward screens. Run `python3 verify-prices.py` with the same `JDK21` and `EXCELLENTCRATES_661` pins described below to check upstream availability, entry requirements, quantity and menu call paths.

Fifteen custom-icon cases (CP01 to CP15) and twelve additional bundle cases (BP01 to BP12) ran on all three exact loader packages. The latter cover ordered contents, stacking quantities, source encounter order versus numeric key sorting, independent custom icons, milestone content, unsupported entries, bounds and immutable lists. They cover separate reward/display identity and quantity, both inventory menus, milestone contents, unchanged economics, disabled and omitted switches, unsupported descriptors, and independent native stacks. The target-specific evidence directories record native detached checks and normalized package identities. The detached harness uses the official vanilla item registry and container classes. It does not claim authenticated gameplay, a live world, client rendering, MariaDB transaction behavior, or readiness for a production deployment. The official dedicated loaders discovered the exact candidates and stopped with the EULA unchanged.

## Contributor reproduction

Keep the sibling `shared/` directory in the checkout. From each loader folder, run `bash build.sh` with the SDK identified below. The source inputs are the exact loader-specific Java/resource snapshots; build.sh checks their hashes, compiles them, packages the YAML dependency and checks candidate reproducibility. Test sources are included; no vendor or test binaries are published. Java 21 is used for compilation; legacy loader runtime and remapping use Java 17. Build products are local and must not be installed as production releases.

- **Forge:** set `F119_VENDOR` / `F120_VENDOR` to the appropriate prepared Forge SDK root (official dedicated libraries under `server/libraries`, named compile artifacts and the official-to-SRG mapping under `build/` as listed in `vendor-cp.sh`). Set the matching `F119_J17`, `F119_J21`, `F119_YAML` or `F120_J17`, `F120_J21`, `F120_YAML`. Each build validates exact vendor, mapping and YAML input hashes; these inputs are not redistributed here.
- **NeoForge:** set `IGS_PREVIEW_NEO` to the official server SDK root, `IGS_PREVIEW_JDK` to JDK 21, and `IGS_PREVIEW_YAML_NEO` to SnakeYAML Engine 2.10. Exact resolved inputs are checked by the scripts.
- **Tests:** use disposable Linux fixtures only. With `OUTSIDE_NET_NS` set to the original network namespace link, run the loader's `bash run-detached.sh` and `bash run-stock.sh` under a separate loopback-only user/network namespace. The NeoForge double-registration check also requires the hash-pinned earlier preview artifact in `LEGACY_PREVIEW`. It is not bundled.
- **Parity reference:** set `JDK21` to the JDK directory and `EXCELLENTCRATES_661` to the official upstream 6.6.1 JAR, then run `python3 verify-upstream.py`. It checks the pinned JAR and item selection calls in both upstream menus. To verify the upstream bundle ordering, additionally set `NIGHTCORE_2100` to the NightCore 2.10.0 JAR and `SPIGOT_API_12110` to the official shaded Spigot API snapshot 1.21.10-R0.1-20251209.161938-19. Run `python3 verify-bundle.py`: this checks all three vendor hashes and uses the actual Bukkit configuration API on synthetic YAML documents without booting a server.

## License and attribution

The native adapter source is provided under GPL-3.0-only; the complete license text is included in each loader directory. This is an independent Infinite Gaming Servers native implementation for compatibility with **ExcellentCrates** by **NightExpress** ([upstream](https://github.com/nulli0n/ExcellentCrates-spigot)). ExcellentCrates and NightCore are not bundled. Minecraft, Mojang mappings, Forge, NeoForge, Java runtimes and vendor binaries remain under their respective licenses and are not redistributed here. The build references the unmodified SnakeYAML Engine 2.10 library (Apache-2.0); this checkpoint includes no library binaries.

## Virtual key regression test

Use a disposable MariaDB instance with verified TLS. Create an empty voting key schema, apply `admin-keys.sql` and `opening.sql`, insert realm singleton `(1,'test')` and catalogue keys `normal` and `bonus`. Configure the five IGS_CRATES environment variables for that test database only. This test creates balances and receipts. Discard the database after each run.

Set CP to the built runtime module, Minecraft runtime libraries, SnakeYAML Engine and Brigadier JAR separated by the platform classpath separator. With JDK 21 on Unix run

```sh
javac --release 17 -cp "$CP" -d build/key-test qa/key-admin/KeyCheck.java
java -ea -cp "build/key-test:$CP" dev.igs.crates.preview.KeyCheck
```

The dispatcher test supplies a synthetic authorization predicate. It exercises the actual command parser, worker and database, without loading a Minecraft player or LuckPerms provider.

For the simulated permission checks, add the pinned LuckPerms API to CP and run

```sh
javac --release 17 -cp "$CP" -d build/key-test qa/key-admin/PermissionCheck.java
java -ea -cp "build/key-test:$CP" dev.igs.crates.preview.PermissionCheck
```

## Testing on hosts without symlink privileges

Compile qa/UnixFixture.java separately with Jimfs 1.3.0 (SHA-256 82494408bb513f5512652e7b7f63d6f31f01eff57ce35c878644ffc2d25aee4f) and the SDK Guava library. Include both and the runner on the test classpath only. Run UnixFixture admission.PolicyProof and UnixFixture preview.DetachedBrowserProof <absolute-path-to-unix_args.txt> in separate JVMs. These runs use Unix filesystem semantics for the disposable fixture directory. They preserve the original assertions and leave the normal host-filesystem entry points intact.


### Restart test for a disposable realm

Use the KeyCheck classpath above. Generate four unique UUIDs for an owner, a pending request, an applied request and an attempt. Keep their order and values unchanged for both runs. With assertions enabled, invoke KeyCheck with `stage` and the four UUIDs, restart the disposable database, then invoke it in a fresh JVM with `recover` and those UUIDs. The fixture supplies a simulated native attempt tag. It verifies that the undelivered order returns to READY, the matching receipt completes only its own order and the original debit remains unchanged.

### Authenticated staging checks

Use two signed-in test players on an isolated online-mode server per loader. Verify explicit denial for the second player and access for the first. Import one retired unit twice and verify one voucher appears. Try the voucher as the wrong player, then redeem as its owner with a second virtual price entry. Verify no debit on insufficient funds, a single debit after replenishment and no second reward after replay. Fill inventory, claim, clear enough space and retry. Reconnect after a saved claim and verify the matching receipt disappears without a second grant. Preserve order IDs and before/after balances. Never use real balances for these tests.
