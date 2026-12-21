# Trailhome MariaDB pending-transfer checkpoint

This source patch is not an installable build. It applies to the Apache-2.0
[HuskHomes upstream source](https://github.com/WiIIiam278/HuskHomes/tree/e214eb17c6c45ea1388e62ce09eab447f876e328)
at commit `e214eb17c6c45ea1388e62ce09eab447f876e328`. The pinned GitHub source
archive used for this checkpoint had SHA-256
`cca3bf6a82baf1ec8f12fc125dd47ff30608bdd6022f5da803885cad4c8f1d6b`.
Upstream copyright and license terms are unchanged.

On MariaDB, pending transfer replacement now locks the registered owner row,
checks the InnoDB schema and position foreign keys, inserts the destination,
swaps the pending reference, and collects the prior unreferenced position in
one transaction. A failed insertion or swap leaves the original intent and
no orphan. Dispatch of an outgoing transfer waits for a confirmed commit. If
the commit outcome is unknown, the caller does not dispatch or replay it
automatically. Existing non-MariaDB behavior is unchanged.

The storage seam supports an exact expected-destination fence; this checkpoint
does not connect that fence to inbound player or Velocity arrival handling.
It assumes the stock schema and coordinated upgraded writers. It does not
prove mixed-version operation, application grants, proxy recovery, or any
loader packaging/boot. An external independent writer using the old algorithm
is not covered.

## Reproduce the bounded checks

Apply `trailhome-mariadb-atomic.patch` in a clean upstream checkout with
`git apply --check` before applying. Compile the patched
`common/src/main/java/net/william278/huskhomes/database/MariaPendingTransfers.java`
and `MariaPendingTransfersChecks.java` with Java 17-compatible tooling.
Run the check class with MariaDB Connector/J 3.5.11 and pass the *pinned stock*
`common/src/main/resources/database/mysql_schema.sql` as its only argument.
Use an empty throwaway database named `trailhome_qa_<suffix>` and an isolated
loopback MariaDB daemon. The fixture provisions tables and triggers; never
point it at a real database. Supply `TRAILHOME_QA_JDBC` with a localhost
JDBC URL using `sslMode=verify-full` and a fixture CA plus synthetic
`TRAILHOME_QA_USER` / `TRAILHOME_QA_PASSWORD` environment values.

The included run used a Debian-signed MariaDB 11.8.9 daemon, verified TLS and
Connector/J 3.5.11. ECJ 3.40.0 emitted Java 17 bytecode; the runner used Java
21. The source-level SQL fixture passed 20 named assertions, including real
server-side statement rejection, actual locking, and simulated loss of the
acknowledgment after a real commit. The patched HuskHomes integration was
not built or run; the fixture exercised the actual transaction helper.
