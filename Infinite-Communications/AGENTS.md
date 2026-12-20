# Infinite Communications releases

Use this checkout for Bridge and Chat updates. This copy lives in the private lastnahaj/Infinite-Gaming-Custom-Mods repository under Infinite-Communications/. Preserve the root Prism project. Coordinate updates with the private lastnahaj/Infinite-Communications source repository. Keep changes in sync with it by committing and pushing completed updates. Before publishing, verify the remote owner, repository name and private visibility. Never push to the upstream source repositories. Preserve licenses and exclude local configuration, secrets and test data.

Build and verify affected versions using the wrappers documented in README.md. Publish individual production JARs as private GitHub release assets. Use one server Bridge JAR and one client Chat JAR for each supported loader and Minecraft version. Preserve unchanged, previously verified counterparts. Include a SHA-256 manifest and verify the uploaded assets. Keep the local downloads in separate Bridge-Server and Chat-Client directories under Releases. Keep optional tools separate.

Use descriptive filenames such as infinite-communications-bridge-neoforge-1.21.1-1.6.6.jar and infinite-communications-chat-neoforge-1.21.1-0.9.8.jar. Never bundle the server and client into one download. Report which checks were actually run.
