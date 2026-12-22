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
import java.util.Map;
import java.util.UUID;

/** A single operation owner. None of its methods wait for the database. */
final class AwardWorker implements AutoCloseable {
    interface Ledger extends AutoCloseable {
        default boolean availableGiga()throws SQLException{return false;}
        default GigaDrill.Result awardDirt(long revision,XpStore.Award a,GigaDrill.Request request)throws SQLException{
            return new GigaDrill.Result(award(revision,a),GigaDrill.Grant.NONE);
        }
        long revision() throws SQLException;
        XpStore.Result award(long revision, XpStore.Award award) throws SQLException;
        long balance(UUID player, XpStore.Skill skill) throws SQLException;
        default Map<XpStore.Skill, Long> balances(UUID player) throws SQLException {
            throw new SQLException("Owner profile is unavailable");
        }
        @Override void close() throws SQLException;
    }
    @FunctionalInterface interface Opener { Ledger open() throws SQLException; }

    private final AtomicBoolean stopping = new AtomicBoolean();
    private final ThreadPoolExecutor thread;
    private final Consumer<Exception> failure;
    private volatile boolean ready,gigaReady;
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
                gigaReady=GigaDrill.ENABLED&&GigaDrill.MIN_LEVEL<=1000&&store.availableGiga();
                ready = !stopping.get();
            } catch (SQLException | RuntimeException e) { fence(e); }
        });
    }

    boolean gigaReady(){return gigaReady&&isReady();}
    boolean isReady() { return ready && !stopping.get(); }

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
                    var dirt=store.awardDirt(revision,base,gigaReady()?request:null);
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

    boolean profile(UUID player, Consumer<Map<XpStore.Skill, Long>> observer) {
        if (!isReady()) return false;
        try {
            thread.execute(() -> {
                if (!isReady()) return;
                try {
                    var rows = store.balances(player);
                    if (isReady()) observer.accept(rows);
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
