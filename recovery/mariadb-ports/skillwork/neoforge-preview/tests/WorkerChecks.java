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
        var coal = GatheringCatalog.block("minecraft:coal_ore");
        check(GatheringCatalog.eligible(coal,true,false,true,false,true) == 400, "pinned eligible coal amount");
        check(GatheringCatalog.eligible(null,true,false,true,false,true) == 0, "unknown block denied");
        check(GatheringCatalog.eligible(coal,false,false,true,false,true) == 0, "non-survival denied");
        check(GatheringCatalog.eligible(coal,true,true,true,false,true) == 0, "automation fake player denied");
        check(GatheringCatalog.eligible(coal,true,false,false,false,true) == 0, "incorrect tool denied");
        check(GatheringCatalog.eligible(coal,true,false,true,true,true) == 0, "placed or unknown block denied");
        check(GatheringCatalog.eligible(coal,true,false,true,false,false) == 0, "unaccepted native drop denied");
        var wood = GatheringCatalog.block("minecraft:cherry_log");
        check(wood.xp() == 105 && wood.tool() == GatheringCatalog.Tool.AXE, "pinned cherry log and axe gate");
        var soil = GatheringCatalog.block("minecraft:rooted_dirt");
        check(soil.xp() == 60 && soil.tool() == GatheringCatalog.Tool.SHOVEL, "pinned rooted dirt and shovel gate");
        var flower = GatheringCatalog.block("minecraft:allium");
        check(flower.xp() == 300 && flower.skill() == XpStore.Skill.HERBALISM, "pinned allium amount");
        check(GatheringCatalog.block("minecraft:wheat") == null, "unproven repeatable crop withheld");
        check(GatheringCatalog.block("minecraft:oak_leaves") == null && GatheringCatalog.block("other:oak_log") == null,
                "unknown mods and leaf perks do not earn XP");
        check(GatheringCatalog.fish("minecraft:cod") == 100, "pinned cod amount");
        check(GatheringCatalog.fish("minecraft:tropical_fish") == 10_000, "pinned tropical fish amount");
        check(GatheringCatalog.fish("minecraft:bow") == 0, "fishing treasure does not earn skill XP");
        check(GatheringCatalog.anchoredBlockReceipt("minecraft:overworld", 7)
                .equals(GatheringCatalog.anchoredBlockReceipt("minecraft:overworld", 7)),
                "same absolute block retains exact receipt across calls");
        check(!GatheringCatalog.anchoredBlockReceipt("minecraft:overworld", 7)
                .equals(GatheringCatalog.anchoredBlockReceipt("minecraft:the_nether", 7)),
                "different dimensions are isolated");
        check(!GatheringCatalog.anchoredBlockReceipt("minecraft:overworld", 7)
                .equals(GatheringCatalog.anchoredBlockReceipt("minecraft:overworld", 8)),
                "different block coordinates are isolated");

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
        var conflictSeen = new CountDownLatch(1);
        var afterConflict = new CountDownLatch(1);
        var conflictAck = new AtomicBoolean();
        AtomicInteger attempts = new AtomicInteger();
        var conflicts = new AwardWorker(() -> new AwardWorker.Ledger() {
            public long revision() { return 0; }
            public XpStore.Result award(long r, XpStore.Award a) {
                if (attempts.getAndIncrement() == 0) {
                    conflictSeen.countDown();
                    return new XpStore.Result(XpStore.Outcome.CONFLICT, r);
                }
                return new XpStore.Result(XpStore.Outcome.APPLIED, r + 1);
            }
            public long balance(UUID actor, XpStore.Skill skill) { return 0; }
            public void close() {}
        }, ex -> {}, 4);
        ready(conflicts);
        check(conflicts.submit(award(), (a,r) -> conflictAck.set(true)), "already-credited coordinate checks durable receipt");
        await(conflictSeen);
        check(conflicts.submit(award(), (a,r) -> afterConflict.countDown()), "a conflicting old position does not deny unrelated progress");
        await(afterConflict);
        check(!conflictAck.get(), "old position cannot expose its award to another actor");
        conflicts.close();
        System.out.println(passed + " checks passed; worker tests use a deterministic ledger double");
    }
}
