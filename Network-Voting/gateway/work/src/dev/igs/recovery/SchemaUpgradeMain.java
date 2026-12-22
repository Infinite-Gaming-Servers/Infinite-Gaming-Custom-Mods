// SPDX-License-Identifier: GPL-3.0-only
package dev.igs.recovery;

import java.sql.*;
import java.util.Locale;

/** Owner-operated, scoped, additive transition only. Runtime services never invoke this class. */
public final class SchemaUpgradeMain {
    private SchemaUpgradeMain() {}
    public static void main(String[] a) {
        boolean apply=a.length==4 && "apply".equals(a[0]) && "--writers-stopped-backups-verified".equals(a[3]);
        if(!(apply || (a.length==3 && "check".equals(a[0])))) {
            System.err.println("Usage: SchemaUpgradeMain check ledger|realm <scope> OR apply ledger|realm <scope> --writers-stopped-backups-verified, with protected password on stdin."); System.exit(2);
        }
        try {
            var kind=SchemaContract.Kind.valueOf(a[1].toUpperCase(Locale.ROOT));
            var db=Maria.verifiedTls(System.getenv("VOTE_SCHEMA_ENDPOINT"),System.getenv("VOTE_SCHEMA_USER"),
                HoldStatusMain.password(),System.getenv("VOTE_SCHEMA_CA"));
            try(var c=Maria.open(db,kind.base.toArray(String[]::new))) {
                if(apply) try(var s=c.createStatement();var r=s.executeQuery("SELECT GET_LOCK(CONCAT('igs-vote-schema:',LEFT(SHA2(DATABASE(),256),40)),0)")) {
                    if(!r.next()||r.getInt(1)!=1) throw new SchemaContract.Refused("Another schema operation holds the guard.");
                }
                var state=SchemaContract.inspect(c,kind,a[2]);
                if(state==SchemaContract.State.CURRENT){System.out.println("CURRENT: exact known schema; no changes."); return;}
                if(!apply){System.out.println("PRIOR: validated previous schema; additive upgrade required.");System.exit(3);}
                String sql=SchemaContract.resource(kind.upgrade);
                String ddl=String.join("\n",sql.lines().filter(s->!s.startsWith("--")).toList()).strip();
                if(!ddl.startsWith("CREATE TABLE "+kind.extension+" (")||!ddl.endsWith(") ENGINE=InnoDB;") ||
                    ddl.indexOf(';')!=ddl.length()-1) throw new SQLException("Unsupported bundled migration.");
                // No IF NOT EXISTS, no DML and no destructive repair; re-verify instead of hiding drift.
                try(var s=c.createStatement()){s.execute("SET SESSION lock_wait_timeout=3");s.executeUpdate(ddl); }
                SchemaContract.requireCurrent(c,kind,a[2]); System.out.println("APPLIED: exact upgraded schema verified.");
            }
        } catch(SchemaContract.Refused e) {
            System.err.println("REFUSED: "+e.getMessage()+" No automatic repair.");System.exit(2);
        } catch(Exception e) {
            System.err.println("REFUSED: verify scope, schema shape, account, verified TLS and maintenance lock. No automatic repair. After an interruption run check again.");System.exit(2);
        }
    }
}
