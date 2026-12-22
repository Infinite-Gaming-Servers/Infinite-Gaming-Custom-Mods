# Upgrade the voting hold schema

For the direct MariaDB topology there is **one vote ledger** and **one key schema per configured realm**. Upgrading the ledger alone is not sufficient. The bridge validates all configured realms; the ingress gateway deliberately has no realm credentials.

This is a development checkpoint, qualified on MariaDB 11.8.9 and the published [previous schema](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/tree/96dca6cd1775f26b2a02d4ef9c3c34c9a061c035/Network-Voting/gateway/work/sql). It has only been tested on synthetic data. It is not permission to migrate a live installation.

## Choose the right path

- **New, dedicated empty schemas:** use the complete `work/sql/install-votes.sql` and `work/sql/install-keys.sql` from this revision. Provision the intended network and realm sentinels. Run the checks below; do not also run a raw upgrade.
- **Existing previous schema:** the operator tool only adds its missing hold or refusal table. It will not overwrite a same-named table or change balances, votes, receipts or existing holds.
- **Unexpected schema, wrong scope or error:** stop. Do not drop the table, run the fresh installer over existing data, ignore failed checks, or mark anything delivered. Inspect a copy; an unqualified MariaDB schema rendering may also fail closed.

## Operator sequence

1. Disable new voting traffic and stop **all** old ingress, bridge and realm-side grant writers. Take backups of **every** participating schema and verify restoration on separate copies, including unrelated tables. Keep them together as a recovery set. DBs on different endpoints cannot be upgraded in a single transaction. Never deploy old writers against the new schema.
2. Use the new gateway JAR and unchanged MariaDB JDBC JAR. Set `VOTE_SCHEMA_ENDPOINT` to the explicit host, port and schema; set `VOTE_SCHEMA_USER` and `VOTE_SCHEMA_CA` for a verified TLS connection. A protected UTF-8 credential line goes on stdin. Use separate scoped accounts for metadata inspection and DBA application; only the latter needs CREATE on that schema. They must be able to see the complete managed table definitions and read the scope sentinel.
3. **Check first**: run once for the ledger and once for each realm, changing the endpoint, credentials, kind and expected scope. Use a ledger scope for `ledger` and that realm's exact scope for `realm`.

   ```bash
   java -cp "$GATEWAY_JAR:$JDBC_JAR" dev.igs.recovery.SchemaUpgradeMain check "$KIND" "$SCOPE" < "$SCHEMA_PASSWORD_FILE"
   ```

   Exit **0 / CURRENT** means the checked schema already matches. Exit **3 / PRIOR** means the previous known schema was recognized and its additive table is absent. Exit **2 / REFUSED** means no readiness claim: investigate before proceeding. The tool verifies normalized `SHOW CREATE TABLE` output for all managed tables, scope, active FK/check enforcement and InnoDB; it does not scan player data, certify triggers, verify backups or confirm that all external writers have been stopped. The table-wide default charset/collation suffix is ignored; explicit column definitions, indexes, constraints and FK targets are not.
4. After independently verifying the backups and maintenance window, use the operator-only command on each **PRIOR** schema:

   ```bash
   java -cp "$GATEWAY_JAR:$JDBC_JAR" dev.igs.recovery.SchemaUpgradeMain apply "$KIND" "$SCOPE" --writers-stopped-backups-verified < "$SCHEMA_PASSWORD_FILE"
   ```

   This takes a per-schema MariaDB named lock, rechecks the previous shape and scope, executes only the bundled single CREATE TABLE, then verifies the new shape. MariaDB DDL autocommits. If interrupted, run **check**, not a blind restore or repeat of raw SQL. An exact completed schema returns CURRENT without rewriting any rows; a malformed partial table is refused. Restart readiness requires a verified CURRENT result for **every** store.
5. Grant the isolated runtime roles described in [key holds](KEY-HOLDS.md). The ingress role needs only metadata visibility of the new table (table-level `REFERENCES` on the ledger's `vote_key_hold`), not SELECT of hold rows, write access or any realm privileges. The bridge additionally checks its new ledger/realm INSERT grants with empty INSERT-SELECT statements. No data rows are made by this check. Do not grant DDL to runtime services.
6. As the **bridge** identity, with its normal private config and key/trust-store credentials, validate all configured realms before opening either service:

   ```bash
   java -cp "$GATEWAY_JAR:$JDBC_JAR" dev.igs.recovery.bridge.BridgeMain --check-config "$BRIDGE_CONFIG"
   ```

   Exit 0 means the enrolled scopes, SQL checks and TLS inputs loaded; **no port was opened**. Exit 2 means keep ingress closed. A successful preflight neither tests a real login nor reserves the eventual bind address. Start the bridge, verify it reports ready, then start/enable the ingress gateway with its **separate** account. Both processes repeat their own local schema checks before binding. Starting ingress alone cannot establish that a remote realm is ready.
