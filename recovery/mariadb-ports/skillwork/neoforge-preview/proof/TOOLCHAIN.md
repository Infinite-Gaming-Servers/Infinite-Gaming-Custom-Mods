# Preview verification environment

- Recovery source: IGS recovery/mariadb-ports commit 05d141db333026778c8c9ede1dfb081f3acd6d12, original Skillwork XpStore.java checkpoint.
- JDK: Eclipse Temurin 21.0.13.1+2, official package SHA-256 bb8a93f9ae6e7a693b2b721e85dbeff26ae1a77447985a8d7afcdd9c7cf6222e.
- Gradle: official 9.2.1 binary distribution, hash verified against its official SHA-256.
- NeoForge: 21.1.250 / Minecraft 1.21.1, official ModDevGradle 2.0.147 mapping pipeline.
- SQL-only test: signed Debian MariaDB 11.8.9, dedicated temporary realm, official MariaDB Connector/J 3.5.11 over hostname-and-CA verified TLS. Proof covers the exact Java SQL API, not a dedicated Minecraft session.
- Worker test: deterministic ledger double checks writer ordering, queue pressure, off-thread access and no reward visibility before acknowledgment; it is not a Minecraft gameplay claim.
