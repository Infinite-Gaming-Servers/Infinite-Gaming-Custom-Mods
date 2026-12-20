package com.infinitegamingservers.progression;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Driver;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

final class NetworkPlaytime implements AutoCloseable {
    record Settings(String sourceId, String jdbcUrl, String username, String password, Integer afkSeconds, String rankScope) {}
    private final Settings settings;
    private final String rankScope;
    private final Path stats;
    private final Map<UUID, Long> offsets;
    private final java.util.concurrent.ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Map<UUID, Long> totals = new java.util.concurrent.ConcurrentHashMap<>();
    private final Set<UUID> queued = new HashSet<>();
    private final Map<UUID, Long> finalSamples = new java.util.concurrent.ConcurrentHashMap<>();
    private final URLClassLoader loader;
    private final Driver driver;
    private final ActivePlaytime active;
    private final Map<UUID, Long> initialExclusions;
    private boolean initialized;
    private boolean offline;

    NetworkPlaytime(Path config, Path stats, Map<UUID, Long> offsets) throws Exception {
        try (var reader = Files.newBufferedReader(config.resolve("network.json"))) {
            settings = new Gson().fromJson(reader, Settings.class);
        }
        if (settings == null || settings.sourceId() == null || !settings.sourceId().matches("[a-zA-Z0-9_-]{1,64}")
                || settings.jdbcUrl() == null || !settings.jdbcUrl().startsWith("jdbc:mysql:")) {
            throw new IllegalArgumentException("Network playtime requires a sourceId and a MySQL JDBC URL");
        }
        rankScope = settings.rankScope() == null ? "network" : settings.rankScope();
        if (!rankScope.matches("[a-zA-Z0-9_-]{1,64}")) throw new IllegalArgumentException("Invalid network rankScope");
        this.stats = stats;
        this.offsets = offsets;
        int idleSeconds = settings.afkSeconds() == null ? 300 : settings.afkSeconds();
        if (idleSeconds < 5 || idleSeconds > 3600) throw new IllegalArgumentException("afkSeconds must be between 5 and 3600");
        active = new ActivePlaytime(stats, idleSeconds);
        initialExclusions = active.exclusions();
        loader = new URLClassLoader(new URL[]{config.resolve("mysql-connector.jar").toUri().toURL()},
                NetworkPlaytime.class.getClassLoader());
        try {
            driver = (Driver) Class.forName("com.mysql.cj.jdbc.Driver", true, loader).getConstructor().newInstance();
        } catch (Exception | LinkageError error) {
            loader.close();
            throw error;
        }
        worker.execute(() -> {
            try (var connection = connect()) { initialize(connection); }
            catch (Exception error) {
                offline = true;
                LogUtils.getLogger().error("Could not import network playtime history", error);
            }
        });
    }

    java.util.concurrent.CompletableFuture<Connection> lockPromotion(UUID player) {
        return java.util.concurrent.CompletableFuture.supplyAsync(() -> {
            Connection connection = null;
            try {
                connection = connect();
                try (var statement = connection.prepareStatement("SELECT GET_LOCK(SHA2(CONCAT(DATABASE(), ?, ?), 256), 0)")) {
                    statement.setString(1, ":igs-playtime:" + rankScope + ":");
                    statement.setString(2, player.toString());
                    try (var results = statement.executeQuery()) {
                        if (results.next() && results.getInt(1) == 1) return connection;
                    }
                }
                release(connection);
                return null;
            } catch (SQLException error) {
                release(connection);
                throw new java.util.concurrent.CompletionException(error);
            }
        }, worker);
    }

    void unlockPromotion(Connection connection) {
        worker.execute(() -> release(connection));
    }

    private static void release(Connection connection) {
        if (connection == null) return;
        try { connection.close(); }
        catch (SQLException error) { LogUtils.getLogger().warn("Could not close network promotion connection", error); }
    }
    Long total(UUID player) { return totals.get(player); }

    void tick(net.minecraft.server.level.ServerPlayer player, int raw) { active.tick(player, raw); }

    boolean checkpoint() {
        try {
            active.save();
            return true;
        } catch (IOException error) {
            totals.clear();
            LogUtils.getLogger().error("Could not save AFK playtime checkpoint", error);
            return false;
        }
    }

    void record(UUID player, int raw) { sample(player, active.qualifying(player, raw)); }

