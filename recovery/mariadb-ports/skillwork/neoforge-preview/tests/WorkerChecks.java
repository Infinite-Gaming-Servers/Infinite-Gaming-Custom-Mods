// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

import java.sql.SQLException;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public final class WorkerChecks {
    private static int passed;
    private static void check(boolean fact, String name) {
        if (!fact) throw new AssertionError(name);
        System.out.println("PASS " + name);
        passed++;
    }
    private static void await(CountDownLatch latch) {
        try { if (!latch.await(4, TimeUnit.SECONDS)) throw new AssertionError("Timed out"); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new AssertionError(e); }
    }
    private static void ready(AwardWorker worker) throws InterruptedException {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(4);
        while (!worker.isReady() && System.nanoTime() < end) Thread.sleep(1);
        if (!worker.isReady()) throw new AssertionError("Writer did not become ready");
    }
    private static XpStore.Award award() {
        return new XpStore.Award(UUID.randomUUID(), UUID.randomUUID(), XpStore.Skill.MINING, 50);
    }
    public static void main(String[] args) throws Exception {
        check(MiningRules.eligible(true,true,false,true,false,true) == 50, "eligible native mining combination");
        check(MiningRules.eligible(false,true,false,true,false,true) == 0, "non-ore denied");
        check(MiningRules.eligible(true,false,false,true,false,true) == 0, "non-survival denied");
        check(MiningRules.eligible(true,true,true,true,false,true) == 0, "automation fake player denied");
        check(MiningRules.eligible(true,true,false,false,false,true) == 0, "incorrect tool denied");
        check(MiningRules.eligible(true,true,false,true,true,true) == 0, "placed or unknown block denied");
        check(MiningRules.eligible(true,true,false,true,false,false) == 0, "unaccepted native drop denied");

        var opens = new CountDownLatch(1);
        var inSql = new CountDownLatch(1);
        var permit = new CountDownLatch(1);
        var confirmations = new CountDownLatch(2);
        var successfulClose = new CountDownLatch(1);
        var confirmed = new AtomicInteger();
        var wrongThread = new AtomicBoolean();
        var caller = Thread.currentThread();
        var calls = new AtomicInteger();
        var failure = new CountDownLatch(1);
        AwardWorker worker = new AwardWorker(() -> {
            await(opens);
            return new AwardWorker.Ledger() {
                public long revision() { return 17; }
                public XpStore.Result award(long revision, XpStore.Award a) {
                    if (Thread.currentThread() == caller) wrongThread.set(true);
                    int n = calls.getAndIncrement();
                    if (revision != 17 + n) throw new AssertionError("non-FIFO revision");
                    if (n == 0) { inSql.countDown(); await(permit); }
                    return new XpStore.Result(XpStore.Outcome.APPLIED, revision + 1);
                }
                public long balance(UUID player, XpStore.Skill skill) { return calls.get(); }
                public void close() {
                    if (Thread.currentThread() == caller) wrongThread.set(true);
                    successfulClose.countDown();
                }
            };
        }, failureReason -> failure.countDown(), 1);
        check(!worker.submit(award(), (a,r) -> {}), "unopened writer rejects awards");
        opens.countDown();
        ready(worker);
        check(worker.submit(award(), (a,r) -> { confirmed.incrementAndGet(); confirmations.countDown(); }),
                "nonblocking initial enqueue");
        await(inSql);
        check(confirmed.get() == 0, "no success while datastore commit is blocked");
        check(worker.submit(award(), (a,r) -> { confirmed.incrementAndGet(); confirmations.countDown(); }),
                "one bounded pending award admitted");
        check(!worker.submit(award(), (a,r) -> {}), "overflow refused without blocking");
        permit.countDown();
        await(confirmations);
        check(confirmed.get() == 2 && calls.get() == 2, "two FIFO durable acknowledgements only");
        var balanceRead = new CountDownLatch(1);
        var balance = new AtomicInteger(-1);
        check(worker.balance(UUID.randomUUID(), XpStore.Skill.MINING, x -> {
            balance.set(Math.toIntExact(x)); balanceRead.countDown();
        }), "balance request admitted on the same off-thread queue");
        await(balanceRead);
        check(balance.get() == 2, "queued balance reflects earlier confirmed awards");
        worker.close();
        await(successfulClose);
        check(!wrongThread.get(), "ledger calls and close stay off caller thread");
        check(!worker.submit(award(), (a,r) -> {}), "stopped writer never accepts new awards");
        check(failure.getCount() == 1, "clean stop is not logged as a failure");

        var broken = new CountDownLatch(1);
        var faulted = new AwardWorker(() -> new AwardWorker.Ledger() {
            public long revision() { return 0; }
            public XpStore.Result award(long r, XpStore.Award a) throws SQLException { throw new SQLException("fixture"); }
            public long balance(UUID player, XpStore.Skill skill) { return 0; }
            public void close() {}
        }, failureReason -> broken.countDown(), 3);
        ready(faulted);
        int n = confirmed.get();
        check(faulted.submit(award(), (a,r) -> confirmed.incrementAndGet()), "faulting attempt entered queue");
        await(broken);
        check(n == confirmed.get(), "SQL failure exposed no award");
        check(!faulted.submit(award(), (a,r) -> {}), "SQL fault permanently fences this live writer");
        faulted.close();
        System.out.println(passed + " checks passed; worker tests use a deterministic ledger double");
    }
}
