package com.infinitegamingservers.prism;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

final class LookupChecks {
    private static final String ID = "10101010-abcd-1234-abcd-101010101010";
    private static final long NOW = 1_700_000_000_000L;
    private static int count;
    private static void ok(String name, boolean condition) {
        if (!condition) throw new AssertionError(name);
        System.out.println("PASS " + (++count) + " " + name);
    }
    private static void denied(String name, String query) {
        try { LookupSelectors.parse(query); } catch (IllegalArgumentException expected) { ok(name, true); return; }
        throw new AssertionError(name);
    }
    private static AuditJournal.Entry entry(long time, String actor, String id, String action, String world, int x) {
        return new AuditJournal.Entry(time, actor, id, action, world, x, 4, 0, "stone", "air", "none");
    }
    private static List<AuditJournal.Entry> query(AuditJournal journal, AuditJournal.Query query) throws Exception {
        CompletableFuture<List<AuditJournal.Entry>> result = new CompletableFuture<>();
        if (!journal.query(query, (entries,error) -> {
            if (error == null) result.complete(entries);
            else result.completeExceptionally(error);
        })) throw new AssertionError("Journal unexpectedly rejected work");
        return result.get(5, TimeUnit.SECONDS);
    }
    private static AuditJournal.Query read(String args, int max) {
        LookupSelectors check = LookupSelectors.parse(args);
        return new AuditJournal.Query(NOW - check.minutes()*60_000L, NOW, "overworld", 0, 4, 0,
            check.radius(), check.player(), max, false, check.action(), true);
    }
    public static void main(String[] supplied) throws Exception {
        var parsed = LookupSelectors.parse("p:Beta_A   a:BREAK\tr:128\nsince:7D");
        ok("selector mixed whitespace and case", "Beta_A".equals(parsed.player()) && "BREAK".equals(parsed.action()));
        ok("limits inclusive", parsed.radius() == 128 && parsed.minutes() == 10080);
        ok("defaults", LookupSelectors.parse("a:place").radius() == 16 && LookupSelectors.parse("a:place").minutes() == 60);
        ok("canonical UUID", LookupSelectors.parse("p:"+ID.toUpperCase()).player().equals(ID));
        ok("minutes and hours", LookupSelectors.parse("since:1m").minutes() == 1 && LookupSelectors.parse("since:2h").minutes() == 120);
        denied("blank selector", "   ");
        denied("duplicate key with case folding", "p:one P:two");
        denied("unknown selector", "world:nether");
        denied("malformed selector", "p:");
        denied("unsafe actor syntax", "p:joe@team");
        denied("invalid action", "a:item");
        denied("zero or excessive space", "r:0");
        denied("over-radius refused", "r:129");
        denied("over-time refused", "since:10081m");
        denied("negative time refused", "since:-1m");
        denied("oversized arguments refused","p:"+"a".repeat(260));

        Path root = Path.of(supplied[0]).resolve("jsonl");
        AuditJournal journal = new AuditJournal(root);
        var first = entry(NOW - 300, "Alice", ID, "BREAK", "overworld", 2);
        var renamed = entry(NOW - 200, "DifferentName", ID, "BREAK", "overworld", 3);
        var otherActor = entry(NOW - 100, "Alice", ID.replace("1010", "2020"), "BREAK", "overworld", 4);
        var wrongAction = entry(NOW - 60, "Alice", ID, "PLACE", "overworld", 0);
        var wrongDimension = entry(NOW - 50, "Alice", ID, "BREAK", "nether", 0);
        var wrongRadius = entry(NOW - 40, "Alice", ID, "BREAK", "overworld", 17);
        var outOfTime = entry(NOW - 61_000, "Alice", ID, "BREAK", "overworld", 0);
        try {
            journal.append(List.of(first, renamed, otherActor, wrongAction, wrongDimension, wrongRadius, outOfTime));
            ok("actual JSONL append and UUID/action/position/time", query(journal, read("p:"+ID+" a:BREAK r:5 since:1m", 15))
                .equals(List.of(first, renamed)));
            ok("JSONL legacy name equals ignoring case", query(journal, read("p:alice a:break r:5 since:1m", 15))
                .equals(List.of(first, otherActor)));
            ok("retains only most recent hits at bound", query(journal, read("a:break r:5 since:1m", 1)).equals(List.of(otherActor)));
            var old = new AuditJournal.Query(NOW - 60_000,NOW,"overworld",0,4,0,5,"Alice",15,false);
            ok("existing positional query still includes all actions", query(journal, old).equals(List.of(first, otherActor, wrongAction)));
        } finally {
            journal.close();
        }
        var reopened = new AuditJournal(root);
        try {
            ok("fresh journal can read same dated JSONL", query(reopened,read("a:place",15)).equals(List.of(wrongAction)));
            Path shard = Files.list(root).findFirst().orElseThrow();
            Files.writeString(shard, "{corrupt}\n", java.nio.file.StandardOpenOption.APPEND);
            try {
                query(reopened,read("a:break",15));
                throw new AssertionError("corrupt input returned partial success");
            } catch (ExecutionException expected) {
                ok("malformed row fails closed", expected.getCause() instanceof java.io.IOException);
            }
        } finally { reopened.close(); }
    }
}
