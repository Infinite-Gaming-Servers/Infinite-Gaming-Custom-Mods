package dev.igs.recovery;

import java.util.UUID;

public final class RestartChecks {
    private RestartChecks() {}
    public static void main(String[] args) throws Exception {
        String endpoint = "localhost:" + args[0] + "/";
        var store = Maria.verifiedTls(endpoint+"keys_prod","fixture_keys",System.getenv("FIX_KEYS"),args[1]);
        var ledger = Maria.verifiedTls(endpoint+"votes_prod","fixture_votes",System.getenv("FIX_VOTES"),args[1]);
        var keys = new CrateStore(store,"target");
        var queue = new VoteLedger(ledger,"igs");
        UUID player = UUID.fromString("c74d521e-0d08-450c-a07b-061e5f2463a7");
        UUID vote = queue.enqueue("site","restartplayer",2050,player,"realm-a","normal",3);
        var lease = queue.lease(player,"realm-a",1).orElseThrow();
        if (!lease.deliveryId().equals(vote)) throw new AssertionError("Unexpected recovered vote");
        var result = keys.grantVirtualKeyOnce(vote.toString(),player,"normal",3);
        if (args[2].equals("before")) {
            if (result != CrateStore.KeyGrant.GRANTED) throw new AssertionError("Missing initial durable grant");
            System.out.println("PASS 27 durable grant and pending acknowledgement before daemon interruption");
        } else {
            if (!vote.toString().equals(args[2])) throw new AssertionError("Delivery identity changed on disk");
            if (result != CrateStore.KeyGrant.REPLAY) throw new AssertionError("Second key grant detected");
            if (LiveChecks.number(store,"SELECT SUM(quantity) FROM virtual_key_balance") != 9) {
                throw new AssertionError("Incorrect combined vote key balance");
            }
            if (queue.acknowledge(vote,lease.token(),"realm-a") != VoteLedger.Ack.CONFIRMED) {
                throw new AssertionError("Missing restart acknowledgement");
            }
            System.out.println("PASS 28 actual daemon and JVM restart retained ID and exactly one credit");
        }
        System.out.println(vote);
    }
}
