# Infinite Prism lookup build verification

[GitHub Actions run 50713737338](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/actions/runs/50713737338) successfully built the recovered, read-only lookup filters at source commit `78da2a4ebc0adfb8dc0e823cbc2a68efeab7b905`. Each downloaded archive matched its Actions digest and contained the indicated JAR, `BUILD-INFO`, and an internal SHA-256 manifest. The JARs matched the manifests. Loader metadata, Java targets, and the recovered lookup classes were inspected.

| Target | Actions artifact | JAR SHA-256 |
| --- | --- | --- |
| Forge 1.20.1 | [Download](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/actions/runs/50713737338/artifacts/17401137897) | `fd022401f2a5ba34f2dcb360634eb9e5b78ae136fd4aadd3cea4efbe024d87d0` |
| Forge 1.19.2 | [Download](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/actions/runs/50713737338/artifacts/17401660747) | `6fc6ec1da6e0224aee7ad0ade0539cb41d5b4576cefba3d6fe293f396e553c68` |
| Fabric 1.21.1 | [Download](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/actions/runs/50713737338/artifacts/17401970085) | `9c1562f9c35f0a94176466c9ea92d1b93517098626d458ad61fc27c9b01527e2` |
| NeoForge 1.21.1 | [Download](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/actions/runs/50713737338/artifacts/17401567056) | `4420a332a2de88349ed556b7b77dfd38d81d6ed916e503439a6945e3633f0254` |

## Runtime verification

[Exact Fabric GameTest run 50716198101](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/actions/runs/50716198101) loaded the archived Fabric JAR listed above. All 17 assertions passed, including registration, operator permissions, legacy syntax, rejection of invalid filters, and actual asynchronous journal results. The job verified the JAR hash before and after running and kept the official disposable test environment's `eula=false`.

The other three JARs have build and archive verification only. ClearLag command registration was observed on Fabric; entity and scheduling behavior were not tested by this job. The exact runtime proof pertains to the named-filter build at `78da2a4`, not later recovery changes.

These are engineering test artifacts, not GitHub Release assets. Native parity, live-world verification, MariaDB integration and other release gates remain open. Actions artifacts are retained for 30 days.

## Native lookup paging

The Fabric JAR from [build 50716579682](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/actions/runs/50716579682) at `fd01ff34b635c3538036a8c958eb3a490623dc86` passed [18 native paging checks](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/actions/runs/50716881607). Exact tested Fabric JAR SHA-256: `83958e6ce4f20c91e13d3251da6983412a568496663628803715aef78b1e7ff8`. Checks included actual in-engine synthetic players, permission revocation, cross-player refusal, and same-UUID reconnect isolation. This was not an online authentication or production deployment test.

## Native right-click inspection wand

[Build 50717384772](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/actions/runs/50717384772) compiled all four loader targets at `ac0cb3a77ec853b0d58cc8a0895e77070c3b5d7c`. The exact Fabric JAR passed all 23 assertions in [native GameTest 50717543749](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/actions/runs/50717543749), SHA-256 `bb0ed5b005d8f348c2513e02f009ef105f1b85bcf08b9f82d69f6cdf75d8567d`. The fixture exercised the real right-click game method, including exact clicked and face-adjacent journal rows, unchanged blocks when armed, vanilla behavior otherwise, and immediate permission revocation. The synthetic server session did not use a real account. No left-click wand, native test on the other targets, or full Prism parity is asserted.
