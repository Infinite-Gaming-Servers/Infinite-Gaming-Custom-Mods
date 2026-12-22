# Fabric activity isolation fixture

[ActivityIntegrationGameTest.java](gametest/ActivityIntegrationGameTest.java) is a standalone test fixture, **not** an entry point in the shipping mod. Package it separately with [its Fabric metadata](gametest/activity-fixture.fabric.mod.json) renamed to `fabric.mod.json`. It uses the native Fabric GameTest API and official 1.21.1 mappings. No real player or production database is involved; provision a disposable MariaDB test instance and a disposable world. The game fixture itself uses actual vanilla scheduling and the networking guard only allows loopback.

Configure the eight isolated MariaDB roles described in [activity metadata](../docs/ACTIVITY-METADATA.md) and [natural observations](../docs/NATURAL-AUDIT.md). Supply the tested mod's exact SHA-256 as `prism.expectedJarSha256`. In the first run, all eight features have both a valid file and verified-TLS mode; in the second run supply only file paths for the four player activities and set `prism.qa.negative=filesonly`. Keep the four natural features enabled with verified TLS in both runs. The eight observers and their callbacks are compiled and remapped together; all prior classes in the held base are preserved.

A genuine native placement of an oak sign, opening-state change of a trapdoor, construction of a chest and barrel, and directly changing source water did not create an actor audit row in either run. Genuine natural wheat growth, snowfall, freezing and melting still produced their expected observations. Each run checks all four optional activity lifecycles, the four direct controls, and four independent actor-writer outcomes. Independent SQL verifies all four actor tables remained empty. This is a negative-isolation test without logins. It does not establish a successful player-driven event, full upstream parity, or production readiness for any loader.

## Native helper actions and player attribution

[ActorBoundaryTest](gametest/actor-boundary/qa/prism/ActorBoundaryTest.java) is
an independent **negative** GameTest. Compile it in the official 1.21.1
mappings and remap it as a standalone test mod with its
[own metadata](gametest/actor-boundary/fabric.mod.json). Do not package it in
the production mod. Enable the four activity observers against a disposable
TLS MariaDB fixture with their documented opt-in settings. Keep normal server
authentication enabled; this fixture needs no account or network connection.

The fourteen assertions exercise direct front/back sign changes, attempted
chest/barrel uses, opening and closing an oak door and trapdoor, and native
water pickup and placement. The supported survival test actor is not an online
player. Both runs must open **no authenticated menu**, acknowledge **zero**
actor events and report **zero** storage gaps. Neither sign text nor container
contents are included in test output. Inspect all four event tables outside the
game and repeat after restarting MariaDB. A separately stored, non-event
sentinel should survive that restart, while the four event counts remain zero.

This does not qualify player attribution or exactly-once positive delivery.
On this pinned server GameTest API, direct block and item methods are not the
authenticated packet path the mod observes. To qualify a positive event,
separately use a normal consenting test client on a staging server, verify the
expected metadata for exactly one event per action, and confirm it after restart.
A direct observer call or manually inserted audit row is not equivalent.
