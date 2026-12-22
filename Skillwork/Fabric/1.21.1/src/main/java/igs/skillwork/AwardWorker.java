// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

import java.sql.SQLException;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;
import java.util.function.LongConsumer;
import java.util.function.Consumer;
import java.util.UUID;

/** A single operation owner. None of its methods wait for the database. */
final class AwardWorker implements AutoCloseable {
    interface Ledger extends AutoCloseable {
        long revision() throws SQLException;
        XpStore.Result award(long revision, XpStore.Award award) throws SQLException;
        long balance(UUID player, XpStore.Skill skill) throws SQLException;
        default boolean availableDig(GigaDrill.Kind kind)throws SQLException{return false;}
        default GigaDrill.Result awardDirt(long revision,XpStore.Award a,GigaDrill.Request request)throws SQLException{
            return new GigaDrill.Result(award(revision,a),GigaDrill.Grant.NONE);
        }
        default boolean availableSmelting()throws SQLException{return false;}
        default void registerCook(Smelting.At t,int roll)throws SQLException{throw new SQLException("Smelting disabled");}
        default Smelting.Claim claimCook(Smelting.At t)throws SQLException{return Smelting.Claim.DENIED;}
        default boolean availableTaming()throws SQLException{return false;}
        default boolean availableRepair()throws SQLException{return false;}
        default void registerRepair(UUID issue,UUID owner)throws SQLException{throw new SQLException("Repair disabled");}
        default boolean repairIssued(UUID issue,UUID owner)throws SQLException{return false;}
        @Override void close() throws SQLException;
    }
    @FunctionalInterface interface Opener { Ledger open() throws SQLException; }

    private final AtomicBoolean stopping = new AtomicBoolean();
    private final ThreadPoolExecutor thread;
    private final Consumer<Exception> failure;
    private volatile boolean ready,smeltingReady,repairReady,tamingReady,gigaReady,superReady;
    private Ledger store;
    private long revision;

