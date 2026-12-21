package com.infinitegamingservers.prism;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

/** Bounded immutable lookup snapshots owned by the server thread. */
final class LookupPages<T> {
    static final int PAGE_SIZE = 15;
    static final int MAX_PAGES = 10;
    static final int MAX_ROWS = PAGE_SIZE * MAX_PAGES;
    static final int MAX_SESSIONS = 32;
    static final long LIFETIME = TimeUnit.MINUTES.toNanos(2);
    private final LinkedHashMap<UUID, Scope<T>> snapshots = new LinkedHashMap<>();
    private final LongSupplier now;

    LookupPages(LongSupplier now) { this.now = Objects.requireNonNull(now); }

    void clear(UUID owner) { snapshots.remove(owner); }

    void replace(UUID owner, Object session, Object world, List<T> oldestFirst, boolean clipped) {
        clear(Objects.requireNonNull(owner));
        Objects.requireNonNull(session);
        Objects.requireNonNull(world);
        long started = now.getAsLong();
        snapshots.values().removeIf(scope -> expired(scope, started));
        if (oldestFirst.isEmpty()) return;
        int first = Math.max(0, oldestFirst.size() - MAX_ROWS);
        var newest = new ArrayList<>(oldestFirst.subList(first, oldestFirst.size()));
        Collections.reverse(newest);
        while (snapshots.size() >= MAX_SESSIONS) snapshots.remove(snapshots.keySet().iterator().next());
        snapshots.put(owner, new Scope<>(session, world, started, List.copyOf(newest), clipped || first != 0));
    }

    Page<T> get(UUID owner, Object session, Object world, int page, boolean permitted) {
        Scope<T> scope = snapshots.get(owner);
        if (scope == null) return null;
        if (!permitted || scope.session() != session || scope.world() != world || expired(scope, now.getAsLong())) {
            clear(owner);
            return null;
        }
        int pages = (scope.rows().size() + PAGE_SIZE - 1) / PAGE_SIZE;
        if (page < 1 || page > pages) return null;
        int first = (page - 1) * PAGE_SIZE;
        return new Page<>(scope.rows().subList(first, Math.min(first + PAGE_SIZE, scope.rows().size())),
            page, pages, scope.rows().size(), scope.clipped());
    }

    private static boolean expired(Scope<?> scope, long now) { return now - scope.started() >= LIFETIME; }
    private record Scope<T>(Object session, Object world, long started, List<T> rows, boolean clipped) {}
    record Page<T>(List<T> rows, int number, int count, int retained, boolean clipped) {}
}
