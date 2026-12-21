# V2 gateway integration checkpoint

This is a runnable isolated-system ingress, not a complete Minecraft release. The receiver and protocol handlers come from the unmodified NuVotifier API/common revision `9d69da2dab29950158b19463f96662ae7bce52ab`. The source inputs and Maven dependencies are hash-pinned by `build.sh`; no third-party JARs are committed. The build compiles against Java 17 APIs using JDK 21. Runtime artifacts are not a redistributable kit yet: third-party notices, source distribution and native loader delivery still need verification.

The gateway config is a POSIX owner-only properties file inside a non-group/other-writable directory. Required names are `bind.host`, `bind.port`, `reward.key`, `reward.amount`, `database.endpoint`, `database.user`, `database.password`, `database.ca`, `database.network`, one `provider.<exact-service-name>` per listing and one `player.<account>` verified operator mapping whose value is `UUID,realm`. Never use a shared/default provider token. The MariaDB endpoint uses verified TLS, a dedicated schema provisioned by the operator, and a least-privilege account. Never place live config in Git. Use only loopback pending staging review.

V2 transport ACK is written by the upstream handler after the synchronous vote callback commits. V1 is disabled. No provider addresses are stored. Unknown/unmapped votes are refused rather than guessed or silently lost from a successful gateway response. The static verified account map is not account ownership discovery or a player enrollment system. Internal `DeliveryWorker` consumes one pinned-world lease, applies the stable Crates receipt, and acknowledges only after `GRANTED` or `REPLAY`. It isn't exposed to the network and is a trusted integration boundary, not a direct player command.

```sh
JAVA_HOME=/path/to/jdk-21 bash gateway/build.sh
# Same disposable variables described in the parent README:
RUN_GATEWAY_TESTS=1 FIXTURE_GATEWAY_PORT=25527 bash tests/run-live.sh
```

`VERIFICATION.txt` covers the exact local build: 28 MariaDB checks and 13 socket-level upstream-client ingress/credit checks. This did not exercise actual Minecraft server login, networking from production listing sites, proxy distribution, loader packaging, paid-item flows or load capacity. A public production release is not claimed.
