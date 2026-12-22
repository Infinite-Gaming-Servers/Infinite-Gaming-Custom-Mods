package dev.igs.crates.preview;

import java.nio.ByteBuffer;
import java.sql.*;
import java.util.*;
import javax.sql.DataSource;
import dev.igs.recovery.Maria;
import dev.igs.crates.preview.NativeStockProjection.Image;

/** SELECT-only evidence about a settled first paid opening. Not a second quote or a permit. GPL-3.0-only. */
public final class PaidParentInspector {
    public enum Evidence { WITHHELD, MATCHED_AT_READ_ONLY }
    private final DataSource db;
    private PaidParentInspector(DataSource db){this.db=db;}
    public static PaidParentInspector verifiedLocal(int port,String password,String ca){
        if(port<1||port>65535)throw new IllegalArgumentException("Invalid qualification port");
        return new PaidParentInspector(Maria.verifiedTls("localhost:"+port+"/igs_slot_custody_qa","paid_parent_read",password,ca));
    }
    private static byte[] id(UUID u){return ByteBuffer.allocate(16).putLong(u.getMostSignificantBits()).putLong(u.getLeastSignificantBits()).array();}
    public Evidence inspect(ItemCurrencyPlan.Observation original,Image old,Image after,Image current,UUID next)throws SQLException{
        if(original==null||old==null||after==null||current==null||next==null)return Evidence.WITHHELD;
        var s=ItemCurrencyPlan.scopeOf(original);var basis=ItemCurrencyPlan.basisOf(original);
        if(next.equals(s.attempt())||!old.owner().equals(s.owner())||!after.owner().equals(s.owner())||
            !current.owner().equals(s.owner())||!s.stock().primary().equals(old.primary())||old.primary().equals(after.primary())||
            !after.primary().equals(current.primary())||!ItemCurrencyPlan.predecessorSlots(original).equals(old.inventory())||
            old.entityTags().stream().anyMatch(tag->tag.startsWith("igs.copied_open.")))return Evidence.WITHHELD;
        try(var c=db.getConnection()){
            c.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);c.setReadOnly(true);c.setAutoCommit(false);
            try{
                var reading=ItemCurrencyPlan.read(c,s).orElse(null);
                if(!ItemCurrencyPlan.matches(reading,original))return Evidence.WITHHELD;
                var f=reading.frozen();var tags=new HashSet<>(old.entityTags());tags.add("igs.copied_open."+f.binding());
                if(!tags.equals(after.entityTags())||!after.inventory().equals(f.projection()))return Evidence.WITHHELD;
                // For this scoped diagnostic, SQL authority is point-in-time only. We cannot reserve or settle.
                var sql="SELECT 1 FROM copied_open_hold h JOIN weighted_plan p USING(attempt,owner,binding) "+
                    "JOIN igs_slot_authority_qa.copied_open_observed o USING(attempt,owner,binding,prior_bytes) "+
                    "JOIN copied_open_receipt g USING(attempt,owner,binding,prior_bytes,after_bytes) "+
                    "JOIN igs_slot_authority_qa.copied_open_receipt a USING(attempt,owner,binding,prior_bytes,after_bytes) "+
                    "WHERE h.attempt=? AND h.owner=? AND h.binding=UNHEX(?) AND p.generation=1 AND h.mode='ITEM' AND h.digest=UNHEX(?) "+
                    "AND h.price_id=? AND h.material=? AND h.take_n=? AND h.before_n=? AND h.debit_slot=? AND h.award_slot=? "+
                    "AND h.reward_item=? AND h.reward_n=? AND h.prior_bytes=UNHEX(?) AND h.prior_slots=UNHEX(?) AND h.after_slots=UNHEX(?) "+
                    "AND o.after_bytes=UNHEX(?) AND h.realm=? AND h.epoch=? "+
                    "AND TIMESTAMPDIFF(MICROSECOND,g.recorded_at,CURRENT_TIMESTAMP(6))>=? "+
                    "AND TIMESTAMPDIFF(MICROSECOND,a.recorded_at,CURRENT_TIMESTAMP(6))>=? "+
                    "AND NOT EXISTS(SELECT 1 FROM copied_second_lineage l WHERE l.parent_id=h.attempt OR l.attempt=h.attempt) "+
                    "AND NOT EXISTS(SELECT 1 FROM weighted_plan other WHERE other.attempt=? OR (other.owner=h.owner AND other.generation<>1)) "+
                    "AND NOT EXISTS(SELECT 1 FROM mixed_intent i WHERE i.owner=h.owner) "+
                    "AND NOT EXISTS(SELECT 1 FROM virtual_open_attempt v WHERE v.player=h.owner) "+
                    "AND NOT EXISTS(SELECT 1 FROM slot_reservation z WHERE z.owner=h.owner) LOCK IN SHARE MODE";
                try(var q=c.prepareStatement(sql)){
                    int i=1;q.setBytes(i++,id(s.attempt()));q.setBytes(i++,id(s.owner()));q.setString(i++,f.binding());q.setString(i++,f.digest());
                    q.setString(i++,f.price().currency());q.setString(i++,f.price().material());q.setInt(i++,f.price().amount());q.setInt(i++,f.before());
                    q.setInt(i++,s.debit());q.setInt(i++,s.stock().slot());q.setString(i++,f.item());q.setInt(i++,f.quantity());q.setString(i++,old.primary());
                    q.setString(i++,old.inventory());q.setString(i++,after.inventory());q.setString(i++,after.primary());q.setString(i++,s.stock().realm());
                    q.setString(i++,s.stock().epoch());q.setLong(i++,basis.period()*1_000_000L);q.setLong(i++,basis.period()*1_000_000L);q.setBytes(i,id(next));
                    try(var r=q.executeQuery()){return r.next()&&!r.next()?Evidence.MATCHED_AT_READ_ONLY:Evidence.WITHHELD;}
                }
            }finally{c.rollback();}
        }
    }
}
