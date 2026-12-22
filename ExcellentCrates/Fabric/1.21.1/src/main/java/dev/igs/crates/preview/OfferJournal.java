package dev.igs.crates.preview;

import java.nio.ByteBuffer;
import java.sql.*;
import java.util.*;
import java.util.function.DoubleSupplier;
import dev.igs.crates.preview.ConfiguredOffer.ServerRoll;
import dev.igs.crates.preview.ConfiguredOffer.QuoteBasis;

/**
 * Typed witness for a previously inserted held plan, in its caller-owned MariaDB transaction.
 * Does not acquire connections, commit transactions, debit, register commands, or deliver.
 */
public final class OfferJournal {
    private OfferJournal(){}
    public record Identity(String crate,String key){
        public Identity{if(!valid(crate)||!valid(key))throw new IllegalArgumentException("Invalid crate/key identity");}
        private static boolean valid(String x){return x!=null&&x.matches("[a-z][a-z0-9_-]{0,31}");}
    }
    public record Terms(Identity identity,String digest,String reward,String rarity,String item,int quantity,int cap,int seconds){}
    private static byte[] bytes(UUID u){return ByteBuffer.allocate(16).putLong(u.getMostSignificantBits()).putLong(u.getLeastSignificantBits()).array();}
    private static void transaction(Connection c)throws SQLException{
        if(c.getAutoCommit())throw new SQLException("Held-plan terms require caller-owned transaction");
    }
    /** A held observation bound to one database connection, owner and attempt. Never a fulfillment permit. */
    public static final class HeldDraw {
        private final Connection connection;private final Savepoint marker;private final UUID owner,attempt;private final ServerRoll roll;private boolean appended;
        private HeldDraw(Connection c,UUID o,UUID a,ServerRoll r)throws SQLException{
            connection=c;owner=o;attempt=a;roll=r;
            // The connector reuses Connection objects. A marker disappears on commit/rollback.
            marker=c.setSavepoint("igs_offer_"+UUID.randomUUID().toString().replace("-",""));
        }
        public ConfiguredOffer.Option selected(){return roll.selected();}
        private synchronized ServerRoll claim(Connection c,UUID o,UUID a)throws SQLException{
            if(c!=connection||!owner.equals(o)||!attempt.equals(a)||appended)throw new SQLException("Wrong or consumed held draw");
            appended=true;c.releaseSavepoint(marker);return roll;
        }
    }
    /** Only this public entry selects an outcome. The caller does not choose a reward, slot, or RNG. */
    public static Optional<HeldDraw> selectHeld(Connection c,UUID owner,UUID attempt,Identity expected,QuoteBasis basis)throws SQLException{
        return selectHeld(c,owner,attempt,expected,basis,java.util.concurrent.ThreadLocalRandom.current()::nextDouble);
    }
    /** The caller holds its scope/owner lock and has already checked prior intents and limits.
     * One SQL statement observes the exact reviewed offer and its own key's protected credit.
     * This is neither a reservation of that credit nor evidence of a signed-in player.
     */
    static Optional<HeldDraw> selectHeld(Connection c,UUID owner,UUID attempt,Identity expected,QuoteBasis basis,DoubleSupplier draws)throws SQLException{
        transaction(c);
        if(owner==null||attempt==null||expected==null||basis==null||draws==null||!basis.crate().equals(expected.crate())
                 ||!basis.key().equals(expected.key()))return Optional.empty();
        try(var s=c.prepareStatement("SELECT quantity FROM copied_offer_authority WHERE owner=? AND key_id=? AND digest=UNHEX(?) LOCK IN SHARE MODE")){
            s.setBytes(1,bytes(owner));s.setString(2,expected.key());s.setString(3,basis.digest());
            try(var r=s.executeQuery()){if(!r.next()||r.getLong(1)<1||r.next())return Optional.empty();}
        }
        return Optional.of(new HeldDraw(c,owner,attempt,basis.roll(draws)));
    }
    /** One immutable row per attempt. The FK to the exact plan binding belongs to this same transaction. */
    public static void append(Connection c,UUID attempt,UUID owner,String binding,HeldDraw decision)throws SQLException{
        transaction(c);
        if(binding==null||!binding.matches("[0-9a-f]{64}"))throw new IllegalArgumentException("Invalid plan binding");
        var roll=decision.claim(c,owner,attempt);var b=roll.basis();var x=roll.selected();
        try(var s=c.prepareStatement("INSERT INTO copied_offer_terms(attempt,owner,binding,crate_id,key_id,price,digest,reward,rarity,item,quantity,cap,seconds) VALUES(?,?,UNHEX(?),?,?,1,UNHEX(?),?,?,?,?,?,?)")){
            s.setBytes(1,bytes(attempt));s.setBytes(2,bytes(owner));s.setString(3,binding);s.setString(4,b.crate());s.setString(5,b.key());
            s.setString(6,b.digest());s.setString(7,x.id());s.setString(8,x.rarity());s.setString(9,x.item());s.setInt(10,x.quantity());
            s.setInt(11,b.cap());s.setInt(12,b.period());if(s.executeUpdate()!=1)throw new SQLException("Failed to pin source terms");
        }
    }
    public static Optional<Terms> find(Connection c,UUID attempt,UUID owner,String binding)throws SQLException{
        transaction(c);
        try(var s=c.prepareStatement("SELECT crate_id,key_id,price,LOWER(HEX(digest)),reward,rarity,item,quantity,cap,seconds FROM copied_offer_terms WHERE attempt=? AND owner=? AND binding=UNHEX(?) LOCK IN SHARE MODE")){
            s.setBytes(1,bytes(attempt));s.setBytes(2,bytes(owner));s.setString(3,binding);try(var r=s.executeQuery()){
                if(!r.next())return Optional.empty();if(r.getInt(3)!=1)throw new SQLException("Unsupported recorded price");
                return Optional.of(new Terms(new Identity(r.getString(1),r.getString(2)),r.getString(4),r.getString(5),r.getString(6),
                    r.getString(7),r.getInt(8),r.getInt(9),r.getInt(10)));
            }
        }
    }
}
