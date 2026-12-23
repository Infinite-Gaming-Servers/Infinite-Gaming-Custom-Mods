package dev.igs.crates.preview;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.util.*;

/** Every reservation is serialized with voting and staff changes on the same realm row. */
final class OpeningLedger {
    private final KeyLedger keys;
    OpeningLedger(KeyLedger keys) { this.keys = keys; }

    record Offer(String crate, String key, int amount, int cap, int seconds,
                 java.util.function.LongFunction<String> roll, Map<String,Integer> extras) {
        Offer(String crate, String key, int amount, int cap, int seconds, java.util.function.LongFunction<String> roll) {
            this(crate,key,amount,cap,seconds,roll,Map.of());
        }

        Offer {
            extras = Map.copyOf(extras);
            if (extras.size() > 3 || extras.containsKey(key) || (crate == null && !extras.isEmpty()))
                throw new IllegalArgumentException();
            extras.forEach((id,n) -> {
                if (!id.matches("[a-z][a-z0-9_-]{0,31}") || n < 1 || n > 64) throw new IllegalArgumentException();
            });
        }

        String operation(UUID voucher) {
            if (crate == null) return "withdraw/" + key;
            String original = "open/" + crate + "/" + key + "/" + amount + "/" + voucher;
            if (extras.isEmpty()) return original;
            String canonical = original + "/" + new TreeMap<>(extras);
            try {
                var digest = java.security.MessageDigest.getInstance("SHA-256");
                return "compound/" + HexFormat.of().formatHex(digest.digest(canonical.getBytes(StandardCharsets.US_ASCII)));
            } catch (java.security.NoSuchAlgorithmException impossible) {
                throw new IllegalStateException(impossible);
            }
        }
    }
    record Result(UUID request, String state, String outcome) {}

    private static byte[] bytes(UUID id) { return KeyLedger.bytes(id); }
    private static UUID uuid(byte[] data) {
        var b = ByteBuffer.wrap(data);
        return new UUID(b.getLong(), b.getLong());
    }

    Result reserve(UUID owner, UUID request, Offer offer, UUID voucher) throws SQLException {
        boolean issue = offer.crate() == null;
        if (offer.amount() < 1 || offer.cap() < 0 || offer.seconds() < 0
                || !offer.key().matches("[a-z][a-z0-9_-]{0,31}")
                || (issue && (voucher != null || offer.amount() != 1))
                || (voucher != null && offer.amount() != 1)) throw new IllegalArgumentException();
        String operation = offer.operation(voucher);
        return keys.transaction(db -> {
            try (var q = db.prepareStatement("SELECT player,operation,state,outcome FROM crate_order WHERE request_id=? FOR UPDATE")) {
                q.setBytes(1, bytes(request));
                try (var rows = q.executeQuery()) {
                    if (rows.next()) {
                        if (!Arrays.equals(rows.getBytes(1), bytes(owner)) || !operation.equals(rows.getString(2)))
                            throw new IllegalArgumentException("Conflicting request");
                        return new Result(request, rows.getString(3), rows.getString(4));
                    }
                }
            }
            long total = 0;
            if (!issue) {
                int used = 0;
                try (var q = db.prepareStatement("SELECT total,IF(expires IS NULL OR expires>=UTC_TIMESTAMP(6),used_count,0) FROM crate_progress WHERE player=? AND crate=? FOR UPDATE")) {
                    q.setBytes(1, bytes(owner));
                    q.setString(2, offer.crate());
                    try (var rows = q.executeQuery()) {
                        if (rows.next()) {
                            total = rows.getLong(1);
                            used = rows.getInt(2);
                        }
                    }
                }
                int limit = offer.cap() > 0 ? offer.cap() : offer.seconds() > 0 ? 1 : 0;
                if (limit > 0 && used >= limit) throw new IllegalArgumentException("Opening limit");
                try (var q = db.prepareStatement("INSERT INTO crate_progress(player,crate,total,used_count,expires) "
                        + "VALUES(?,?,?,?,TIMESTAMPADD(SECOND,NULLIF(?,0),UTC_TIMESTAMP(6))) "
                        + "ON DUPLICATE KEY UPDATE total=VALUES(total),used_count=VALUES(used_count),"
                        + "expires=IF(VALUES(used_count)=1,VALUES(expires),expires)")) {
                    q.setBytes(1, bytes(owner));
                    q.setString(2, offer.crate());
                    q.setLong(3, Math.incrementExact(total));
                    q.setInt(4, limit == 0 ? 0 : used + 1);
                    q.setInt(5, offer.seconds());
                    q.executeUpdate();
                }
            }
            if (voucher == null) keys.change(db, owner, offer.key(), -offer.amount());
            for (var fee : new TreeMap<>(offer.extras()).entrySet())
                keys.change(db, owner, fee.getKey(), -fee.getValue());
            UUID serial = issue ? UUID.randomUUID() : voucher;
            String outcome = issue ? "voucher/" + offer.key() + "/" + serial : offer.roll().apply(total + 1);
            if (outcome.isBlank() || outcome.length() > 4096 || !StandardCharsets.US_ASCII.newEncoder().canEncode(outcome))
                throw new IllegalArgumentException("Invalid outcome");
            try (var q = db.prepareStatement("INSERT INTO crate_order(request_id,player,operation,crate,outcome,created_at) VALUES(?,?,?,?,?,UTC_TIMESTAMP(6))")) {
                q.setBytes(1, bytes(request));
                q.setBytes(2, bytes(owner));
                q.setString(3, operation);
                q.setString(4, offer.crate());
                q.setString(5, outcome);
                q.executeUpdate();
            }
            if (serial != null) {
                try (var q = db.prepareStatement(issue
                        ? "INSERT INTO crate_voucher(issued_by,serial,owner,key_id) VALUES(?,?,?,?)"
                        : "UPDATE crate_voucher SET spent_by=? WHERE serial=? AND owner=? AND key_id=? AND spent_by IS NULL")) {
                    q.setBytes(1, bytes(request));
                    q.setBytes(2, bytes(serial));
                    q.setBytes(3, bytes(owner));
                    q.setString(4, offer.key());
                    if (q.executeUpdate() != 1) throw new IllegalArgumentException("Unavailable voucher");
                }
            }
            return new Result(request, "READY", outcome);
        });
    }

