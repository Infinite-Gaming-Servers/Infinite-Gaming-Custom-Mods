package dev.igs.recovery;

import java.nio.ByteBuffer;
import java.sql.*;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;

/** Durable queue primitives. Transport/authentication and identity lookup are outside this slice. */
public final class VoteLedger {
    public record Lease(UUID deliveryId, String keyId, int amount, UUID token) {}
    public enum Ack { CONFIRMED, REPLAY, REFUSED }
    private final DataSource db;
    private final String network;

    public VoteLedger(DataSource db, String network) {
        this.db = Objects.requireNonNull(db);
        this.network = CrateStore.requireToken(network, 64);
    }

    /** Only for an upstream-authenticated input and independently verified player identity. */
    public UUID enqueue(String service, String account, long votedAtMs, UUID player,
                        String knownDestination, String keyId, int amount) throws SQLException {
        CrateStore.requireToken(service,64);
        CrateStore.requireToken(knownDestination,64);
        CrateKeyId.require(keyId);
        if (account == null || !account.matches("[A-Za-z0-9_]{1,32}") || votedAtMs <= 0 || amount <= 0) {
            throw new IllegalArgumentException("Invalid normalized vote");
        }
        String normalized = account.toLowerCase(Locale.ROOT);
        return tx(c -> {
            try (PreparedStatement p = c.prepareStatement(
                    "SELECT id,player FROM vote_delivery WHERE service=? AND account=? AND voted_at_ms=?")) {
                p.setString(1,service); p.setString(2,normalized); p.setLong(3,votedAtMs);
                try (ResultSet r = p.executeQuery()) {
                    if (r.next()) {
                        if (!java.util.Arrays.equals(r.getBytes(2),CrateStore.uuid(player))) {
                            throw new SQLException("Original vote belongs to another player");
                        }
                        return id(r.getBytes(1));
                    }
                }
            }
            UUID deliveryId = UUID.randomUUID();
            try (PreparedStatement p = c.prepareStatement(
                    "INSERT INTO vote_delivery(id,service,account,voted_at_ms,player,destination,key_id,quantity) VALUES(?,?,?,?,?,?,?,?)")) {
                p.setBytes(1,CrateStore.uuid(deliveryId)); p.setString(2,service); p.setString(3,normalized);
                p.setLong(4,votedAtMs); p.setBytes(5,CrateStore.uuid(player)); p.setString(6,knownDestination);
                p.setString(7,keyId); p.setInt(8,amount); p.executeUpdate();
            }
            return deliveryId;
        });
    }

    /** Destination is a server-side authenticated identity, never a player-supplied route. */
    public Optional<Lease> lease(UUID player, String destination, int seconds) throws SQLException {
        CrateStore.requireToken(destination,64);
        if (seconds < 1 || seconds > 120) throw new IllegalArgumentException("Invalid lease duration");
        return tx(true, c -> {
            UUID delivery;
            String key;
            int count;
            try (PreparedStatement p = c.prepareStatement(
                    "SELECT id,key_id,quantity FROM vote_delivery WHERE player=? AND destination=? AND delivered_at IS NULL "
                    + "AND NOT EXISTS (SELECT 1 FROM vote_key_hold h WHERE h.delivery_id=vote_delivery.id) "
                    + "AND (lease_until IS NULL OR lease_until <= UTC_TIMESTAMP(6)) ORDER BY voted_at_ms,id LIMIT 1")) {
                p.setBytes(1,CrateStore.uuid(player)); p.setString(2,destination);
                try (ResultSet r = p.executeQuery()) {
                    if (!r.next()) return Optional.empty();
                    delivery = id(r.getBytes(1)); key = r.getString(2); count = r.getInt(3);
                }
            }
            UUID token = UUID.randomUUID();
            try (PreparedStatement p = c.prepareStatement(
                    "UPDATE vote_delivery SET lease_token=?,lease_until=TIMESTAMPADD(SECOND,?,UTC_TIMESTAMP(6)) WHERE id=?")) {
                p.setBytes(1,CrateStore.uuid(token)); p.setInt(2,seconds); p.setBytes(3,CrateStore.uuid(delivery));
                if (p.executeUpdate() != 1) throw new SQLException("Lease target changed");
            }
            return Optional.of(new Lease(delivery,key,count,token));
        });
    }

