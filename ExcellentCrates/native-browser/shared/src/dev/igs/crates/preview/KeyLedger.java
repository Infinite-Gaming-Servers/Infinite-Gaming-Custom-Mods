package dev.igs.crates.preview;

import java.nio.ByteBuffer;
import java.sql.*;
import java.util.UUID;
import javax.sql.DataSource;

/** Shares the voting bridge's realm lock and unsigned UUID byte order. */
final class KeyLedger {
    private final DataSource database;
    private final String realm;

    KeyLedger(DataSource database, String realm) {
        if (realm == null || !realm.matches("[a-zA-Z0-9_-]{1,64}")) throw new IllegalArgumentException();
        this.database = database;
        this.realm = realm;
    }

    static byte[] bytes(UUID id) {
        return ByteBuffer.allocate(16).putLong(id.getMostSignificantBits()).putLong(id.getLeastSignificantBits()).array();
    }

    int apply(UUID actor, UUID target, String key, int delta, UUID request) throws SQLException {
        if (!key.matches("[a-z][a-z0-9_-]{0,31}") || delta < -1000000 || delta > 1000000
                || (delta == 0) != (request == null)) throw new IllegalArgumentException();
        return transaction(db -> transact(db, actor, target, key, delta, request));
    }

    interface Work<T> { T execute(Connection db) throws SQLException; }

    <T> T transaction(Work<T> work) throws SQLException {
        try (var db = database.getConnection()) {
            db.setAutoCommit(false);
            try {
                try (var query = db.prepareStatement("SELECT realm FROM crate_realm WHERE singleton=1 FOR UPDATE");
                     var rows = query.executeQuery()) {
                    if (!rows.next() || !realm.equals(rows.getString(1))) throw new SQLException("Wrong realm");
                }
                T result = work.execute(db);
                db.commit();
                return result;
            } catch (SQLException | RuntimeException failure) {
                db.rollback();
                throw failure;
            }
        }
    }

    private int transact(Connection db, UUID actor, UUID target, String key, int delta, UUID request) throws SQLException {
        if (request != null) {
            try (var query = db.prepareStatement("SELECT actor,player,key_id,delta,result FROM crate_admin_receipt WHERE request_id=? FOR UPDATE")) {
                query.setBytes(1, bytes(request));
                try (var rows = query.executeQuery()) {
                    if (rows.next()) {
                        if (!java.util.Arrays.equals(rows.getBytes(1), bytes(actor))
                                || !java.util.Arrays.equals(rows.getBytes(2), bytes(target))
                                || !key.equals(rows.getString(3)) || delta != rows.getInt(4))
                            throw new SQLException("Request ID conflict");
                        return rows.getInt(5);
                    }
                }
            }
        }
        int next = change(db, target, key, delta);
        if (delta == 0) return next;
        try (var receipt = db.prepareStatement("INSERT INTO crate_admin_receipt(request_id,actor,player,key_id,delta,result) VALUES(?,?,?,?,?,?)")) {
            receipt.setBytes(1, bytes(request));
            receipt.setBytes(2, bytes(actor));
            receipt.setBytes(3, bytes(target));
            receipt.setString(4, key);
            receipt.setInt(5, delta);
            receipt.setLong(6, next);
            receipt.executeUpdate();
        }
        return next;
    }

    int change(Connection db, UUID target, String key, int delta) throws SQLException {
        try (var query = db.prepareStatement("SELECT key_id FROM virtual_key_catalog WHERE key_id=? LOCK IN SHARE MODE")) {
            query.setString(1, key);
            try (var rows = query.executeQuery()) {
                if (!rows.next()) throw new IllegalArgumentException("Unknown key");
            }
        }
        int balance = 0;
        try (var query = db.prepareStatement("SELECT quantity FROM virtual_key_balance WHERE player=? AND key_id=? FOR UPDATE")) {
            query.setBytes(1, bytes(target));
            query.setString(2, key);
            try (var rows = query.executeQuery()) {
                if (rows.next()) balance = rows.getInt(1);
            }
        }
        if (delta == 0) return balance;
        long next = (long) balance + delta;
        if (next < 0 || next > Integer.MAX_VALUE) throw new IllegalArgumentException("Balance outside range");
        String change = next == 0 ? "DELETE FROM virtual_key_balance WHERE player=? AND key_id=?"
            : "INSERT INTO virtual_key_balance(player,key_id,quantity) VALUES(?,?,?) ON DUPLICATE KEY UPDATE quantity=VALUES(quantity)";
        try (var update = db.prepareStatement(change)) {
            update.setBytes(1, bytes(target));
            update.setString(2, key);
            if (next != 0) update.setLong(3, next);
            if (update.executeUpdate() == 0) throw new SQLException("Balance conflict");
        }
        return (int) next;
    }
}
