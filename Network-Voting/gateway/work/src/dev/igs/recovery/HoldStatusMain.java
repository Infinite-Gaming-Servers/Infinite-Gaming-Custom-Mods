// SPDX-License-Identifier: GPL-3.0-only
package dev.igs.recovery;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.EnumMap;
import javax.sql.DataSource;

/** Operator-only aggregate report. Reads neither player identities nor key or delivery IDs. */
public final class HoldStatusMain {
    private HoldStatusMain() {}
    static final class ScopeMismatch extends SQLException {
        private static final long serialVersionUID = 1L;
    }

    static EnumMap<VoteLedger.HoldReason,Long> counts(DataSource reader,String network) throws SQLException {
        CrateStore.requireToken(network,64);
        try (var c=Maria.open(reader,"vote_scope","vote_key_hold")) {
            c.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            try(var scope=c.createStatement()) { scope.execute("SET TRANSACTION READ ONLY"); }
            c.setAutoCommit(false);
            try {
                try(var q=c.prepareStatement("SELECT network FROM vote_scope WHERE singleton=1");
                    var r=q.executeQuery()) {
                    if(!r.next() || !network.equals(r.getString(1))) throw new ScopeMismatch();
                }
                var totals=new EnumMap<VoteLedger.HoldReason,Long>(VoteLedger.HoldReason.class);
                for(var reason:VoteLedger.HoldReason.values()) totals.put(reason,0L);
                try(var q=c.prepareStatement("SELECT reason,COUNT(*) FROM vote_key_hold GROUP BY reason");
                    var r=q.executeQuery()) {
                    while(r.next()) {
                        var reason=VoteLedger.HoldReason.valueOf(r.getString(1));
                        totals.put(reason,r.getLong(2));
                    }
                }
                c.rollback();
                return totals;
            } catch(SQLException|RuntimeException e) { Maria.rollback(c,e); throw e; }
        }
    }

    private static String password() throws IOException {
        if (System.console()!=null) throw new IOException("Use protected input redirection");
        byte[] bytes=System.in.readNBytes(4097);
        try {
            int n=bytes.length;
            if(n>4096) throw new IOException("Invalid password input");
            if(n>0 && bytes[n-1]=='\n') n--;
            if(n>0 && bytes[n-1]=='\r') n--;
            for(int i=0;i<n;i++) if(bytes[i]=='\r'||bytes[i]=='\n'||bytes[i]==0) throw new IOException("Invalid password input");
            if(n==0) throw new IOException("Missing password");
            return StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes,0,n)).toString();
        } finally { Arrays.fill(bytes,(byte)0); }
    }

    public static void main(String[] args) {
        if(args.length!=1) {
            System.err.println("Usage: HoldStatusMain <expected-network> < protected-password-file");System.exit(2);
        }
        try {
            var data=Maria.verifiedTls(System.getenv("VOTE_HEALTH_ENDPOINT"),System.getenv("VOTE_HEALTH_USER"),
                password(),System.getenv("VOTE_HEALTH_CA"));
            var states=counts(data,args[0]);
            for(var reason:VoteLedger.HoldReason.values()) System.out.println(reason.name()+"="+states.get(reason));
            if(states.values().stream().anyMatch(n->n>0)) System.exit(3);
        } catch(ScopeMismatch wrong) {
            System.err.println("UNKNOWN: the configured database does not match the expected network.");System.exit(2);
        } catch(Exception e) {
            System.err.println("UNKNOWN: check the read-only account, verified TLS, migration and connection.");System.exit(2);
        }
    }
}
