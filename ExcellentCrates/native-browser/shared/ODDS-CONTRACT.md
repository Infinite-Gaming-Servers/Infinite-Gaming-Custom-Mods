# Configured reward odds (Fabric, Forge and NeoForge)

This contract covers the **read-only public odds** in a supported ExcellentCrates 6.6.1 YAML catalogue. It does not describe purchase eligibility, future outcomes, balances, animation, or dynamic per-player odds.

1. Parse each configured reward, preserving the order of reward rows for the on-screen slots. The tier and reward have canonical IDs and positive finite weights. Unsupported inputs are rejected, not interpreted as zero or repaired.
2. Only rarities actually referenced by these reward rows contribute to the rarity denominator; count each such rarity once. Within each rarity, count each valid reward once. Multiple equal weights are valid.
3. Within each table, sort by ascending weight then by canonical ID before forming its floating-point total. Form independent binary64 shares: `rarityWeight / usedRarityWeightSum` and `rewardWeight / withinRarityWeightSum`. Multiply the two **already-normalized** shares, without reassociating the arithmetic. Changing the order of the source document cannot change a reward's probability bits.
4. Show the returned rows in **source order**, not the internal order used to calculate totals. The existing native tooltip formats `100 * probability` with `Locale.ROOT` and six decimal places; the stored probability is not rounded to that precision. A positive very small share can therefore display as `0.000000%`.

The three loader builds compile the same [RewardBuckets.java](src/dev/igs/crates/policy/RewardBuckets.java). Its source bytes match the [pinned Fabric implementation](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/blob/44603132cf1eafc95e00563e885ed547fe06b8a5/ExcellentCrates/Fabric/1.21.1/src/main/java/dev/igs/crates/policy/RewardBuckets.java), Git blob `8978aa0a4d509b06189abd0f2e06806172ef23dc`. These adapters call only its configured-probability calculation, never its draw method. Using this formatter documents parity with the Fabric display, not perfect decimal arithmetic.

## Reproduced discrepancy

For a used rarity of weight **3** versus **253**, with weights **1** and **781249** inside the first rarity, the previous native NeoForge menu literally displayed `Configured odds: 0.000001%`. The revised menu displays `Configured odds: 0.000002%`, matching the pinned Fabric projection. The underlying probability moved one binary64 step. The reverse rounding direction is covered separately. Forty tiny siblings and one heavy reward also exercise order sensitivity. Price previews, bundles and custom icons are unaffected.

## Verification

All 12 shared vectors **OC01–OC12** passed independently through each real Forge 1.19.2, Forge 1.20.1 and NeoForge 1.21.1 YAML catalogue parser, vanilla item stack and detached native menu. Each loader retained 45 earlier custom-icon, bundle and price assertions. The tests deliberately do not sign in or run a world. The 12 vectors also passed on the actual Fabric catalogue parser with a no-op native descriptor consumer and the pinned formatting convention; the Fabric reference run is **not a live Fabric GUI test**.

Each branch-comparison reference below was built from a fresh source-only snapshot; SDKs and vendor dependencies are supplied separately. No generated JAR is included here.

| Verified input | SHA-256 |
| --- | --- |
| Fabric 1.21.1 reference from commit `4460313` | `f4db7f83826896e26d57581646bb4d78c248acc7f24300ff412df022fcba7def` |
| Prior NeoForge preview at `76d642d` | `c3cb663c36e27d5e41f3be4400010e0077c7c5f193ec33fd81ba8a427e02897a` |
| Revised Forge 1.19.2 | `ac299006824d301457249e6dce8e6dd43e2ead31d8033d36a010fff145d8e32c` |
| Revised Forge 1.20.1 | `878a5a1378248bb3b8fadbcc0f5d048277bea394b903479cfda473ff5473b3d2` |
| Revised NeoForge 1.21.1 | `0c3dd9a0d1784c9895f6086a80d05c44f19ccdafe5f504aac01153a359f288c0` |

The subsequent held-offer API build of NeoForge (SHA-256 `1fcb56330c7254fbd35dd78ada3f9961a0288e977572a2adff4ad3bce21bab6e`) also reproduces the corrected tooltip in the pinned comparison.

Run each loader's normal `build.sh` and isolated `run-detached.sh` to exercise these vectors. Keep the sibling `shared/` directory from this checkout. To reproduce both cross-branch controls, use `compare.sh` under a private loopback-only Linux user/network namespace, supplying the original namespace ID, Java 21, the named reference modules and each SDK as described in the script. The NeoForge comparison constructs a genuine native stock menu and checks the exact bits and displayed tooltip from both module generations. None of these actions opens a crate.

Native compatibility source and shared tests are GPL-3.0-only under the same license as the loader sources (see [COPYING](../neo/COPYING)). Credit to Infinite Gaming Servers for native code and NightExpress for [upstream ExcellentCrates](https://github.com/nulli0n/ExcellentCrates-spigot). No vendor binaries or vendor source are distributed here.