    List<Result> inbox(UUID player) throws SQLException {
        return keys.transaction(db -> {
            var entries = new ArrayList<Result>();
            try (var q = db.prepareStatement("SELECT request_id,state,outcome FROM crate_order WHERE player=? AND state<>'DELIVERED' ORDER BY created_at LIMIT 10")) {
                q.setBytes(1, bytes(player));
                try (var rows = q.executeQuery()) {
                    while (rows.next()) entries.add(new Result(uuid(rows.getBytes(1)), rows.getString(2), rows.getString(3)));
                }
            }
            return entries;
        });
    }

    Result begin(UUID player, UUID request, UUID attempt) throws SQLException {
        prepare(player,request,attempt);
        return dispatch(player,request,attempt);
    }

    void prepare(UUID player, UUID request, UUID attempt) throws SQLException {
        keys.transaction(db -> {
            try (var q = db.prepareStatement("UPDATE crate_order SET state='RESERVED',attempt=? WHERE request_id=? AND player=? AND state='READY'")) {
                q.setBytes(1,bytes(attempt));
                q.setBytes(2,bytes(request));
                q.setBytes(3,bytes(player));
                if (q.executeUpdate() != 1) throw new IllegalArgumentException("Not ready");
            }
            return null;
        });
    }

    // A recovered reservation cannot dispatch later. Never infer non-delivery from an absent tag.
    int recover(UUID player, Set<UUID> receipts) throws SQLException {
        return keys.transaction(db -> {
            int recovered;
            try (var q = db.prepareStatement("UPDATE crate_order SET state='READY',attempt=NULL WHERE player=? AND state='RESERVED'")) {
                q.setBytes(1,bytes(player));
                recovered = q.executeUpdate();
            }
            try (var q = db.prepareStatement("UPDATE crate_order SET state='DELIVERED' WHERE player=? AND state='ISSUING' AND attempt=?")) {
                q.setBytes(1,bytes(player));
                for (UUID receipt : receipts) {
                    q.setBytes(2,bytes(receipt));
                    recovered += q.executeUpdate();
                }
            }
            return recovered;
        });
    }

    Result dispatch(UUID player, UUID request, UUID attempt) throws SQLException {
        return keys.transaction(db -> {
            try (var q = db.prepareStatement("UPDATE crate_order SET state='ISSUING' WHERE attempt=? AND request_id=? AND player=? AND state='RESERVED'")) {
                q.setBytes(1, bytes(attempt));
                q.setBytes(2, bytes(request));
                q.setBytes(3, bytes(player));
                if (q.executeUpdate() != 1) throw new IllegalArgumentException("Not ready");
            }
            try (var q = db.prepareStatement("SELECT outcome FROM crate_order WHERE request_id=?")) {
                q.setBytes(1, bytes(request));
                try (var rows = q.executeQuery()) {
                    if (!rows.next()) throw new SQLException("Missing outcome");
                    return new Result(request, "ISSUING", rows.getString(1));
                }
            }
        });
    }

    void finish(UUID player, UUID request, UUID attempt, boolean delivered) throws SQLException {
        keys.transaction(db -> {
            try (var q = db.prepareStatement("UPDATE crate_order SET state=? WHERE request_id=? AND player=? AND state='ISSUING' AND attempt=?")) {
                q.setString(1, delivered ? "DELIVERED" : "READY");
                q.setBytes(2, bytes(request));
                q.setBytes(3, bytes(player));
                q.setBytes(4, bytes(attempt));
                if (q.executeUpdate() != 1) throw new IllegalArgumentException("Stale attempt");
            }
            return null;
        });
    }
}