    AwardWorker(Opener open, Consumer<Exception> failure, int capacity) {
        this.failure = failure;
        thread = new ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(capacity), r -> {
                    Thread t = new Thread(r, "Skillwork-MariaDB");
                    t.setDaemon(true);
                    return t;
                }, new ThreadPoolExecutor.AbortPolicy());
        thread.execute(() -> {
            if (stopping.get()) return;
            try {
                store = open.open();
                revision = store.revision();
                smeltingReady=Smelting.ENABLED&&store.availableSmelting();
                repairReady=RepairObservation.ENABLED&&store.availableRepair();
                tamingReady=TamingObservation.ENABLED&&store.availableTaming();
                gigaReady=GigaDrill.ENABLED&&store.availableDig(GigaDrill.Kind.DIRT);
                superReady=GigaDrill.SUPER&&store.availableDig(GigaDrill.Kind.COAL);
                ready = !stopping.get();
            } catch (SQLException | RuntimeException e) { fence(e); }
        });
    }

    boolean isReady() { return ready && !stopping.get(); }

    boolean smeltingReady(){return isReady()&&smeltingReady;}
    @FunctionalInterface private interface SmeltWork{void execute()throws SQLException;}
    private boolean smelt(SmeltWork op){
        if(!smeltingReady())return false;
        try{
            thread.execute(()->{
                if(!smeltingReady())return;
                try{op.execute();}catch(SQLException|RuntimeException e){fence(e);}
            });
            return true;
        }catch(RejectedExecutionException e){return false;}
    }
    boolean registerCook(Smelting.At t,int roll){return smelt(()->store.registerCook(t,roll));}
    boolean claimCook(Smelting.At t,Consumer<Smelting.Claim> observer){
        return smelt(()->{
            var result=store.claimCook(t);
            if(result.granted()&&smeltingReady())observer.accept(result);
        });
    }

    boolean gigaReady(){return digReady(GigaDrill.Kind.DIRT);}
    boolean digReady(GigaDrill.Kind kind){
        return isReady()&&(kind==GigaDrill.Kind.DIRT?gigaReady:superReady);
    }
    boolean tamingReady(){return isReady()&&tamingReady;}
    boolean repairReady(){return isReady()&&repairReady;}
    private boolean repair(SmeltWork op){
        if(!repairReady())return false;
        try{
            thread.execute(()->{
                if(!repairReady())return;
                try{op.execute();}catch(SQLException|RuntimeException e){fence(e);}
            });
            return true;
        }catch(RejectedExecutionException e){return false;}
    }
    boolean registerRepair(UUID id,UUID player){return repair(()->store.registerRepair(id,player));}
    boolean claimRepair(UUID id,XpStore.Award a){
        return repair(()->{
            if(!store.repairIssued(id,a.player()))return;
            var result=store.award(revision,a);
            if(result.outcome()==XpStore.Outcome.STALE){fence(new SQLException("Revision changed","40001"));return;}
            revision=result.revision();
        });
    }
    boolean submit(XpStore.Award award, BiConsumer<XpStore.Award, XpStore.Result> observer) {
        if (!isReady()) return false;
        try {
            thread.execute(() -> {
                if (!isReady()) return;
                try {
                    var result = store.award(revision, award);
                    if (result.outcome() == XpStore.Outcome.STALE) {
                        fence(new SQLException("Revision changed", "40001"));
                        return;
                    }
                    revision = result.revision();
                    // Another player can legitimately break the same already credited position.
                    // A conflicting receipt awards nothing and is expected under this once-per-position policy.
                    if (result.outcome() == XpStore.Outcome.CONFLICT) return;
                    if (isReady()) observer.accept(award, result);
                } catch (SQLException | RuntimeException e) { fence(e); }
            });
            return true;
        } catch (RejectedExecutionException fullOrClosed) { return false; }
    }

    @FunctionalInterface interface DirtCompletion{void accept(long xp,XpStore.Outcome outcome,GigaDrill.Grant grant);}
    boolean submitArchaeology(XpStore.Award base,GigaDrill.Request request,DirtCompletion completed){
        if(!isReady())return false;
        try {
            thread.execute(()->{
                if(!isReady())return;
                try{
                    var dirt=store.awardDirt(revision,base,request!=null&&digReady(request.kind())?request:null);
                    var result=dirt.state();
                    if(result.outcome()==XpStore.Outcome.STALE){fence(new SQLException("Revision changed","40001"));return;}
                    revision=result.revision();
                    if(!isReady())return;
                    completed.accept(result.outcome()==XpStore.Outcome.APPLIED?store.balance(base.player(),base.skill()):0L,result.outcome(),dirt.grant());
                }catch(SQLException|RuntimeException e){fence(e);}
            });
            return true;
        }catch(RejectedExecutionException full){return false;}
    }

    boolean balance(UUID player, XpStore.Skill skill, LongConsumer observer) {
        if (!isReady()) return false;
        try {
            thread.execute(() -> {
                if (!isReady()) return;
                try {
                    long value = store.balance(player, skill);
                    if (isReady()) observer.accept(value);
                } catch (SQLException | RuntimeException e) { fence(e); }
            });
            return true;
        } catch (RejectedExecutionException fullOrClosed) { return false; }
    }

    private void fence(Exception cause) {
        ready = false;
        thread.getQueue().clear();
        closeStore();
        if (!stopping.get()) failure.accept(cause);
    }

    private void closeStore() {
        if (store != null) {
            try { store.close(); } catch (SQLException ignored) { /* fail closed */ }
            store = null;
        }
    }

    @Override public void close() {
        if (!stopping.compareAndSet(false, true)) return;
        ready = false;
        thread.getQueue().clear();
        try { thread.execute(this::closeStore); } catch (RejectedExecutionException ignored) { }
        thread.shutdown();
    }
}
