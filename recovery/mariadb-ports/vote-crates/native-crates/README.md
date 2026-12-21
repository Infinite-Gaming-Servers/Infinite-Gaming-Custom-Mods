# Native Crates opening safety checkpoint

No customer-facing opening command, native inventory award, auto-retry, refund or SQL completion is enabled. This is a lab-only checkpoint for two prerequisites:

1. **Owned virtual reservation.** A fixed server catalog resolves the free virtual-key crate. The MariaDB transaction locks the provisioned realm and epoch, makes a stable per-owner attempt retain the exact planned reward, and serializes spendable capacity. Credits stay append-only in the existing key balance; lab spendable capacity is credited units minus all reserved attempts. Do not connect this provisional debit path to any existing spender or customer database: it does not yet finalize or refund a reserved attempt. Retrying the same owner and attempt returns the same plan; it never executes the plan. A paid or physical item debit is not implemented.
2. **Positive native proof.** Only the canonical current playerdata in the actual server world can give a positive observation. The same bounded and freshly read Minecraft NBT file must include the exact owner, attempt marker, epoch, item, amount and slot; we compute a SHA-256 of those exact bytes. Wrong owner, duplicate marker, stale/backup data, symlink, corrupt bytes, off-thread and missing marker cases all refuse. A negative observation does not mean an award never happened. It is always ambiguous. The witness is not a finalization API and does not mutate player data.

The canonical producer was exercised against actual Mojang player-save and item-component APIs in Fabric GameTest, using a synthetic embedded character and disposable files only. Seventeen named cases passed. The separate MariaDB reservation suite passed 14 actual cases on a signed, TLS-verified MariaDB 11.8.9 instance. Neither was production.

## Remaining release gate

A positive witness says what file generation was observed; it cannot prove that an out-of-band restore did not replace it afterward. The data and filesystem must have coordinated write/restore fencing: one active epoch authority, stopped or positively fenced game processes during backup/restore, matching SQL and world manifests, configured realm uniqueness, refusal at startup when either side disagrees, and audited handling of unresolved native saves. Until both sides are verified through that lifecycle and actual interruption/recovery tests, **do not connect the reservation or the witness to a customer award or mark an attempt complete**.

## Re-run

With the pinned disposable MariaDB and Fabric fixture toolchains described in the parent and Fabric staging docs:

```sh
RUN_OPEN_RESERVATION_TESTS=1 bash tests/run-live.sh
bash native-crates/run-witness.sh
```
