# Why a second opening is still withheld on Forge and NeoForge

The native **held-offer** APIs on Forge 1.19.2/1.20.1 and NeoForge 1.21.1 cannot safely issue the same player's second opening. This is not a shortage of keys and is not resolved by removing a unique index. **A held quote is not a terminal receipt.**

| Layer | What the checked source does |
|---|---|
| [Virtual planner](../src/dev/igs/recovery/NativeOfferPlanner.java) | Constructs a generation-one draft with no predecessor. The [history reader](../projection/src/dev/igs/recovery/HeldStockReader.java) also looks up generation one and rejects an unrelated owner/attempt/binding. |
| [Typed item fee](../../item-currency/src/dev/igs/crates/preview/ItemCurrencyPlan.java) | Refuses an occupied first generation across price types. Writes a qualified item-price pin and companion terms; these do not encode a mixed settlement or a connected player's save. |
| [MariaDB schema](../../forge119-mixed/sql/mixed-custody.sql) | Enforces unique attempt and owner/generation. The held-plan row itself does **not** require a predecessor or matched terminal receipts. An unqualified caller changing the generation to 2 would be bypassing the actual application preconditions. |
| [Older mixed chain](../../forge119-mixed/tests/dev/igs/recovery/MixedCustodyProof.java) | Its `ordered`/`paired` checks require **exactly** the latest generation + 1, the exact predecessor attempt, equal game/authority receipts, the independent save observation, the original admitted binding, and the next base matching the prior primary save. Window/cap and credit are separately checked. A read-only observation or a detached inventory digest cannot supply those facts. |
| Actual item contract | The newer [stock projection](../projection/src/dev/igs/crates/preview/NativeStockProjection.java) compares against a plain, fully serialized reward. The old [Forge mixed witness](../../forge119-mixed/src/dev/igs/crates/forgewitness/LegacyMixedWitness.java) and [NeoForge mixed witness](../../neo121-mixed/src/dev/igs/crates/neowitness/ModernMixedWitness.java) instead require their `igs_slot_mixed_receipt` in the reward's NBT/component data. A plain configured reward does not satisfy that witness, and a tagged fixture reward does not satisfy the plain projection. In addition, an `ITEM_CURRENCY_V1` plan is not the older fixed three-iron `ITEM_COST` pin. |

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
