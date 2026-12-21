/*
 * This file is part of HuskHomes, licensed under the Apache License 2.0.
 */
package net.william278.huskhomes.database;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;

/** MariaDB/InnoDB-only pending transfer storage. Uses the caller's fresh pooled JDBC connection. */
final class MariaPendingTransfers {
    @FunctionalInterface
    interface InsertPosition {
        int insert(Connection connection) throws SQLException;
    }

    private final UnaryOperator<String> sql;

    MariaPendingTransfers(UnaryOperator<String> sql) {
        this.sql = sql;
    }

    /**
     * Passing no inserter clears the row. An expected destination requires an exact current
     * match; this is a storage fence, not a proof of proxy/player movement. A successful
     * result is returned only after commit acknowledgement.
     */
    boolean write(Connection connection, UUID owner, Integer expected, int type, InsertPosition insert)
            throws SQLException {
        if (!connection.getAutoCommit()) {
            throw new SQLException("Pending transfer requires an independent transaction");
        }
        connection.setAutoCommit(false);
        try {
            verifyTables(connection);
            String player = owner.toString();
            try (var lock = connection.prepareStatement(sql.apply(
                    "SELECT uuid FROM `%player_data%` WHERE uuid=? FOR UPDATE"))) {
                lock.setString(1, player);
                try (var result = lock.executeQuery()) {
                    if (!result.next() || !player.equals(result.getString(1))) {
                        throw new SQLException("Pending transfer owner is not registered exactly");
                    }
                }
            }
            Integer old = null;
            try (var lock = connection.prepareStatement(sql.apply(
                    "SELECT destination_id FROM `%teleport_data%` WHERE player_uuid=? FOR UPDATE"))) {
                lock.setString(1, player);
                try (var result = lock.executeQuery()) {
                    if (result.next()) {
                        old = result.getInt(1);
                    }
                }
            }
            if (expected != null && !expected.equals(old)) {
                connection.rollback();
                return false;
            }
            if (insert != null) {
                int replacement = insert.insert(connection);
                if (replacement <= 0 || Integer.valueOf(replacement).equals(old)) {
                    throw new SQLException("Pending transfer must reference a newly inserted position");
                }
                try (var replace = connection.prepareStatement(sql.apply("""
                        INSERT INTO `%teleport_data%` (player_uuid,destination_id,type) VALUES(?,?,?)
                        ON DUPLICATE KEY UPDATE destination_id=VALUES(destination_id),type=VALUES(type)
                        """))) {
                    replace.setString(1, player);
                    replace.setInt(2, replacement);
                    replace.setInt(3, type);
                    replace.executeUpdate();
                }
            } else if (old != null) {
                try (var clear = connection.prepareStatement(sql.apply(
                        "DELETE FROM `%teleport_data%` WHERE player_uuid=? AND destination_id=?"))) {
                    clear.setString(1, player);
                    clear.setInt(2, old);
                    if (clear.executeUpdate() != 1) {
                        throw new SQLException("The locked transfer changed before removal");
                    }
                }
            }
            if (old != null) {
                collect(connection, old);
            }
            connection.commit();
            return true;
        } catch (SQLException | RuntimeException failure) {
            try {
                connection.rollback();
            } catch (SQLException rollback) {
                failure.addSuppressed(rollback);
            }
            throw failure;
        }
        // The caller closes the pooled handle; do not enable autocommit after ambiguous failure.
    }

