package dev.igs.recovery;

import java.sql.*;
import java.util.*;
import javax.sql.DataSource;
import static dev.igs.recovery.MixedCustodyProof.*;
import static dev.igs.recovery.WeightedPolicy.*;
import dev.igs.recovery.NativeOfferPlanner.Request;

/** SELECT-only observation of the fixed gold/normal first-generation qualification lane. Never returns a permit. */
public final class HeldStockReader {
    private final DataSource data;
    private HeldStockReader(DataSource d){data=d;}
    public static HeldStockReader verifiedLocal(int port,String password,String ca){
        if(port<1||port>65535)throw new IllegalArgumentException("Invalid port");
        return new HeldStockReader(Maria.verifiedTls("localhost:"+port+"/igs_slot_custody_qa","offer_reader",password,ca));
    }
    public static final class Observed {
        private final Request request;private final NativeOfferPlanner.Terms terms;private final boolean current;
        private Observed(Request r,Pin p,boolean ok){request=r;terms=new NativeOfferPlanner.Terms(p.digest(),p.name(),p.tier(),p.item(),p.quantity(),p.kind().amount(),p.kind().seconds(),p.chosen());current=ok;}
        public Request request(){return request;} public NativeOfferPlanner.Terms terms(){return terms;}
        public String realm(){return REALM;} public String epoch(){return EPOCH;}
        public boolean reviewedAtRead(){return current;}
    }
    public Optional<Observed> inspect(Request r)throws SQLException{
        Objects.requireNonNull(r);
        var q=new Quote(r.owner(),r.attempt(),r.lease(),Mode.FREE_VIRTUAL,1,null,null,r.awardSlot(),0,r.primary(),r.otherSlots(),null);
        try(var c=Maria.open(data,"weighted_plan","virtual_key_balance","mixed_intent","virtual_open_attempt","slot_reservation")){
            c.setReadOnly(true);c.setAutoCommit(false);
            String sql="SELECT LOWER(HEX(p.scope_hash)),p.pin,LOWER(HEX(p.binding)),LOWER(HEX(cat.digest)),"+
                "EXISTS(SELECT 1 FROM "+AUTH+"weight_identity w WHERE w.owner=p.owner),"+
                "EXISTS(SELECT 1 FROM virtual_key_balance b WHERE b.player=p.owner AND b.key_id='normal' AND b.quantity>0),"+
                "EXISTS(SELECT 1 FROM crate_realm r JOIN crate_world_epoch e USING(singleton) JOIN "+AUTH+"gate_epoch g USING(singleton) WHERE r.singleton=1 AND r.realm=? AND e.epoch=? AND g.realm=r.realm AND g.epoch=e.epoch AND g.active=1),"+
                "NOT EXISTS(SELECT 1 FROM mixed_intent i WHERE i.owner=p.owner),NOT EXISTS(SELECT 1 FROM virtual_open_attempt o WHERE o.player=p.owner),NOT EXISTS(SELECT 1 FROM slot_reservation z WHERE z.owner=p.owner) "+
                "FROM weighted_plan p LEFT JOIN "+AUTH+"weight_catalog cat ON cat.singleton=1 WHERE p.owner=? AND p.attempt=? AND p.generation=1";
            try(var s=c.prepareStatement(sql)){
                s.setString(1,REALM);s.setString(2,EPOCH);s.setBytes(3,id(q.owner()));s.setBytes(4,id(q.attempt()));
                try(var row=s.executeQuery()){
                    if(!row.next()||!q.scopeHash().equals(row.getString(1)))return Optional.empty();
                    var pin=Pin.parse(row.getString(2));
                    if(!q.with(pin).binding().equals(row.getString(3))||pin.daily().active()||!pin.before().equals(EMPTY)||pin.previousDue()!=0)throw new SQLException("Invalid first-generation held plan");
                    boolean current=pin.digest().equals(row.getString(4));
                    for(int n=5;n<=10;n++)current&=row.getBoolean(n);
                    return Optional.of(new Observed(r,pin,current));
                }
            }finally{c.rollback();}
        }
    }
}
