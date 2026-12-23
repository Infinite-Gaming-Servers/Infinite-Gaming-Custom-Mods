# ExcellentCrates native port · Fabric 1.21.1

**Server** · The Fabric module exposes read-only crate browsing, configured reward odds, milestones and validation of supported copied configuration. Ledger openings require explicit opt-in. This branch contains source, not an installable release.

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
The copied configuration check `/igscrates browse validate <crate>` uses `igs.crates.admin.validate`.

Use `/igscrates browse reload` with `igs.crates.admin.reload` to read the copied configuration again. Invalid input retains the previous catalogue. Reloading replaces the preview snapshot and invalidates old menus.

Run staff commands directly as a connected player. The current contextual action permission takes priority over the admin node. If both are undefined, or LuckPerms is absent, the player and command source need Minecraft permission level 2. An unavailable installed provider, missing user or missing context denies access. Ordinary browsing needs no staff grant. Key administration changes virtual balances only.

For compilation set `LUCKPERMS_API_JAR` to the Maven Central `net.luckperms:api:5.4` JAR. The API is compile-only.

## Inspecting a prize

Click a reward with a custom icon or multiple item stacks to see its **actual contents**. For example, an amethyst icon can represent 16 ender pearls, a music disc and three bread. Each stack has its own slot and quantity. **Back** returns to the same reward page or milestone. Clicking or shift-clicking never collects a preview.

