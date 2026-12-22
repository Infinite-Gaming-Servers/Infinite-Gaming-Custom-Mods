# Diagnose held vote keys

Network Voting distinguishes a temporary SQL or connectivity failure from a definitive refusal in the correct Crates realm. Every delivery retains its original ID, owner, destination, key and quantity. A hold is not a delivery acknowledgement, balance credit or migration. It is excluded from future leases so other pending votes can advance.

| Reason | Meaning | What to inspect |
| --- | --- | --- |
| `UNSUPPORTED_ID` | No matching prior receipt; the old denomination cannot be expressed by the native catalogue. | Review the historical route and the exact key spelling. Do not substitute a similarly named key. |
| `MISSING_CATALOGUE_KEY` | The ID was valid, but an authoritative read found it absent from the configured realm’s SQL catalogue. | Verify the intended realm and its own catalogue registration. Re-adding the ID does not release already refused grants. |
| `RECEIPT_CONFLICT` | A stored receipt or refusal does not match this delivery’s original binding, or both a refusal and a receipt exist. | Compare the two stores offline using restricted operator access. Do not delete a receipt or issue a replacement automatically. |

A previously committed **exact** receipt still completes acknowledgement without a second credit. A missing key leaves a separate refusal record under the same realm lock used by all grant writers. This protects the gap between the realm's database transaction and the voting ledger's transaction. An interrupted worker can later record the hold without crediting a key that has since been registered. The runtime cannot delete or release holds. This checkpoint provides no automated remediation command.

## Schema and permissions

For fresh installations and existing populated development schemas, use the [guarded upgrade sequence](SCHEMA-UPGRADE.md). It distinguishes the previous layout, the exact current one and an incompatible partial migration, and includes a no-listener preflight for every enrolled realm.

Keep the existing segregated roles. Add `SELECT` plus `INSERT(delivery_id,reason)` on the voting ledger's `vote_key_hold` for the claim-side voting role. On each realm's `vote_missing_key_fence`, its own grant writer needs `SELECT` plus `INSERT(delivery_id,player,key_id,quantity)`. Do not assign UPDATE, DELETE, DDL, or rights on another realm. The ingress-only gateway needs table-level `REFERENCES` on the voting schema’s `vote_key_hold` for metadata inspection before binding; it does not need hold INSERT rights or any realm access. An inaccessible or missing table is an error, never a successful grant or proof of a missing denomination.

## Read-only status

Run `dev.igs.recovery.HoldStatusMain` from the built gateway JAR and the pinned MariaDB JDBC JAR. Use a **separate read-only account**. The required column privileges in the single voting schema are `SELECT(singleton,network)` on `vote_scope` and `SELECT(reason)` on `vote_key_hold`. It needs no access to player identities, balances, delivery IDs or realm databases.

Set `VOTE_HEALTH_ENDPOINT` to the expected host, port and voting schema; `VOTE_HEALTH_USER` to the status account; `VOTE_HEALTH_CA` to the trusted CA file. Pass the **expected network** as the sole argument and redirect a protected service credential into standard input (one UTF-8 line). For Linux, with the two actual JAR paths in `GATEWAY_JAR` and `JDBC_JAR`:

```bash
java -cp "$GATEWAY_JAR:$JDBC_JAR" dev.igs.recovery.HoldStatusMain "$EXPECTED_NETWORK" < "$STATUS_PASSWORD_FILE"
```

- **0:** zero recorded holds. **3:** at least one hold; review the three reason counts.
- **2:** unknown: wrong network, invalid input, missing migration, denied access, TLS failure or unavailable database. No counts are emitted on failure.
- Counts cover the entire named voting network, from one read-only snapshot. They count **persisted holds**, not every pending vote. Votes not yet attempted, transient failures, or a realm refusal not yet reconciled to the ledger do not appear. A zero count is not a delivery guarantee.
