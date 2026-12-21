package dev.igs.recovery;

import dev.igs.recovery.bridge.BackendClient;
import java.net.URI;
import java.nio.file.Path;
import java.util.UUID;

public final class BridgeCliChecks {
    private BridgeCliChecks() {}
    public static void main(String[] args) throws Exception {
        var scope=Maria.verifiedTls("localhost:"+args[0]+"/votes_prod","fixture_votes",System.getenv("FIX_VOTES"),args[2]);
        var keys=Maria.verifiedTls("localhost:"+args[0]+"/keys_prod","fixture_keys",System.getenv("FIX_KEYS"),args[2]);
        var p=UUID.fromString("b6569511-8ae6-4037-8e86-7362992b2134");
        var l=new VoteLedger(scope,"igs");
        l.enqueue("site","CliTestPlayer",1987,p,"target","normal",1);
        long total=LiveChecks.number(keys,"SELECT COALESCE(SUM(quantity),0) FROM virtual_key_balance");
        var c=new BackendClient(URI.create("https://localhost:"+args[1]),
            BridgeChecks.context(Path.of(args[3]),"allowed",System.getenv("FIX_TLS_PASS").toCharArray()));
        if(c.deliver(p)!=BackendClient.Result.DELIVERED || c.deliver(p)!=BackendClient.Result.EMPTY
                || LiveChecks.number(keys,"SELECT COALESCE(SUM(quantity),0) FROM virtual_key_balance")!=total+1) {
            throw new AssertionError("BridgeMain exact delivery and replay");
        }
        System.out.println("PASS C1 standalone bridge process grants and acknowledges once");
    }
}
