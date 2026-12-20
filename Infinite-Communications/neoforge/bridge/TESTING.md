# Bridge integration tests

Use a dedicated local MariaDB or MySQL test database. The integration tests create, populate, and drop tables in that database. Configure AB_TEST_HOST, AB_TEST_PORT, AB_TEST_DB, AB_TEST_USER, and AB_TEST_PASSWORD for the isolated instance. Tests that require MariaDB skip when the test database is unavailable, so check the results for skipped tests.

On Windows, run .\gradlew.bat test from the NeoForge Bridge source directory. On Unix, run ./gradlew test. Build the Fabric and Forge projects with their respective Gradle wrappers.

The suite covers verification code redemption, account linking, moderation and punishment history, report evidence, announcements, channels, offline mail, chat formatting, and Discord invite and webhook validation. The offline mail test checks that the stored nickname and real username remain distinct.

For release testing, use the exact packaged Bridge and Chat JARs on isolated servers and clients. Verify startup and shutdown, chat and announcements between loaders, local command suggestions, authorized staff commands, private team chat, and nickname display separately from command targeting. Use a test Discord guild to verify the public relay, server-local player presence, and verification command registration.