    enum HoldReason { UNSUPPORTED_ID, MISSING_CATALOGUE_KEY, RECEIPT_CONFLICT }

    /** Immutable once written. A stale worker cannot hold a successor grant or stop another realm. */
    boolean hold(UUID delivery, UUID token, String destination, HoldReason reason) throws SQLException {
        CrateStore.requireToken(destination,64);
        Objects.requireNonNull(reason);
        return tx(true, c -> {
            try (var p=c.prepareStatement(
                    "INSERT INTO vote_key_hold(delivery_id,reason) SELECT id,? FROM vote_delivery "
                    + "WHERE id=? AND lease_token=? AND destination=? AND delivered_at IS NULL "
                    + "AND lease_until>UTC_TIMESTAMP(6) "
                    + "AND NOT EXISTS (SELECT 1 FROM vote_key_hold h WHERE h.delivery_id=vote_delivery.id)")) {
                p.setString(1,reason.name());p.setBytes(2,CrateStore.uuid(delivery));
                p.setBytes(3,CrateStore.uuid(token));p.setString(4,destination);
                return p.executeUpdate()==1;
            }
        });
    }

    public Ack acknowledge(UUID delivery, UUID token, String destination) throws SQLException {
        CrateStore.requireToken(destination,64);
        return tx(true,c -> {
            try (PreparedStatement p = c.prepareStatement(
                    "UPDATE vote_delivery SET delivered_at=UTC_TIMESTAMP(6) "
                    + "WHERE id=? AND lease_token=? AND destination=? AND delivered_at IS NULL AND lease_until > UTC_TIMESTAMP(6) "
                    + "AND NOT EXISTS (SELECT 1 FROM vote_key_hold h WHERE h.delivery_id=vote_delivery.id)")) {
                p.setBytes(1,CrateStore.uuid(delivery)); p.setBytes(2,CrateStore.uuid(token)); p.setString(3,destination);
                if (p.executeUpdate() == 1) return Ack.CONFIRMED;
            }
            try (PreparedStatement p = c.prepareStatement(
                    "SELECT 1 FROM vote_delivery WHERE id=? AND lease_token=? AND destination=? AND delivered_at IS NOT NULL")) {
                p.setBytes(1,CrateStore.uuid(delivery)); p.setBytes(2,CrateStore.uuid(token)); p.setString(3,destination);
                try (ResultSet r = p.executeQuery()) { return r.next() ? Ack.REPLAY : Ack.REFUSED; }
            }
        });
    }

    public void verifyReady() throws SQLException {
        tx(false,c -> { SchemaContract.requireCurrent(c,SchemaContract.Kind.LEDGER,network); return null; });
    }

    public void verifyClaimReady() throws SQLException {
        tx(true,c -> { SchemaContract.requireCurrent(c,SchemaContract.Kind.LEDGER,network);
            // Permission checks use an empty result: no receipt, lease, row or trigger is created.
            try(var s=c.createStatement()) {
                s.executeUpdate("INSERT INTO vote_key_hold(delivery_id,reason) SELECT id,'RECEIPT_CONFLICT' FROM vote_delivery WHERE FALSE");
            }
            return null;
        });
    }

    @FunctionalInterface private interface Work<T> { T apply(Connection c) throws SQLException; }
    private <T> T tx(Work<T> w) throws SQLException {
        return tx(false,w);
    }
    private <T> T tx(boolean claiming, Work<T> w) throws SQLException {
        String[] tables = claiming ? new String[]{"vote_scope","vote_delivery","vote_key_hold"} : new String[]{"vote_scope","vote_delivery"};
        try (Connection c = Maria.open(db,tables)) {
            c.setAutoCommit(false);
            try {
                try (PreparedStatement p = c.prepareStatement("SELECT network FROM vote_scope WHERE singleton=1 FOR UPDATE");
                     ResultSet r = p.executeQuery()) {
                    if (!r.next() || !network.equals(r.getString(1))) throw new SQLException("Wrong or unprovisioned Votifier scope");
                }
                T result = w.apply(c);
                c.commit();
                return result;
            } catch (SQLException | RuntimeException e) {
                Maria.rollback(c,e);
                throw e;
            }
        }
    }

    private static UUID id(byte[] b) {
        ByteBuffer in = ByteBuffer.wrap(b);
        return new UUID(in.getLong(),in.getLong());
    }
}
