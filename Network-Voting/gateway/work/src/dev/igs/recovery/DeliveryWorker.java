package dev.igs.recovery;

import java.sql.SQLException;
import java.util.Objects;
import java.util.UUID;

/** Internal bridge service. Caller must authenticate the world and verify the player's current UUID. */
public final class DeliveryWorker {
    public enum Result { EMPTY, DELIVERED, RETRY, CONFLICT }
    private final VoteLedger ledger;
    private final CrateStore world;
    private final String destination;

    public DeliveryWorker(VoteLedger ledger, CrateStore world, String destination) {
        this.ledger = Objects.requireNonNull(ledger);
        this.world = Objects.requireNonNull(world);
        this.destination = CrateStore.requireToken(destination,64);
        if (!world.configuredRealm().equals(this.destination)) {
            throw new IllegalArgumentException("Worker destination must equal the Crates realm");
        }
    }

    /** Configuration only; no caller request can select or override this destination. */
    public String realm() { return destination; }

    public Result deliverOne(UUID player, int leaseSeconds) throws SQLException {
        var acquired = ledger.lease(player,destination,leaseSeconds);
        if (acquired.isEmpty()) return Result.EMPTY;
        var lease = acquired.orElseThrow();
        var grant = world.grantVirtualKeyOnce(lease.deliveryId().toString(),player,lease.keyId(),lease.amount());
        var reason = switch (grant) {
            case GRANTED, REPLAY -> (VoteLedger.HoldReason)null;
            case UNSUPPORTED_KEY -> VoteLedger.HoldReason.UNSUPPORTED_ID;
            case MISSING_CATALOGUE_KEY -> VoteLedger.HoldReason.MISSING_CATALOGUE_KEY;
            case DELIVERY_CONFLICT -> VoteLedger.HoldReason.RECEIPT_CONFLICT;
        };
        if (reason!=null) return ledger.hold(lease.deliveryId(),lease.token(),destination,reason) ? Result.CONFLICT : Result.RETRY;
        var ack = ledger.acknowledge(lease.deliveryId(),lease.token(),destination);
        return ack == VoteLedger.Ack.REFUSED ? Result.RETRY : Result.DELIVERED;
    }
}
