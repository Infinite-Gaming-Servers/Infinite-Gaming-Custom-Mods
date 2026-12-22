package dev.igs.recovery;

import java.nio.ByteBuffer;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Objects;
import java.util.UUID;
import javax.sql.DataSource;

/** MariaDB-only virtual vote keys. A realm uses a dedicated pre-provisioned schema. */
public final class CrateStore {
    public enum KeyGrant { GRANTED, REPLAY, DELIVERY_CONFLICT, UNSUPPORTED_KEY, MISSING_CATALOGUE_KEY }

    private final DataSource db;
    private final String realm;
    public CrateStore(DataSource db, String realm) {
        this.db = Objects.requireNonNull(db);
        this.realm = requireToken(realm, 64);
    }

    public KeyGrant grantVirtualKeyOnce(String deliveryId, UUID player, String keyId, int amount) throws SQLException {
        requireToken(deliveryId, 128);
        requireToken(keyId, 64);
        if (amount < 1) throw new IllegalArgumentException("Expected a positive amount");
        byte[] owner = uuid(player);
        try (Connection c = Maria.open(db, "crate_realm", "virtual_key_catalog", "virtual_key_balance", "vote_key_receipt", "vote_missing_key_fence")) {
            c.setAutoCommit(false);
            try {
                requireRealm(c, true);
                // Both this refusal and a successful receipt are serialized by the same realm row.
                // If a lease expires or either process restarts, later workers must see the same outcome.
                try (var q=c.prepareStatement("SELECT f.player,f.key_id,f.quantity,"
                        + "EXISTS(SELECT 1 FROM vote_key_receipt r WHERE r.delivery_id=f.delivery_id) "
                        + "FROM vote_missing_key_fence f WHERE f.delivery_id=?")) {
                    q.setString(1,deliveryId);
                    try (var row=q.executeQuery()) {
                        if (row.next()) {
                            boolean same=java.util.Arrays.equals(owner,row.getBytes(1)) && keyId.equals(row.getString(2))
                                && amount==row.getInt(3) && !row.getBoolean(4);
                            c.rollback();
                            return same ? KeyGrant.MISSING_CATALOGUE_KEY : KeyGrant.DELIVERY_CONFLICT;
                        }
                    }
                }
                try (PreparedStatement q = c.prepareStatement(
                        "SELECT player,key_id,quantity FROM vote_key_receipt WHERE delivery_id=?")) {
                    q.setString(1, deliveryId);
                    try (ResultSet r = q.executeQuery()) {
                        if (r.next()) {
                            boolean exact = java.util.Arrays.equals(r.getBytes(1), owner)
                                    && keyId.equals(r.getString(2)) && amount == r.getInt(3);
                            c.rollback();
                            return exact ? KeyGrant.REPLAY : KeyGrant.DELIVERY_CONFLICT;
                        }
                    }
                }
                // Pre-contract receipts may already represent a durable grant. Only their exact
                // replay can ACK. An unissued legacy denomination must never mint or be renamed.
                if (!CrateKeyId.accepts(keyId)) {
                    c.rollback();
                    return KeyGrant.UNSUPPORTED_KEY;
                }
                // Only an authoritative query in the pinned realm can classify a missing key.
                // Connection, access and other SQL failures remain transient and never create holds.
                try (var q=c.prepareStatement("SELECT key_id FROM virtual_key_catalog WHERE key_id=? LOCK IN SHARE MODE")) {
                    q.setString(1,keyId);
                    try (var row=q.executeQuery()) {
                        if (!row.next()) {
                            try (var fence=c.prepareStatement("INSERT INTO vote_missing_key_fence(delivery_id,player,key_id,quantity) VALUES(?,?,?,?)")) {
                                fence.setString(1,deliveryId);fence.setBytes(2,owner);fence.setString(3,keyId);fence.setInt(4,amount);
                                if (fence.executeUpdate()!=1) throw new SQLException("Missing-key fence was not stored");
                            }
                            c.commit();return KeyGrant.MISSING_CATALOGUE_KEY;
                        }
                    }
                }
                try (PreparedStatement q = c.prepareStatement(
                        "INSERT INTO vote_key_receipt(delivery_id,player,key_id,quantity) VALUES(?,?,?,?)")) {
                    q.setString(1, deliveryId);
                    q.setBytes(2, owner);
                    q.setString(3, keyId);
                    q.setInt(4, amount);
                    q.executeUpdate();
                }
                // A single realm lock serializes every grant. Protect identifiers with column-only
                // UPDATE(quantity) and separate INSERT rights, never ON DUPLICATE KEY UPDATE.
                int changed;
                try (PreparedStatement q = c.prepareStatement(
                        "UPDATE virtual_key_balance SET quantity=quantity+? WHERE player=? AND key_id=?")) {
                    q.setInt(1, amount);
                    q.setBytes(2, owner);
                    q.setString(3, keyId);
                    changed = q.executeUpdate();
                }
                if (changed == 0) {
                    try (PreparedStatement q = c.prepareStatement(
                            "INSERT INTO virtual_key_balance(player,key_id,quantity) VALUES(?,?,?)")) {
                        q.setBytes(1, owner);
                        q.setString(2, keyId);
                        q.setInt(3, amount);
                        if (q.executeUpdate() != 1) throw new SQLException("Balance insert did not apply");
                    }
                } else if (changed != 1) {
                    throw new SQLException("Balance update affected an unexpected row count");
                }
                c.commit();
                return KeyGrant.GRANTED;
            } catch (SQLException | RuntimeException e) {
                Maria.rollback(c,e);
                throw e;
            }
        }
    }

    public void verifyReady() throws SQLException {
        try (Connection c = Maria.open(db, "crate_realm", "virtual_key_catalog", "virtual_key_balance", "vote_key_receipt", "vote_missing_key_fence")) {
            requireRealm(c, false);
            SchemaContract.requireCurrent(c,SchemaContract.Kind.REALM,realm);
            try(var s=c.createStatement()) {
                s.executeUpdate("INSERT INTO vote_missing_key_fence(delivery_id,player,key_id,quantity) SELECT delivery_id,player,key_id,quantity FROM vote_key_receipt WHERE FALSE");
            }
        }
    }

    private void requireRealm(Connection c, boolean lock) throws SQLException {
        // All grant writers lock the realm sentinel before checking receipts or balances.
        try (PreparedStatement q = c.prepareStatement("SELECT realm FROM crate_realm WHERE singleton=1"
                + (lock ? " FOR UPDATE" : ""));
             ResultSet r = q.executeQuery()) {
            if (!r.next() || !realm.equals(r.getString(1))) throw new SQLException("Wrong or unprovisioned Crates realm");
        }
    }

    String configuredRealm() { return realm; }

    static byte[] uuid(UUID u) {
        Objects.requireNonNull(u);
        return ByteBuffer.allocate(16).putLong(u.getMostSignificantBits()).putLong(u.getLeastSignificantBits()).array();
    }

    static String requireToken(String s, int max) {
        if (s == null || s.length() < 1 || s.length() > max || !s.matches("[A-Za-z0-9][A-Za-z0-9._:-]*")) {
            throw new IllegalArgumentException("Invalid identifier");
        }
        return s;
    }
}
