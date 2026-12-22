# Why a second opening is still withheld on Forge and NeoForge

The native **held-offer** APIs on Forge 1.19.2/1.20.1 and NeoForge 1.21.1 cannot safely issue the same player's second opening. This is not a shortage of keys and is not resolved by removing a unique index. **A held quote is not a terminal receipt.**

| Layer | What the checked source does |
|---|---|
| [Virtual planner](../src/dev/igs/recovery/NativeOfferPlanner.java) | Constructs a generation-one draft with no predecessor. The [history reader](../projection/src/dev/igs/recovery/HeldStockReader.java) also looks up generation one and rejects an unrelated owner/attempt/binding. |
| [Typed item fee](../../item-currency/src/dev/igs/crates/preview/ItemCurrencyPlan.java) | Refuses an occupied first generation across price types. Writes a qualified item-price pin and companion terms; these do not encode a mixed settlement or a connected player's save. |
| [MariaDB schema](../../forge119-mixed/sql/mixed-custody.sql) | Enforces unique attempt and owner/generation. The held-plan row itself does **not** require a predecessor or matched terminal receipts. An unqualified caller changing the generation to 2 would be bypassing the actual application preconditions. |
| [Older mixed chain](../../forge119-mixed/tests/dev/igs/recovery/MixedCustodyProof.java) | Its `ordered`/`paired` checks require **exactly** the latest generation + 1, the exact predecessor attempt, equal game/authority receipts, the independent save observation, the original admitted binding, and the next base matching the prior primary save. Window/cap and credit are separately checked. A read-only observation or a detached inventory digest cannot supply those facts. |
| Actual item contract | The newer [stock projection](../projection/src/dev/igs/crates/preview/NativeStockProjection.java) compares against a plain, fully serialized reward. The old [Forge mixed witness](../../forge119-mixed/src/dev/igs/crates/forgewitness/LegacyMixedWitness.java) and [NeoForge mixed witness](../../neo121-mixed/src/dev/igs/crates/neowitness/ModernMixedWitness.java) instead require their `igs_slot_mixed_receipt` in the reward's NBT/component data. A plain configured reward does not satisfy that witness, and a tagged fixture reward does not satisfy the plain projection. In addition, an `ITEM_CURRENCY_V1` plan is not the older fixed three-iron `ITEM_COST` pin. |

## Detached plain-save parent inspection

The [SELECT-only reader](src/dev/igs/crates/preview/PaidParentInspector.java) now recognizes the separate plain-reward contract from the [Fabric repeat-opening checkpoint](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/commit/d938bff56eecfbe020f1ee06cb3781147aa9036d). It does **not** use a tagged fixture item. It verifies a copied before/after save, a separately reread current save, the exact price and reward, and a root player tag of the form `igs.copied_open.<binding>`. The plain reward, debit and companion slots must match their native projection, every unrelated root tag must be preserved, and the current raw compressed save must still be the prior opening's exact output. Duplicate player tags are refused.

In one read-only database transaction it matches the reviewed item terms, generation-one plan, saved hold, independent native observation, both exact receipts, current scope and elapsed cooldown on **both** receipt timestamps. It refuses an existing child, conflicting attempt or legacy route. Its strongest result is `MATCHED_AT_READ_ONLY`: a historical observation, **not** a durable current-player witness, another quote, a reservation, a debit, permission to open, or permission to retry a delivery. No write or game hook was added. The [schema](sql/opening-save.sql) is the verbatim GPL-covered Fabric qualification schema at the linked commit; do not apply this test schema to an installation.

**Exercised target:** NeoForge 21.1.250, Minecraft 1.21.1, with an actual native registry, stock NBT codecs and fixture save files, and MariaDB 11.8.9 with verified TLS (unmodified Connector/J 3.5.11). The sole item price was three of eight plain iron ingots; the projected reward was four plain diamonds. The fixture DB administrator seeded the independent observation and receipt rows from the detached files. To test cooldown asymmetry, the game receipt was inserted with an old timestamp, the mirror on the real DB clock; neither row was later changed. This did **not** run a game server, authenticate a player, write a real inventory, or open a second crate. The original live native save/receipt acquisition and settlement gap remains. Forge runtime verification of this new reader is **not** claimed.