    synchronized void sample(UUID player, long ticks) {
        if (!queued.add(player)) return;
        worker.execute(() -> {
            try (var connection = connect()) {
                initialize(connection);
                flush(connection);
                upsert(connection, player, ticks);
                try (var query = connection.prepareStatement("SELECT SUM(ticks) FROM igs_playtime WHERE player_id = ?")) {
                    query.setString(1, player.toString());
                    try (var result = query.executeQuery()) {
                        if (result.next()) totals.put(player, result.getLong(1));
                    }
                }
                offline = false;
            } catch (Exception error) {
                totals.clear();
                if (!offline) LogUtils.getLogger().error("Network playtime synchronization failed", error);
                offline = true;
            } finally {
                synchronized (this) { queued.remove(player); }
            }
        });
    }

    void finish(UUID player, int raw) {
        active.logout(player);
        if (!checkpoint()) return;
        long ticks = active.qualifying(player, raw);
        finalSamples.merge(player, ticks, Math::max);
        sample(player, ticks);
    }

    private Connection connect() throws SQLException {
        var properties = new Properties();
        properties.setProperty("connectTimeout", "3000");
        properties.setProperty("socketTimeout", "5000");
        if (settings.username() != null) properties.setProperty("user", settings.username());
        if (settings.password() != null) properties.setProperty("password", settings.password());
        return driver.connect(settings.jdbcUrl(), properties);
    }

    private void initialize(Connection connection) throws Exception {
        if (initialized) return;
        try (var statement = connection.createStatement()) {
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS igs_playtime (player_id CHAR(36) NOT NULL, source_id VARCHAR(64) NOT NULL, ticks BIGINT NOT NULL, PRIMARY KEY (player_id, source_id))");
        }
        if (Files.isDirectory(stats)) {
            try (var files = Files.newDirectoryStream(stats, "*.json")) {
                for (Path file : files) {
                    String name = file.getFileName().toString();
                    UUID player;
                    try { player = UUID.fromString(name.substring(0, name.length() - 5)); }
                    catch (IllegalArgumentException ignored) { continue; }
                    try (var reader = Files.newBufferedReader(file)) {
                        var document = new Gson().fromJson(reader, JsonObject.class);
                        var values = document.getAsJsonObject("stats");
                        var custom = values == null ? null : values.getAsJsonObject("minecraft:custom");
                        long ticks = custom == null || !custom.has("minecraft:play_time") ? 0
                                : Math.max(0, custom.get("minecraft:play_time").getAsLong());
                        upsert(connection, player, Math.max(0, ticks - initialExclusions.getOrDefault(player, 0L)));
                    }
                }
            }
        }
        // Offsets represent historical credit and are keyed independently of the reporting server.
        for (var entry : offsets.entrySet()) write(connection, entry.getKey(), ":historical", entry.getValue());
        initialized = true;
    }

    private void flush(Connection connection) throws SQLException {
        for (var entry : finalSamples.entrySet()) {
            upsert(connection, entry.getKey(), entry.getValue());
            finalSamples.remove(entry.getKey(), entry.getValue());
        }
    }

    private void upsert(Connection connection, UUID player, long ticks) throws SQLException {
        write(connection, player, settings.sourceId(), ticks);
    }

    private void write(Connection connection, UUID player, String source, long ticks) throws SQLException {
        try (var statement = connection.prepareStatement("INSERT INTO igs_playtime (player_id, source_id, ticks) VALUES (?, ?, ?) ON DUPLICATE KEY UPDATE ticks = GREATEST(ticks, ?)")) {
            statement.setString(1, player.toString());
            statement.setString(2, source);
            statement.setLong(3, ticks);
            statement.setLong(4, ticks);
            statement.executeUpdate();
        }
    }

    @Override
    public void close() {
        checkpoint();
        worker.submit(() -> {
            try (var connection = connect()) { initialize(connection); flush(connection); }
            catch (Exception error) { LogUtils.getLogger().error("Could not flush network playtime", error); }
            finally {
                try { loader.close(); }
                catch (java.io.IOException error) { LogUtils.getLogger().warn("Could not close MySQL driver", error); }
            }
        });
        worker.shutdown();
        try { worker.awaitTermination(5, TimeUnit.SECONDS); }
        catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
    }
}
