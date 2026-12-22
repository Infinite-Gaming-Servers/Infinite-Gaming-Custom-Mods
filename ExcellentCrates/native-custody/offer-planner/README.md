# Native catalogue → held MariaDB offer

This is a **planning-only** backend and native reader. It is not an opening, a payment, a reservation, an entitlement, a live server deployment, or a production release. The browser loads no JDBC driver and invokes no backend. The backend has no command, game event, inventory hook, or login mechanism.

## What the public APIs do

1. The native server module exposes `dev.igs.crates.preview.NativeOfferSource.read(copiedDirectory, crateId)` on Forge and the same method with a registry provider on NeoForge. It reads the same deliberately staged copy and validates against the same native item/registry representation used by the GUI. The shared immutable `ConfiguredOffer.Basis` carries the key, cap, period, configured shares, actual sorted item quantities and economic identity. This is data, **not** authority.
2. `dev.igs.recovery.NativeOfferPlanner.verifiedLocal(port, "offer_writer", password, caFile)` creates a stand-alone qualification client for verified TLS on localhost and the existing review schemas. It accepts no other account, JDBC options, plaintext alternate or backend. A host that is not the generated fixture is not an approved target for these instructions. Use `planFirst(basis, request, draw)` outside the game thread; never pass a real player record. It supports **only** the existing first-generation virtual lane for crate `gold`, key `normal`. A new request can store only a weighted-plan row after sufficient credit, independently reviewed catalogue, enrolled owner and active realm/epoch. Other crates or keys are refused before existing plans can be looked up.
3. The database writer role for this qualification has **SELECT** on the two test schemas, **INSERT** on `weighted_plan` only, and no grant/receipt authority. Returning a `Held` result cannot debit a key, mutate an inventory, reserve a slot, admit an opening or complete a vote. A matching held result contains the chosen reward and amount. Replaying a draft with different economics returns `HELD_OTHER_REVIEW` with **no terms**; it does not resize the old reward or reroll. A different immutable request scope is refused. An operator must not turn either result directly into a delivery permit.

The shared library uses the existing protected-domain MariaDB engine's `plan` operation and existing schema; it creates no competing database format. The package-private engine still contains the earlier qualification code but those other methods are not exposed by this bridge, and the database identity lacks the corresponding write privileges.

## Supported intersection

One active option containing exactly one virtual key of quantity one. A positive bounded fixed opening cap and period, no enabled milestones, no dynamic eligibility or commands; up to 128 supported rewards and 32 used tiers. Actual plain items must be gold ingots, diamonds or emeralds, exactly one configured stack apiece. Richer valid catalogue entries (multiple costs, compound costs, bundles, or a different custom display stack) may still be browsed but cannot silently become payable single-item offers.

The v1 identity has the same typed economic terms as the [Fabric projection](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/blob/44603132cf1eafc95e00563e885ed547fe06b8a5/ExcellentCrates/Fabric/1.21.1/src/main/java/dev/igs/crates/preview/ConfiguredOffer.java). An independent run of that reference produced the same canonical identity and 25% / 25% / 50% configured chances as the three exact non-Fabric native readers, even though its YAML order and display labels differed. The [reference program](comparison/FabricOfferOracle.java) compiles against that Fabric snapshot; it is not part of any module or library. It checks the type-level projection without a live Fabric server.

## Contributor verification

**Only disposable synthetic fixtures. Never run these scripts against an existing installation or database. No binaries are distributed.**

- Follow the [native-browser SDK instructions](../../native-browser/README.md) and build Forge 1.19.2, Forge 1.20.1, and NeoForge 1.21.1. Keep the sibling shared catalogue source; obtain the pinned SDKs separately.
- Set `PLANNER_JDK` to JDK 21 and `PLANNER_API_JAR` to the newly built Forge 1.19.2 browser JAR. Run `bash build-planner.sh`. It compiles two independent Java 17-target library copies and compares them byte-for-byte. Backend output references the native API and uses the separately supplied unmodified MariaDB driver; it does not embed Minecraft, the driver, vendor data or test classes.
- Set `OFFER_MARIA` to the pinned MariaDB 11.8.9 extracted tools root, `OFFER_CONNECTOR` to Connector/J 3.5.11, and the exact per-loader SDK environment variables in the browser README. From this directory, run `OUTSIDE_NET_NS="$(readlink /proc/self/ns/net)" unshare -Urn bash run-mariadb.sh forge119` and repeat with `forge120` and `neo`. Every run creates its own local-only certificates, random credentials/port, schemas and catalogues in fresh temporary storage; it restarts **only** its own synthetic database and checks process ownership first. The native adapters use official reobfuscated SRG Java 17 for Forge and official Java 21 for NeoForge. No server EULA is accepted or game client used.
- The per-loader evidence lists **10 detached catalogue checks** (OA01–OA10) and **18 database assertions** (QP01–QP18). These are the same cases repeated on three loader targets, not 84 unique cases. Credit, enrolled identity, protected review, active epoch, concurrency, wrong request scope, TLS refusal and an abrupt database/JVM restart are separately tested. A final independent query checks three plans, three unchanged credits, and **zero** intents, reservations, receipts, or votes. None is a real player opening.
- The local reference backend library SHA-256 is `f373a1332bbda1aad921a4f0cb971701eb441b6a50efe5374860a82c402bdcb1`. That hash identifies a development build only.

## Held offer → stock inventory projection

The [projection companion](projection/README.md) reads an already-held plan and a supplied stock-format inventory image on the three non-Fabric targets. It returns the **digest** of a detached forecast or a refusal; it does not open a crate, alter player data, or return a stack to deliver. Nothing in the in-game browser calls this companion.

## Item-backed currency

For the separate ExcellentCrates `currency` / NightCore `Items` fee, see [held native item-currency planning](../item-currency/README.md). That path binds actual stock and a typed price; a virtual key is neither a substitute nor a prerequisite.

## Physical keys

The [physical-key source survey](../physical-key-review/README.md) distinguishes an upstream named key price from a stock carrier and from independent native issuance. None of its findings can fund this held planner.

## Credits and license

Native compatibility code and fixtures: Infinite Gaming Servers, GPL-3.0-only ([COPYING](COPYING)). ExcellentCrates 6.6.1 by NightExpress ([upstream](https://github.com/nulli0n/ExcellentCrates-spigot/tree/d9ba2393a5dc812368379acc907f61a34aabb7bb)). The shared weighted-policy dependency is the [pinned Fabric-side IGS source](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/blob/44603132cf1eafc95e00563e885ed547fe06b8a5/ExcellentCrates/Fabric/1.21.1/qa/opening-custody/src/dev/igs/recovery/WeightedPolicy.java), Git blob `65b0fa72076c2cfc5cd72834b190ab2d62a67527`. The existing MariaDB and custody sources referenced in the build remain under their original terms. MariaDB Connector/J 3.5.11 (LGPL-2.1-or-later), SnakeYAML Engine 2.10 (Apache-2.0), Minecraft, Forge/NeoForge, Java and upstream plugin binaries are not redistributed.