After building the existing native browser and held planner, set the SDK variables from the [native-browser](../../../native-browser/README.md) and [planner](../README.md) instructions (`IGS_PREVIEW_NEO`, `IGS_PREVIEW_JDK`, `IGS_PREVIEW_YAML_NEO`, `OFFER_MARIA`, `OFFER_CONNECTOR`). From `ExcellentCrates/`:

```sh
OUTSIDE_NET_NS="$(readlink /proc/self/ns/net)" unshare -Urn \
  bash native-custody/offer-planner/continuity/run-neo.sh
```

The command compiles the scoped reader and QA code into **separate** temporary JARs. The 19 native/SQL assertions cover plain reward encoding, held-only and observed-only states, missing mirror, full cooldown, exact raw-save match, altered/repeated tags, stale owner or source, namespace-appropriate full item components, SELECT-only permissions and no successor row. These complement the 21 SQL-only boundary checks below.

## Required implementation

1. First qualify a non-Fabric save witness for **actual plain configured rewards**. Keep the settled identity separate from the reward stack, but prove it was committed in the same authoritative native player save as the inventory change. A separate sidecar write, detached forecast, held plan, inventory digest, or an old tagged fixture is not enough.
2. Bind that save and the exact price domain to realm, epoch, owner, lease, predecessor attempt/binding, next generation, both relevant slots, prior and resulting primary-save bytes, and immutable reward terms. Give the quote writer no right to manufacture admissions, observations or receipts. Do not reinterpret old pin formats or alter existing receipts.
3. Only then, under one transactional scope lock, verify the latest exact terminal pair; check the current balance/price, time/limits and fresh stock before appending the next held attempt. Equality with an old unfinished request may retain its result; a different request cannot redraw from it. A lost or mismatched save, competing successor, stale predecessor, ambiguous recovery or missing receipt must keep the opening on hold. Do not use a raw `MAX(generation)+1` allocator as a substitute. Reconcile reservation accounting with the actual authoritative key debit rather than counting completed historical reservations against an already reduced balance.
4. Validate two consecutive openings **on the same player and world** on each loader: stock persisted/reloaded after both; exact balances, no double grants, immutable prior receipts; restart/kill around every save/commit; no second result for a competing attempt. This checkpoint is not evidence that any of those live behaviors already work.

## Reproduce the database boundary

From `ExcellentCrates/` on a disposable Linux host that supports unprivileged user/network namespaces, set `MARIA_KIT` to an independently obtained extracted Debian MariaDB 11.8.9 toolkit root (same daemon pin as the existing offer runner):

```sh
OUTSIDE_NET_NS="$(readlink /proc/self/ns/net)" unshare -Urn \
  python3 native-custody/offer-planner/continuity/verify.py --kit "$MARIA_KIT"
```

The standard-library runner verifies the exact five checked-in SQL inputs and daemon. It creates a new temp datadir and temporary random identities, and connects only by verified TLS inside a fresh namespace with no external interface. There are no remote endpoint or existing-server options. The fixture writer has SELECT and only the two held-table INSERT grants; the admin is confined to the disposable database process. It does not start any game or submit any real record.

**21 live SQL assertions passed** on MariaDB 11.8.9/InnoDB: first-generation collision across virtual/item price types; distinct-owner behavior; typed terms with exact composite identity; no plan rewrite/deletion or forged authority/receipts; and rollback preserving the old virtual plan's exact fields. A deliberately invalid generation jump was visible **inside a transaction only**, showing why the SQL constraint alone cannot prove continuity; it was rolled back. Final fixture state: two original plans, one item-terms row, unchanged virtual balance of two, and zero intents, admissions, native observations, vote receipts, slot reservations, or terminal receipts. These tests use synthetic SQL field values, not valid native/application receipts. No successful repeat opening, player login, payment or reward delivery is claimed.

IGS verification code and documentation: GPL-3.0-only, [COPYING](../COPYING).
