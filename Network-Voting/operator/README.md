# Linux operator kit

This kit stages an exact development build without activating it. It runs foreground checks under **separate, non-root** roles. It does not install a system service, create accounts, issue credentials, enroll players, apply schema migrations or publish any JARs. It is not a production release.

## Prepare an inactive stage

Use the same source revision for the [16 artifact checksums](../gateway/ARTIFACTS.sha256), gateway, dependencies, native claimant builds and this kit. The source artifact directory must contain the exact relative paths from the manifest; supply regular, single-link files in a trusted, non-writable-by-others tree. Use a canonical absolute path for each argument. First dry-run:

```bash
python3 -I operator/kit.py stage "$ARTIFACTS" "$NEW_STAGE"
```

To copy those verified artifacts and the launcher into a **new, unoccupied** destination, add `--stage-inactive`. Nothing is enabled. A failed, partial destination is not runnable; inspect it and choose a fresh path. Never replace a running stage. Make the final stage and real JDK path root-managed or mount them read-only for each service. Do not give runtime identities ownership of a writable release tree.

## Database and credential boundaries

1. Verify [both schema migrations](../gateway/SCHEMA-UPGRADE.md) before considering startup. The ledger and every configured realm are separate.
2. Use four dedicated MariaDB roles: `gateway` (ingress only), `bridge` (vote leases and holds), `realm` (one realm's key/receipt/fence writes) and `health` (scope + aggregate hold reasons). For DBA review, `python3 operator/grants.py ROLE SCHEMA USER PRIVATE_IPV4` **prints**, but never executes, narrow grants, REQUIRE SSL and SHOW GRANTS for an already-created account. It neither creates accounts nor removes inherited permissions; check existing rights separately. Use different accounts and credentials for every role and realm. The ingress account gets REFERENCES on the hold table for schema inspection, not permission to read or write hold rows.
3. Provision separate gateway, bridge and health OS identities or equivalent isolated services. Give each only its own credential directory (0700, files 0400/0600); keep the other roles' directories inaccessible. The bridge role handles its SQL roles and store passwords and must remain trusted. Restrict administrative access separately; this kit is not an isolation mechanism by itself.
4. Use the actual canonical credential-directory path in all file references. Store every file referenced by a role directly in that role's credential directory. Use single-line ASCII properties; duplicate/unknown keys, unsafe path components, public bind addresses and unsupported key IDs are rejected. No credentials or configurations are supplied.

| Role | Protected inputs |
| --- | --- |
| Gateway | `gateway.properties` with explicit `bind.host/port`, `reward.key/amount`, `database.endpoint/user/password/ca/network`, provider tokens and independently verified canonical player mappings. Use the literal Crates key ID. |
| Bridge | `bridge.properties` with `bind.host/port`, `votes.endpoint/user/password/ca/network`, `tls.keystore/truststore` and per-realm `certificate/endpoint/user/password/ca`; separate protected `keystore.password` and `truststore.password` files, enrolled certificates, trusted CA and stores. |
| Health | `health.properties` with `health.scope=votes`, `scope.expected` and `database.endpoint/user/password/ca`. This role has no player mappings, bridge certificates, realm passwords or access to key balances. |

The restricted operator profile accepts local/private IPv4 bind addresses, and `localhost` or private IPv4 database endpoints; the database TLS certificate must match the chosen endpoint. Sign-in and the server's canonical roster remain separate from votes, mappings and receipts. Do not manufacture actor identities to exercise this kit.

## Check, start and stop

Use the **staged** launcher with its exact absolute `--release` directory, the resolved `--java` executable, and the directory for the current identity. For example, as the bridge service identity:

```bash
python3 -I "$STAGE/kit.py" run bridge-check --release "$STAGE" --java "$JAVA" --credentials "$BRIDGE_CREDS"
```

This checks its ledger, every enrolled realm, current SQL grants and TLS inputs, without opening a listener. After independently authorized staging, start the bridge first: select `run bridge` and add `--reviewed-staging`. Once ready, start `run gateway` in its own process and identity using its credential path and the same explicit staging switch. These are foreground processes. Deliver SIGTERM to the individual JVM for a graceful stop; they are not coupled.

As the health identity, select `run health` with its own credential path, without the staging switch. It reports only the three [hold counts](../gateway/KEY-HOLDS.md). Exit 0 means zero recorded holds; 3 means review the counts; 2 means unknown or invalid configuration. An unreachable database is not a healthy zero. No secret appears in health's command line or environment; its SQL password is passed to the checker on stdin. The bridge JVM receives its two keystore passwords through its role-local environment by design.

## Qualification boundary

The cloud fixture used the actual staged gateway and bridge concurrently and exercised independent SIGTERM and restart against the updated TLS MariaDB schema, with the current grant plans. Bubblewrap gave each role its own PID, mount and user namespace, non-root namespace UID, no capabilities and a private read-only credential mount. This demonstrates process isolation within **one** disposable host; it does not demonstrate different physical hosts, separately provisioned host users, systemd installation, production PKI, authenticated player delivery or production throughput.
