# Voting to Crates: virtual key compatibility

A listing vote requests a positive quantity of one virtual key. Its exact ID must be supported by the native Crates catalogue **and** registered in the intended realm's MariaDB key catalogue. The gateway records a durable vote; the bridge credits that realm once per delivery ID. Neither a vote receipt nor a preview is authorization to open a crate. The Crates development builds exercised here have read-only browsing and keep player openings disabled.

The direct four-loader key grammar was measured against the catalogue methods in these source revisions:

- [Fabric 1.21.1](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/tree/b55f8165beedeb55ad8ddce754fdb7908d9511f7/ExcellentCrates/Fabric/1.21.1)
- [Forge 1.19.2, Forge 1.20.1 and NeoForge 1.21.1](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/tree/f51b649ea1826d16f6b55b198410ea336c283ba3/ExcellentCrates/native-browser)

## Reproduce offline

First build the gateway using the [module instructions](../README.md). From the Network-Voting directory:

1. Set `JAVA_HOME` to JDK 21. With Python 3.11 or later, run `bash tests/test-crate-key-contract.sh <forge119.jar> <forge120.jar> <neoforge1211.jar> <fabric1211.jar>`. Supply trusted Crates builds; the script invokes their catalogue code. It checks the loader and Minecraft pins, extracts each package's own YAML dependency into a temp directory and asks the real parser about 18 boundary cases. No game, account, database or listener is started.
2. To exercise the gateway configuration itself, compile `tests/GatewayRewardConfigCheck.java` into a temporary classes directory. Run `GatewayRewardConfigCheck` with that directory, `gateway/work/gateway/build/gateway.jar`, `gateway/work/gateway/build/nuvotifier-core.jar` and the ten pinned vendor JARs on the classpath. It checks the real startup path using intentionally incomplete configuration. No credentials are needed and nothing binds.
3. For the legacy transaction checks, supply the exact MariaDB 11.8.9 Linux x86-64 development tools in `MARIADB_TOOLS` (directory containing `usr/`) and the unchanged Connector/J 3.5.11 JAR in `MARIADB_CONNECTOR`. With unprivileged user and network namespaces, OpenSSL and Python 3 available, run `bash tests/test-legacy-keys.sh`. The script boots its own disposable, loopback-only TLS database with separate writer roles and checks 14 outcomes, including no credit or ACK for an unsupported unissued key, ACK without double-credit for an exact historical receipt, and no implicit alias, registration or owner/quantity substitution. It cannot be pointed at a running server or an existing database.

These are compatibility and transactional checks, not a signed-in session, reward-inventory test, or multi-host qualification. No binaries are published here.

### Hold diagnostics and recovery

Set `CHECK_KEY_HOLDS=1` when running `bash tests/test-legacy-keys.sh` to exercise the separate historical-hold suite. It applies both table upgrades in a disposable fixture, runs the actual operator command with column-only SELECT, and restarts the MariaDB daemon and Java process on the same fixture data. Cases include a key re-added after refusal, interruption between realm and ledger transactions, delayed writers, stale tokens, receipt conflict, continuing valid votes, and loss of health-report access. Normal authenticated game entry points are unchanged; this suite does not log in as a player.

### Upgrade and listener gates

Set `CHECK_SCHEMA_UPGRADE=1`, `VOTE_VENDOR` (the same pinned Maven dependency directory as the gateway build), and `VOTE_MARIADB_DUMP` (the pinned MariaDB dump executable) when running `bash tests/test-legacy-keys.sh`. This suite uses the exact checked-in DDL from [the prior source checkpoint](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/tree/96dca6cd1775f26b2a02d4ef9c3c34c9a061c035/Network-Voting/gateway/work/sql). It creates synthetic, populated source schemas, dumps and restores them to separate copies, checks data preservation on upgrade and rerun, and starts both actual listeners on loopback only. Generated credentials, database dumps and server certificates stay in the temporary fixture. It does not log in to Minecraft or contact a listing provider.

### Isolated operator processes

For the distinct service-level suite set `CHECK_OPERATOR_KIT=1` and `VOTE_ARTIFACTS` to a prepared directory containing every artifact in the current manifest, then run `bash tests/test-legacy-keys.sh`. In addition to the TLS MariaDB harness prerequisites above, use Linux with Bubblewrap, per-role nested user/PID/mount namespaces, OpenSSL, a JDK 21 with keytool, and its Debian-style JDK configuration directory. The suite applies both additive migrations, creates temporary role-specific SQL credentials using the operator grant plans, runs the actual staged bridge and gateway at once, and supervises each JVM from inside its own role namespace. No service is installed and no player or voting site signs in.

## Cross-role realm coverage

From `Network-Voting`, run `python3 -I tests/test-operator-routes.py` as a non-root Linux user. Seventeen named CLI cases exercise the operator launcher's two route commands directly from source: destination coverage/deduplication, extra realms, sorted missing-realm diagnostics, network and schema mismatches, separate role directories, refreshed snapshots, bounded private views, maximum 128-realm topology and the explicit DB-host boundary. Fixtures are generated in a private temporary directory. No services, external endpoints, players, production credentials or game SDKs are used. These cases test configuration consistency, not live delivery.

### Signed votes through each native client

Build the gateway and all four candidates. Supply VOTE_VENDOR alongside the test-legacy-keys.sh prerequisites and run `CHECK_LOOPBACK=1 bash tests/test-legacy-keys.sh` on Linux. This mode creates a disposable client certificate, enrolls it in the real bridge and starts the V2 gateway on loopback. It sends the same signed provider vote on two connections, checks a different UUID receives nothing, requests delivery twice and verifies one exact balance change. Each JVM checks that BackendClient was loaded from the requested claimant JAR. The fixture uses generated UUIDs and exercises the transport without a signed-in game client.