    private void verifyTables(Connection connection) throws SQLException {
        String[] tables = {
            sql.apply("%player_data%"), sql.apply("%teleport_data%"),
            sql.apply("%position_data%"), sql.apply("%saved_position_data%")
        };
        // Metadata locks acquired by the four reads last until commit/rollback.
        try (var statement = connection.createStatement()) {
            for (String table : tables) {
                if (!table.matches("[A-Za-z0-9_]+")) {
                    throw new SQLException("Unsupported configured database table identifier");
                }
                try (var ignored = statement.executeQuery("SELECT 1 FROM `" + table + "` LIMIT 0")) {
                    // No data scan.
                }
            }
        }
        try (var check = connection.prepareStatement("""
                SELECT TABLE_NAME FROM information_schema.TABLES
                WHERE TABLE_SCHEMA=DATABASE() AND ENGINE='InnoDB' AND TABLE_NAME IN (?,?,?,?)
                """)) {
            for (int i = 0; i < tables.length; i++) {
                check.setString(i + 1, tables[i]);
            }
            try (var rows = check.executeQuery()) {
                Set<String> found = new HashSet<>();
                while (rows.next()) {
                    found.add(rows.getString(1));
                }
                if (!found.equals(Set.of(tables))) {
                    throw new SQLException("Pending transfer requires four existing InnoDB tables");
                }
            }
        }
        try (var query = connection.createStatement();
             var row = query.executeQuery("SELECT @@foreign_key_checks")) {
            if (!row.next() || row.getInt(1) != 1) {
                throw new SQLException("Foreign keys must be enabled for pending transfers");
            }
        }
        Set<String> expected = Set.of(
                sql.apply("%player_data%") + ".last_position",
                sql.apply("%player_data%") + ".offline_position",
                sql.apply("%player_data%") + ".respawn_position",
                sql.apply("%teleport_data%") + ".destination_id",
                sql.apply("%saved_position_data%") + ".position_id");
        try (var query = connection.prepareStatement("""
                SELECT TABLE_NAME,COLUMN_NAME,TABLE_SCHEMA,DATABASE()
                FROM information_schema.KEY_COLUMN_USAGE
                WHERE REFERENCED_TABLE_SCHEMA=DATABASE()
                  AND REFERENCED_COLUMN_NAME='id' AND REFERENCED_TABLE_NAME=?
                """)) {
            query.setString(1, tables[2]);
            Set<String> found = new HashSet<>();
            try (var rows = query.executeQuery()) {
                while (rows.next()) {
                    if (!rows.getString(3).equals(rows.getString(4))) {
                        throw new SQLException("Cross-schema pending position foreign key");
                    }
                    found.add(rows.getString(1) + "." + rows.getString(2));
                }
            }
            if (!found.equals(expected)) {
                throw new SQLException("Unknown or missing inbound position foreign key");
            }
        }
    }

    private void collect(Connection connection, int old) throws SQLException {
        try (var lock = connection.prepareStatement(sql.apply(
                "SELECT id FROM `%position_data%` WHERE id=? FOR UPDATE"))) {
            lock.setInt(1, old);
            try (var rows = lock.executeQuery()) {
                if (!rows.next()) {
                    throw new SQLException("Previous pending position is missing");
                }
            }
        }
        // Under enforced FKs, the parent lock prevents a new reference during collection.
        String[] references = {
            "SELECT uuid FROM `%player_data%` WHERE last_position=? OR offline_position=? OR respawn_position=? LIMIT 1 FOR UPDATE",
            "SELECT player_uuid FROM `%teleport_data%` WHERE destination_id=? LIMIT 1 FOR UPDATE",
            "SELECT id FROM `%saved_position_data%` WHERE position_id=? LIMIT 1 FOR UPDATE"
        };
        for (int i = 0; i < references.length; i++) {
            try (var query = connection.prepareStatement(sql.apply(references[i]))) {
                query.setInt(1, old);
                if (i == 0) {
                    query.setInt(2, old);
                    query.setInt(3, old);
                }
                try (var rows = query.executeQuery()) {
                    if (rows.next()) {
                        return;
                    }
                }
            }
        }
        try (var delete = connection.prepareStatement(sql.apply("DELETE FROM `%position_data%` WHERE id=?"))) {
            delete.setInt(1, old);
            if (delete.executeUpdate() != 1) {
                throw new SQLException("Locked previous position was not collected");
            }
        }
    }

}
