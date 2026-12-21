# MariaDB port recovery

This branch preserves reconstruction notes and, where available, source checkpoints. It is not an installable release. The default branch and releases are out of scope.

## Starting points

| Component | Pinned public source | Rebuild priority |
| --- | --- | --- |
| Infinite Prism | [IGS e2f2919](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/commit/e2f2919803109f683d5735f0a4e14254ebf3e519) and [Paper Prism 4.5](https://github.com/prism/prism/releases/tag/v4.5) | Bounded lookup, durable audit IDs, and permission-checked paging. Keep imported historical observations separate from rollback. |
| Trailhome | [HuskHomes 4.11.2](https://github.com/WiIIiam278/HuskHomes/commit/e214eb17c6c45ea1388e62ce09eab447f876e328) | One InnoDB transaction per pending transfer replacement; preserve the old transfer and avoid orphan rows if the new write fails. |
| Skillwork | [mcMMO 2b99a73](https://github.com/mcMMO-Dev/mcMMO/commit/2b99a73b9e6bb3ebfcd13b56cc3a52df624bc749) | Award noncombat progression only after the fenced MariaDB transaction confirms it. |
| Crates | [ExcellentCrates 6.6.1](https://github.com/nulli0n/ExcellentCrates-spigot/commit/d9ba2393a5dc812368379acc907f61a34aabb7bb) and [NightCore 2.10.0](https://github.com/nulli0n/nightcore-spigot/commit/850ee802c79d40973f6902d19776f1807f0765e3) | Recover one-time virtual vote keys first; paid item delivery remains on hold. |
| Network Votifier | [NuVotifier 9d69da2](https://github.com/NuVotifier/NuVotifier/commit/9d69da2dab29950158b19463f96662ae7bce52ab) | Reconstitute durable MariaDB vote intake, exclusive delivery leases, and stable acknowledgements. |

## Verification and limits

The isolated database target used for reconstruction was MariaDB 11.8.9 with Connector/J 3.5.11 and verified TLS. No production database or PC was used. Use dedicated least-privilege runtime credentials and never silently switch a configured MariaDB deployment to a local store.

Recorded post-reset source tests: Prism lookup and paging 42; Trailhome transfer storage 25; Skillwork XP storage 32; Crates virtual keys 18; Votifier ledger 15, plus a paired lost-acknowledgement test. These numbers are historical source-checkpoint results, not test logs or results for any new commit on this branch. No previous port binaries are included. Rebuild and retest the exact bytes before installing, publishing a release, or merging into the default branch.

Crates paid openings require coordinated world/database backup and restore plus tested stale-generation refusal. Prism item rollback must stay disabled until safe dual-save recovery is proven. Preserve license notices and upstream attribution for any source added here.
