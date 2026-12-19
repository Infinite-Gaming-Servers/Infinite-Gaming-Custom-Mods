# Infinite Communications standalone verification

Run the verifier once on an always-on machine using Java 21. Use a dedicated Discord application installed in your guild. Give it application command access. If you want Discord role assignment, give the bot Manage Roles and place its role above the verification role. Allow the verifier to reach the same database used by your Bridge servers.

Supply these environment variables through your service manager or hosting panel. Keep secrets out of scripts and logs.

| Variable | Value |
|---|---|
| IGS_VERIFIER_TOKEN | Dedicated Discord bot token |
| IGS_VERIFIER_GUILD_ID | Discord guild ID |
| IGS_VERIFIER_ROLE_ID | Verification role ID, optional |
| IGS_DB_HOST | Shared MySQL host |
| IGS_DB_PORT | MySQL port, default 3306 |
| IGS_DB_NAME | Shared database name |
| IGS_DB_USER | MySQL username |
| IGS_DB_PASSWORD | MySQL password |
| IGS_DB_TABLE_PREFIX | Exact Bridge table prefix, defaults to ab_ |
| IGS_DB_PARAMETERS | MySQL JDBC options, defaults to sslMode=REQUIRED |

The verifier uses the existing Bridge repository and schema initialization. Use an account authorized for that initialization. Keep TLS enabled for network database traffic.

    java -jar infinite-communications-verifier-1.6.2.jar

Install the matching Bridge JAR per server. In each Bridge config, set verifyCommandEnabled = false under [discord]. Restart the Bridge instances so the other apps remove their existing slash entries. Use a different Discord application for the verifier. The standalone bot only registers /verify in the configured guild.

Players get codes in Minecraft and redeem them in Discord. Existing shared links continue to work. A code remains redeemable until expiration even if the issuing Minecraft server shuts down. Existing Bridge text verification is separate from standalone slash verification.

Bridge sends an empty remote suggestion roster to Chat clients. Ordinary Minecraft command suggestions use local players. Permission-gated staff commands can still suggest and target remote players. Cross-server chat and private messaging still use the network directory. If a separate proxy or teleport plugin provides its own network-wide teleport behavior, configure that plugin to use server-local targets.

After rollout, check that only the standalone bot appears for /verify and that a new link is recognized on another server. Check /tp and /tpa from two different servers and confirm authorized /ic commands can still resolve the remote player.
