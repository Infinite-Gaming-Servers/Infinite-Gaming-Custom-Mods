# Infinite Prism lookup build verification

[GitHub Actions run 50713737338](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/actions/runs/50713737338) successfully built the recovered, read-only lookup filters at source commit `78da2a4ebc0adfb8dc0e823cbc2a68efeab7b905`. Each downloaded archive matched its Actions digest and contained the indicated JAR, `BUILD-INFO`, and an internal SHA-256 manifest. The JARs matched the manifests. Loader metadata, Java targets, and the recovered lookup classes were inspected.

| Target | Actions artifact | JAR SHA-256 |
| --- | --- | --- |
| Forge 1.20.1 | [Download](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/actions/runs/50713737338/artifacts/17401137897) | `fd022401f2a5ba34f2dcb360634eb9e5b78ae136fd4aadd3cea4efbe024d87d0` |
| Forge 1.19.2 | [Download](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/actions/runs/50713737338/artifacts/17401660747) | `6fc6ec1da6e0224aee7ad0ade0539cb41d5b4576cefba3d6fe293f396e553c68` |
| Fabric 1.21.1 | [Download](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/actions/runs/50713737338/artifacts/17401970085) | `9c1562f9c35f0a94176466c9ea92d1b93517098626d458ad61fc27c9b01527e2` |
| NeoForge 1.21.1 | [Download](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/actions/runs/50713737338/artifacts/17401567056) | `4420a332a2de88349ed556b7b77dfd38d81d6ed916e503439a6945e3633f0254` |

Download the ZIP for your server loader and Minecraft version and extract its JAR. Use Java 17 for the two Forge builds or Java 21 for the 1.21.1 builds, with the loader's dependencies. GitHub may require sign-in for Actions artifacts.

These are lookup-recovery test artifacts, not a GitHub release or full Prism 4.5 port. The source checkpoint passed 22 isolated lookup checks. An in-game load of these exact artifacts was not confirmed. Test on a disposable server first; no production deployment is implied. Actions artifacts are retained for 30 days.
