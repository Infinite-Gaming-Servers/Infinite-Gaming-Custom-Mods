package dev.igs.recovery;

import java.io.*;
import java.sql.*;
import java.util.*;
import javax.sql.DataSource;
import net.minecraft.*;
import net.minecraft.server.MinecraftServer;
import dev.igs.recovery.mixin.StockSaverAccess;
import static dev.igs.recovery.MixedCustodyProof.*;

/** Scoped synthetic QA authority, not a login, universal inventory barrier, or deployable opening path. */
final class StockCustody {
    private static final String TICKET=AUTH+"stock_ticket", RELEASE=AUTH+"stock_release", EXIT=AUTH+"stock_exit_seen";
    static final int HANDOFF_SLOT=11, ORDINARY_SLOT=12;
    private static Session current;
    private enum Phase{HOLD,WRITE_ONCE,READBACK_PENDING,RELEASED}
    record Ticket(Observation origin,UUID oldSession,UUID nextSession,String planned){
        Ticket{
            Objects.requireNonNull(origin);Objects.requireNonNull(oldSession);Objects.requireNonNull(nextSession);
            if(oldSession.equals(nextSession)||planned==null||!planned.matches("[a-f0-9]{64}")
                ||planned.equals(origin.primary())||planned.equals(origin.backup())||!SyntheticOwner.OWNER.equals(origin.quote().owner()))
                throw new IllegalArgumentException("Invalid synthetic stock custody ticket");
        }
    }
    static final class Approval {
        private final Ticket ticket;
        private Approval(Ticket ticket){this.ticket=ticket;}
    }
    static final class Released {
        private final Ticket ticket;
        private Released(Ticket ticket){this.ticket=ticket;}
    }
    static final class Readback {
        private final Ticket ticket;
        private Readback(Ticket ticket){this.ticket=ticket;}
    }
    record Exit(Ticket ticket,String hash){
        Exit{
            if(hash==null||!hash.matches("[a-f0-9]{64}")||hash.equals(ticket.planned())
                ||hash.equals(ticket.origin().primary())||hash.equals(ticket.origin().backup()))
                throw new IllegalArgumentException("Invalid ordinary successor");
        }
    }
    static final class Session {
        final MinecraftServer s;
        final class_3222 old, fresh;
        final class_1661 inventory;
        final Ticket ticket;
        Phase phase=Phase.HOLD;
        boolean armed,entered;
        private Session(MinecraftServer s,class_3222 old,class_3222 fresh,Ticket ticket){
            this.s=s;this.old=old;this.fresh=fresh;this.ticket=ticket;this.inventory=fresh.method_31548();
        }
        private StockSaverAccess manager(){return (StockSaverAccess)s.method_3760();}
    }
    private StockCustody(){}
    static NativeMixedWitness.Image memory(MinecraftServer s,class_3222 p)throws Exception{
        var out=new ByteArrayOutputStream();
        class_2507.method_10634(p.method_5647(new class_2487()),out);
        return NativeMixedWitness.parse(s,out.toByteArray());
    }
    private static boolean match(NativeMixedWitness.Pair pair,String primary,String backup){
        return primary.equals(pair.primary().hash())&&backup.equals(pair.old().hash());
    }
    static boolean samePair(MinecraftServer s,String primary,String backup,boolean force)throws Exception{
        return match(NativeMixedWitness.paired(s,force),primary,backup);
    }
    private static boolean noOpeningChange(NativeMixedWitness.Image a,NativeMixedWitness.Image b,int changed,int count){
        var src=new TreeMap<>(a.inventory());var dst=new TreeMap<>(b.inventory());
        var x=dst.remove(changed);
        return src.get(changed)==null&&x!=null&&src.equals(dst)&&x.method_10550("count")==count
            &&x.method_10558("id").equals(class_7923.field_41178.method_10221(class_1802.field_8118).toString())
            &&x.method_10541().equals(Set.of("Slot","id","count"));
    }
    static boolean stockSuccessor(NativeMixedWitness.Pair pair,int changed,int count){
        return noOpeningChange(pair.old(),pair.primary(),changed,count);
    }
    static Ticket ticket(MinecraftServer s,class_3222 old,class_3222 fresh,Observation origin,UUID originSession,UUID successor)throws Exception {
        if(current!=null||MixedFreeze.held()||old==fresh||!SyntheticOwner.exact(s,old)||!SyntheticOwner.exact(s,fresh))throw new IOException("No exact detached handoff objects");
        var pair=NativeMixedWitness.paired(s,true);
        if(!origin.equals(NativeMixedWitness.exact(pair,origin.quote()))||!memory(s,old).inventory().equals(pair.primary().inventory())
           ||!memory(s,fresh).inventory().equals(pair.primary().inventory()))throw new IOException("No exact prior paired custody inventory");
        fresh.method_31548().method_5447(HANDOFF_SLOT,new class_1799(class_1802.field_8118,2));
        var expected=memory(s,fresh);
        if(!noOpeningChange(pair.primary(),expected,HANDOFF_SLOT,2))throw new IOException("Unapproved planned stock transition");
        var value=new Ticket(origin,originSession,successor,expected.hash());
        current=new Session(s,old,fresh,value);
        return value;
    }
    static Session candidate(){return current;}
    static boolean exactRegistry(Session c){
        if(c==null||current!=c||!SyntheticOwner.detachedShape(c.s,c.fresh)||c.fresh.method_31548()!=c.inventory)return false;
        var manager=c.s.method_3760();
        var players=manager.method_14571();
        return manager.method_14602(SyntheticOwner.OWNER)==c.fresh
            &&players.size()==1&&players.getFirst()==c.fresh;
    }
    interface Action {void run()throws Exception;}
    // Only a synchronous GameTest frame, intentionally not a fake connection/authentication or a player join.
    static void fixtureRegistry(Session c,Action action)throws Exception{
        if(c==null||current!=c||!SyntheticOwner.exact(c.s,c.fresh))throw new IllegalStateException("Synthetic registry frame outside exact GameTest");
        var m=c.manager();
        var map=m.igs$fixturePlayerMap();var list=m.igs$fixturePlayerList();
        if(!map.isEmpty()||!list.isEmpty())throw new IllegalStateException("Synthetic registry fixture requires no players");
        map.put(SyntheticOwner.OWNER,c.fresh);list.add(c.fresh);
        try{
            if(!exactRegistry(c))throw new IllegalStateException("Split native synthetic registry");
            action.run();
        }finally{
            boolean intact=map.remove(SyntheticOwner.OWNER,c.fresh)&&list.remove(c.fresh);
            if(!intact||!map.isEmpty()||!list.isEmpty())throw new IllegalStateException("Foreign native registry state during synthetic teardown");
        }
    }
    static void injectMapMismatch(Session c,class_3222 other,Action check)throws Exception{
        if(other==c.fresh||!exactRegistry(c))throw new IllegalStateException("No exact mismatch fixture");
        var m=c.manager().igs$fixturePlayerMap();
        m.put(SyntheticOwner.OWNER,other);
        try{check.run();}finally{m.put(SyntheticOwner.OWNER,c.fresh);}
    }
    static boolean tryApprove(Session c,Approval a)throws Exception {
        if(!exactRegistry(c)||c.phase!=Phase.HOLD||a==null||!c.ticket.equals(a.ticket))return false;
        var o=c.ticket.origin();
        if(!samePair(c.s,o.primary(),o.backup(),true)||!c.ticket.planned().equals(memory(c.s,c.fresh).hash()))return false;
        c.phase=Phase.WRITE_ONCE;
        return true;
    }
    static Optional<Readback> singleStockSave(Session c)throws Exception {
        if(!exactRegistry(c)||c.phase!=Phase.WRITE_ONCE||c.armed||c.entered)return Optional.empty();
        c.armed=true;
        try{c.s.method_3760().method_14617();}finally{c.armed=false;c.phase=Phase.READBACK_PENDING;}
        // Reaching the native save is not proof; require exact forced native output and predecessor.
        var pair=NativeMixedWitness.paired(c.s,true);
        return c.entered&&match(pair,c.ticket.planned(),c.ticket.origin().primary())&&stockSuccessor(pair,HANDOFF_SLOT,2)
            ?Optional.of(new Readback(c.ticket)):Optional.empty();
    }
    static boolean permitHead(class_29 handler,class_1657 p){
        var c=current;
        if(c==null||c.fresh!=p||!exactRegistry(c)||c.manager().igs$fixtureSaveHandler()!=handler)return false;
        if(c.phase==Phase.RELEASED)return true; // Original stock behavior for this exact registry owner in the disposable frame.
        if(c.phase!=Phase.WRITE_ONCE||!c.armed||c.entered)return false;
        try{
            var o=c.ticket.origin();
            if(!o.equals(NativeMixedWitness.exact(NativeMixedWitness.paired(c.s,false),o.quote()))
                ||!c.ticket.planned().equals(memory(c.s,c.fresh).hash()))return false;
            c.entered=true;return true;
        }catch(Exception fail){return false;}
    }
    static boolean tryRelease(Session c,Released r)throws Exception {
        if(!exactRegistry(c)||c.phase!=Phase.READBACK_PENDING||r==null||!c.ticket.equals(r.ticket)||!c.entered)return false;
        var pair=NativeMixedWitness.paired(c.s,true);
        if(!match(pair,c.ticket.planned(),c.ticket.origin().primary())||!stockSuccessor(pair,HANDOFF_SLOT,2)
            ||!c.ticket.planned().equals(memory(c.s,c.fresh).hash()))return false;
        c.phase=Phase.RELEASED;return true;
    }
    static Exit ordinarySave(Session c)throws Exception {
        if(!exactRegistry(c)||c.phase!=Phase.RELEASED)throw new IOException("No verified safe return to stock registry");
        var b=NativeMixedWitness.paired(c.s,false);
        if(!match(b,c.ticket.planned(),c.ticket.origin().primary()))throw new IOException("Ordinary fixture basis missing");
        c.fresh.method_31548().method_5447(ORDINARY_SLOT,new class_1799(class_1802.field_8118,3));
        var p=memory(c.s,c.fresh);
        c.s.method_3760().method_14617(); // Unarmed, vanilla registered saveAllPlayerData.
        var files=NativeMixedWitness.paired(c.s,true);
        if(!match(files,p.hash(),c.ticket.planned())||!stockSuccessor(files,ORDINARY_SLOT,3))
            throw new IOException("Stock save swallowed or produced a nonmatching ordinary transition");
        return new Exit(c.ticket,p.hash());
    }
    private static int binds(PreparedStatement p,Ticket t)throws SQLException{
        var o=t.origin();
        p.setBytes(1,id(o.quote().attempt()));p.setString(2,o.quote().binding());p.setString(3,o.primary());p.setString(4,o.backup());
        p.setBytes(5,id(t.oldSession()));p.setBytes(6,id(t.nextSession()));p.setString(7,t.planned());return 8;
    }
    private static final String FIELDS="attempt,binding,root_primary,root_backup,old_session,next_session,planned";
    private static final String VALUES="?,UNHEX(?),UNHEX(?),UNHEX(?),?,?,UNHEX(?)";
    private static final String EXACT="attempt=? AND binding=UNHEX(?) AND root_primary=UNHEX(?) AND root_backup=UNHEX(?)"
        +" AND old_session=? AND next_session=? AND planned=UNHEX(?)";
    private static boolean readRow(DataSource reader,String table,Ticket t)throws SQLException{
        try(var c=reader.getConnection();var p=c.prepareStatement("SELECT attempt FROM "+table+" WHERE "+EXACT)){
            binds(p,t);try(var rs=p.executeQuery()){return rs.next()&&!rs.next();}
        }
    }
    static Optional<Approval> approved(DataSource recorder,Ticket t)throws SQLException{
        return readRow(recorder,TICKET,t)?Optional.of(new Approval(t)):Optional.empty();
    }
    static Optional<Released> released(DataSource recorder,Ticket t)throws SQLException{
        return readRow(recorder,RELEASE,t)?Optional.of(new Released(t)):Optional.empty();
    }
    private static boolean store(DataSource authority,String table,Ticket t)throws SQLException{
        try(var c=authority.getConnection();var p=c.prepareStatement("INSERT INTO "+table+"("+FIELDS+") VALUES("+VALUES+")")){
            binds(p,t);return p.executeUpdate()==1;
        }
    }
    static boolean approve(DataSource authority,Ticket t)throws SQLException{return store(authority,TICKET,t);}
    static boolean confirmRelease(DataSource authority,Readback verified)throws SQLException{return store(authority,RELEASE,verified.ticket);}
    static boolean storeExit(DataSource authority,Exit e)throws SQLException{
        try(var c=authority.getConnection();var p=c.prepareStatement("INSERT INTO "+EXIT+"("+FIELDS+",exit_primary) VALUES("+VALUES+",UNHEX(?))")){
            p.setString(binds(p,e.ticket()),e.hash());return p.executeUpdate()==1;
        }
    }
    static Optional<Exit> readExit(DataSource reader,Observation orig)throws SQLException{
        try(var c=reader.getConnection();var p=c.prepareStatement("SELECT HEX(old_session),HEX(next_session),LOWER(HEX(planned)),LOWER(HEX(exit_primary)) FROM "+EXIT
                +" WHERE attempt=? AND binding=UNHEX(?) AND root_primary=UNHEX(?) AND root_backup=UNHEX(?)")){
            p.setBytes(1,id(orig.quote().attempt()));p.setString(2,orig.quote().binding());p.setString(3,orig.primary());p.setString(4,orig.backup());
            try(var r=p.executeQuery()){
                if(!r.next())return Optional.empty();
                var a=java.nio.ByteBuffer.wrap(HexFormat.of().parseHex(r.getString(1)));
                var b=java.nio.ByteBuffer.wrap(HexFormat.of().parseHex(r.getString(2)));
                return Optional.of(new Exit(new Ticket(orig,new UUID(a.getLong(),a.getLong()),new UUID(b.getLong(),b.getLong()),r.getString(3)),r.getString(4)));
            }
        }
    }
}
