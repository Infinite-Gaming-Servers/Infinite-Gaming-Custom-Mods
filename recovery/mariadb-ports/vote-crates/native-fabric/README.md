# Fabric 1.21.1 vote claims staging adapter

This is a native server-only prototype, not a release of ExcellentCrates or a production vote network. It registers Fabric's dedicated server lifecycle, authenticated player join, and a native Brigadier `/claimvotekey` route with no request-supplied player or world argument. The server never exposes paid opening or inventory writes. A bounded worker performs mTLS calls asynchronously; any game message is deferred back to the initiating still-current server-side connection. Offline mode refuses. No claim is made for real auth-server login, proxy-mode player forwarding, Forge, or NeoForge.

This build uses the exact Fabric Loader 0.19.5 and Fabric API 0.116.18 for Minecraft 1.21.1 with Java 21. It targets the verified Fabric intermediary namespace directly; the corresponding Yarn names are documented beside the Mojang calls in source. Use a stopped disposable Fabric fixture prepared from the official Loader and GameTest APIs. The build checks the expected official bootstrap JAR, Loader, API, and actual intermediary compile class path. It does not fetch or include Mojang server binaries. Product contains its own classes, BackendClient and the Fabric descriptor only; test artifacts are kept separate.

```sh
JAVA_HOME=/path/to/jdk-21 FABRIC_FIXTURE_INPUT=/path/to/verified-fabric-lab \
  bash native-fabric/build.sh
```

For this staging adapter a private `config/igs-vote-claims.properties` has only `bridge.origin`, `tls.keystore`, and `tls.truststore`. Supply their PKCS#12 passwords through `IGS_VOTE_KEYSTORE_PASSWORD` and `IGS_VOTE_TRUSTSTORE_PASSWORD` in the process environment. Use only an approved staging bridge. No provided customer config, no SQL passwords on Minecraft backend, no production certificates, and no automatic write to the server's EULA or live data.

The JUnit-style official Fabric GameTest report only counts an assertion when the fixture actually reaches it. The synthetic-player positive path uses a native server-owned test player, then sets the isolated server's online-mode flag and invokes the actual adapter startup to exercise mTLS and MariaDB. It is **not** a demonstration of a real signed account connection.

To verify the positive native path, prepare the same disposable MariaDB TLS fixture prerequisites documented in the parent README, and run:

```sh
bash gateway/build.sh
bash native-fabric/build-tests.sh
RUN_GATEWAY_TESTS=1 RUN_BRIDGE_TESTS=1 RUN_FABRIC_AWARD_TESTS=1 bash tests/run-live.sh
```

The latest exact native staging JAR SHA-256 is `935b89865a481080d142e8913ae50f6baa24753067e240f58854335ec0cdcdcd`; a clean second build reproduced it byte-for-byte. Twelve native checks passed on package load and offline command refusal. The guarded synthetic-player award fixture then passed eleven additional native command/mTLS/MariaDB cases: sample vote, two virtual key units, exactly one receipt and acknowledgement, repeated command unchanged, no physical inventory effect. A synthetic GameTest player does not prove Mojang session authentication or proxy forwarding; those remain separate release gates.
