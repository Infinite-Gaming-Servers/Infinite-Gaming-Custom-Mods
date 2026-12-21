# Crates virtual vote keys and Votifier MariaDB ledger

Source recovery checkpoint, not an installable Minecraft mod, release, or migration. The source-only repository files contain newly reconstructed Java and SQL, not upstream Java, dependencies, binary, customer configuration, or credentials. The separate [V2 gateway integration](gateway/README.md) builds a lab ingress using a pinned upstream runtime.

Behavioral inputs:
- [ExcellentCrates 6.6.1](https://github.com/nulli0n/ExcellentCrates-spigot/commit/d9ba2393a5dc812368379acc907f61a34aabb7bb) for virtual keys; the prior IGS receipt API shaped the extra one-time vote grant.
- [NuVotifier source pin](https://github.com/NuVotifier/NuVotifier/commit/9d69da2dab29950158b19463f96662ae7bce52ab) for the separate V2 ingress, which is verified in isolated lab tests.

The Crates transaction authenticates the configured realm against a dedicated operator-provisioned schema, serializes writes, and commits the exact delivery receipt and virtual key quantity in one InnoDB transaction. Exact retries return `REPLAY`; mismatched player, key or quantity for the same ID returns `DELIVERY_CONFLICT`; the initial credit is `GRANTED`. The vote queue accepts only an already-authenticated, normalized event with independently verified player UUID. It keeps destination immutable per delivery and leases with MariaDB's UTC clock and fresh tokens. The gateway adapter supplies V2 provider authentication through NuVotifier and requires an operator-verified UUID map. Dynamic identity lookup and Minecraft registration remain deliberately absent. An acknowledge must follow a committed Crates `GRANTED` or `REPLAY`, never a conflict. If the result of a commit is uncertain, retain the stable ID; never mint another receipt or pay directly.

For future integration, call `Maria.verifiedTls`, provision separate keyed schemas and least-privilege principals, and keep deployment in single-writer-primary mode. The `DataSource` constructor is a test/integration seam and must not bypass verified TLS. The SQL predicates and JDBC operating checks are not a complete deployment or failover policy. Only reset/copy databases with separate reviewed procedure; no automatic fallback, schema creation, credits for arbitrary commands, or paid item actions.

## Re-run private loopback checks

Use an isolated test checkout, JDK 21 (build targets Java 17), MariaDB 11.8.9's upstream binaries or signed Debian trixie packages extracted under a throwaway root, and Connector/J 3.5.11. The script accepts the extracted tools path, compiler path and exact driver JAR path (pinned SHA-256 enforced); it creates a fresh process, credentials, CA, data files and database on a local TCP port and never uses an existing instance or production credentials.

```sh
MARIADB_TOOLS=/path/to/extracted/debian-toolchain \
  JAVA_HOME=/path/to/jdk-21 \
  MARIADB_CONNECTOR=/path/to/mariadb-java-client-3.5.11.jar \
  FIXTURE_PORT=25526 bash tests/run-live.sh
```

`VERIFICATION.txt` lists the results of this isolated test scope only. No Forge, NeoForge, Fabric, external vote endpoint, game crash, or default branch files were exercised.
