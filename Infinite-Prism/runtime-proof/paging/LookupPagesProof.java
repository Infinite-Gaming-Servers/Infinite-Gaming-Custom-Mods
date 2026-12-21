package com.infinitegamingservers.prism;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;

final class LookupPagesProof {
    private static int passed;
    private static void check(String label, boolean value) {
        if (!value) throw new AssertionError(label);
        System.out.println("PASS " + (++passed) + " " + label);
    }
    public static void main(String[] args) {
        var clock = new AtomicLong();
        var pages = new LookupPages<Integer>(clock::get);
        var a = new UUID(0, 1);
        var b = new UUID(0, 2);
        var session = new Object();
        var world = new Object();
        var rows = new ArrayList<>(IntStream.range(0, 151).boxed().toList());
        pages.replace(a, session, world, rows, false);
        var first = pages.get(a, session, world, 1, true);
        check("first page starts newest", first.rows().get(0) == 150);
        check("page count and retained size are bounded", first.count() == 10 && first.retained() == 150 && first.rows().size() == 15);
        check("overflow visible", first.clipped());
        check("oldest retained row stable at end", pages.get(a, session, world, 10, true).rows().get(14) == 1);
        rows.set(150, -1);
        check("caller cannot mutate snapshot", pages.get(a, session, world, 1, true).rows().get(0) == 150);
        try { first.rows().clear(); throw new AssertionError("page result is writable"); }
        catch (UnsupportedOperationException expected) { check("page result immutable", true); }
        check("zero and out-of-range pages refuse", pages.get(a, session, world, 0, true) == null && pages.get(a, session, world, 11, true) == null);
        check("bad page does not consume valid snapshot", pages.get(a, session, world, 4, true) != null);
        check("other owner denied", pages.get(b, session, world, 1, true) == null);
        check("another owner cannot delete owner snapshot", pages.get(a, session, world, 1, true) != null);
        check("current permission denied", pages.get(a, session, world, 1, false) == null);
        check("denied snapshot not reopened", pages.get(a, session, world, 1, true) == null);
        pages.replace(a, session, world, List.of(1, 2), false);
        check("same owner reconnect cannot reuse result", pages.get(a, new Object(), world, 1, true) == null && pages.get(a, session, world, 1, true) == null);
        pages.replace(a, session, world, List.of(1, 2), false);
        check("dimension change invalidates result", pages.get(a, session, new Object(), 1, true) == null && pages.get(a, session, world, 1, true) == null);
        pages.replace(a, session, world, List.of(1, 2), false);
        clock.set(LookupPages.LIFETIME - 1);
        check("page valid before deadline", pages.get(a, session, world, 1, true) != null);
        clock.incrementAndGet();
        check("reading page does not extend expiry", pages.get(a, session, world, 1, true) == null);
        clock.set(Long.MAX_VALUE - 3);
        pages.replace(a, session, world, List.of(1, 2), false);
        clock.addAndGet(LookupPages.LIFETIME);
        check("monotonic clock wrap retains correct expiry", pages.get(a, session, world, 1, true) == null);
        pages.replace(a, session, world, List.of(1, 2), false);
        pages.replace(a, session, world, List.of(), false);
        check("empty new result clears old", pages.get(a, session, world, 1, true) == null);
        pages.replace(a, session, world, List.of(1), true);
        check("clipped query flag preserved", pages.get(a, session, world, 1, true).clipped());
        for (int i = 1; i <= LookupPages.MAX_SESSIONS; i++)
            pages.replace(new UUID(1, i), session, world, List.of(i), false);
        check("bounded map evicts oldest scope", pages.get(a, session, world, 1, true) == null);
        check("latest independent scope retained", pages.get(new UUID(1, LookupPages.MAX_SESSIONS), session, world, 1, true) != null);
        pages.clear(new UUID(1, LookupPages.MAX_SESSIONS));
        check("explicit next-search invalidation", pages.get(new UUID(1, LookupPages.MAX_SESSIONS), session, world, 1, true) == null);
    }
}