The supported copied configuration uses vanilla, metadata-free stacks recognized by the target game. A reward can contain 1–27 stacks. Their numbered sections must form a complete set starting at zero, but the menu follows the order they appear in the file. If the keys appear as `2, 0, 1`, stack `2` appears first. Setting `Custom_Preview: true` selects its `PreviewData` icon; false or omitted uses the first prize stack. Bundle and custom-icon shapes are for display only and do not become payable offers. See the [native verification](qa/opening-custody/SOURCE-INDEX.md#custom-icons-and-bundled-prize-contents).

### Viewing configured payments

Choose **View configured payment options** in the reward or milestone screen. Each slot shows one alternative and lists every virtual key that option requires. The browser supports up to nine options with up to four distinct virtual keys each. Disabled options are hidden after validation. Returning from this screen restores the previous view and page. The held planner still requires one configured option containing exactly one virtual key of quantity one.

## Reward selection

A roll first chooses one eligible rarity, then one eligible reward within that rarity. The same weighted buckets power the preview calculation. Adding more rewards to one rarity does not raise the rarity’s overall odds. Equal weights are supported; stable configuration IDs order tied buckets. This preserves relative odds, not a specific seeded sequence from upstream hash-map iteration. The preview describes configured chances, not player-specific chances after permissions or cooldowns.

## Contributor checks

- `bash verify-odds.sh` runs deterministic boundary, distribution, and validation tests with a local JDK 17 or newer.
- `bash build-fabric.sh` compiles the server module with JDK 21 and a pre-provisioned **intermediary-mapped Fabric 1.21.1** compilation classpath. Supply that classpath in `FABRIC_COMPILE_CLASSPATH` (Minecraft server, Loader 0.19.5, matching Fabric API 0.116.18 modules and their compile dependencies) and the original Maven Central SnakeYAML Engine 2.10 JAR in `SNAKEYAML_ENGINE_JAR`. No game binaries or dependency downloads are included.
- `bash verify-prices.sh` uses the same inputs to build the candidate and check copied payment options and held-quote eligibility.

An exact cloud Fabric GameTest is not a signed-in player session. Neither the odds tests nor a successful compilation enables or qualifies live reward delivery.

## License and attribution

IGS native implementation: GPL-3.0-only. See [COPYING](COPYING). Compatibility target: [ExcellentCrates 6.6.1](https://github.com/nulli0n/ExcellentCrates-spigot/tree/d9ba2393a5dc812368379acc907f61a34aabb7bb) by its upstream authors, including its NightCore 2.10.0 integration. This is not an official upstream release. Upstream server/plugin JARs, Minecraft binaries, and Fabric tooling are not distributed here. SnakeYAML Engine is an Apache-2.0 dependency; the build accepts the original Maven JAR (SHA-256 `c99d9fd6…`), adds only a pinned Fabric descriptor (wrapper `07cdaaa5…`), and checks both identities. All original entries are preserved, while the outer module carries [the upstream license and packaging notice](licenses/THIRD-PARTY.txt).

[Opening custody and MariaDB verification source](qa/opening-custody/SOURCE-INDEX.md) lives in a separate test-only directory. For the supported one-virtual-key, plain-item, fixed-window subset, the actual YAML parser now exports the same item/weight terms the browser shows. The lab verifies a persisted planning decision from those terms; it never opens a crate for a signed-in player.

### Identifying a reward and its key

For the supported fixed-window, one-virtual-key offers, a reward slot shows its **reward ID** and the **key ID** it costs. Two prizes can share an item icon and two keys can share a display name; the IDs distinguish them. Looking at or clicking a slot does not select a prize, spend a key or open the crate. Unsupported prices stay visible as configured preview terms without being promoted into this offer type.

The same server module contains the held-offer selector and MariaDB journal. Its server-side entry checks the reviewed catalog and matching key before either random draw. A held decision records the exact crate, key, price and reward together; it is not a claim or proof of delivery. No live database connection or payout route is configured by this module. See the [source and verification index](qa/opening-custody/SOURCE-INDEX.md) for the scoped rehearsal.

### What a stock check means

A held one-virtual-key decision records the intended inventory slot and the exact pre-opening save alongside its price and reward. The read-only stock check uses the native item codec to calculate how that one empty slot would change. It returns a description, never an item or a write permit. If the source is stale, the slot is occupied, other inventory differs, or the item carries unexpected metadata, the check refuses the projection.

This never treats a virtual key as three iron or as a serialized physical key. Seeing the correct four-diamond result in a projection **does not** mean a player has been charged or awarded anything.

### Item-currency planning

ExcellentCrates can charge a named NightCore currency backed by an item stack. The isolated Fabric planner now resolves the crate’s explicit currency ID against a **separate copy of NightCore’s `currencies.yml`**. It does not treat keys, an icon that looks like iron, or a Vault balance as the material price. For one reviewed, namespaced plain-item currency, one sufficiently funded source slot and one empty destination, the planner stores the selected reward and the predicted inventory change. It never spends the item or issues the prize. This is not an in-game opening command. See the [verified boundaries and test entry point](qa/opening-custody/SOURCE-INDEX.md#item-backed-nightcore-currency).

### Save-backed opening rehearsal

The same Fabric module now connects two reviewed source prices to one opening journal: a named virtual key or a plain NightCore item currency. In isolated GameTests a vanilla player save contains the selected, unmodified reward plus a separate attempt tag. The journal checks that save against its backup before recording matching receipts in one MariaDB transaction. An interrupted reservation is never treated as permission to repeat the inventory change.

This is **not** a public opening command or a production database migration. The only game-side writer is in the separate synthetic test harness; live opening stays disabled. See the [reproduction steps and crash boundaries](qa/opening-custody/SOURCE-INDEX.md#source-backed-opening-save-and-receipt).

The Fabric module derives both the native reward and any remaining physical currency from the reviewed offer. For example, an eight-gold stack paying a three-gold fee yields five gold, not iron; an eight-gold fee clears the slot. A virtual-key fee does not touch the physical currency slot. Only the detached calculation is shared with the mod. See [native edit verification](qa/opening-custody/SOURCE-INDEX.md#configured-native-inventory-edits).

A separate [two-purchase verification](qa/opening-custody/SOURCE-INDEX.md#two-paid-purchases-from-one-stock-history) covers a second item-currency opening from the same player save. The second purchase needs its own quote and approval, both receipts from the first, and room within the configured opening cap. Changing the source, realm, or saved inventory stops the chain. The game-side opening command remains disabled.

For consecutive item-currency purchases, [the repeat-opening fixture](qa/opening-custody/SOURCE-INDEX.md#consecutive-item-purchases-and-caps) verifies the complete line of paid saves. For a two-purchase limit, the second sale can proceed immediately; the third waits until a payment leaves the configured time window. An ordinary intervening player save is not treated as a paid save, even if the inventory looks the same.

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


### Restart test for a disposable realm

Use the KeyCheck classpath above. Generate four unique UUIDs for an owner, a pending request, an applied request and an attempt. Keep their order and values unchanged for both runs. With assertions enabled, invoke KeyCheck with `stage` and the four UUIDs, restart the disposable database, then invoke it in a fresh JVM with `recover` and those UUIDs. The fixture supplies a simulated native attempt tag. It verifies that the undelivered order returns to READY, the matching receipt completes only its own order and the original debit remains unchanged.

### Authenticated staging checks

Use two signed-in test players on an isolated online-mode server per loader. Verify explicit denial for the second player and access for the first. Import one retired unit twice and verify one voucher appears. Try the voucher as the wrong player, then redeem as its owner with a second virtual price entry. Verify no debit on insufficient funds, a single debit after replenishment and no second reward after replay. Fill inventory, claim, clear enough space and retry. Reconnect after a saved claim and verify the matching receipt disappears without a second grant. Preserve order IDs and before/after balances. Never use real balances for these tests.
