# Rebuilt source checkpoints

These are reconstructed components, not recovered binaries, complete ports, or releases.

| Component | Source and proof | Checks | Scope not tested |
| --- | --- | ---: | --- |
| Infinite Prism | [Lookup patch and instructions](infinite-prism/CHECKPOINT.md) | 22 | Loader build/gameplay, audit IDs, pagination, MariaDB lookup, and item rollback |
| Trailhome | [Atomic transfer patch](trailhome/README.md) | 20 | Loader, proxy, and inbound arrival integration |
| Skillwork | [MariaDB XP store](skillwork/README.md) | 22 | Native game events, daemon restart, and physical perks |
| Crates and Votifier | [Virtual-key receipt and vote ledger](vote-crates/README.md) | 28 | Native loaders, vote receiver, and paid crate openings |

The SQL checks used isolated MariaDB 11.8.9 over verified TLS. The combined Crates/Votifier test includes a database stop after key credit but before acknowledgment, with no second credit on recovery. No credentials, dependency JARs, or installable packages are included. Do not install these checkpoints in a live server.
