package com.infinitegamingservers.prism;

import java.util.LinkedHashMap;
import java.util.Objects;
import java.util.UUID;
import java.util.function.LongSupplier;
import java.util.concurrent.TimeUnit;

/** Server-thread state for explicitly armed, read-only inspection. */
final class InspectionWands {
    static final int MAX_ACTIVE = 64;
    static final long LIFETIME = TimeUnit.MINUTES.toNanos(10);
    enum Mode { CLICKED, ADJACENT }
    enum Decision { PASS, INSPECT, REFUSE }
    record Arm(Object player, Object world, Mode mode, long started) {}
    record Attempt(Decision decision, Arm arm) {
        static Attempt pass() { return new Attempt(Decision.PASS, null); }
        static Attempt refuse() { return new Attempt(Decision.REFUSE, null); }
    }

    private final LinkedHashMap<UUID, Arm> arms = new LinkedHashMap<>();
    private final LongSupplier clock;

    InspectionWands(LongSupplier clock) { this.clock = Objects.requireNonNull(clock); }

    void arm(UUID owner, Object player, Object world, Mode mode) {
        Objects.requireNonNull(owner);
        var next = new Arm(Objects.requireNonNull(player), Objects.requireNonNull(world),
            Objects.requireNonNull(mode), clock.getAsLong());
        arms.remove(owner);
        arms.values().removeIf(a -> expired(a, next.started()));
        while (arms.size() >= MAX_ACTIVE) arms.remove(arms.keySet().iterator().next());
        arms.put(owner, next);
    }

    boolean armed(UUID owner) { return arms.containsKey(owner); }
    boolean off(UUID owner) { return arms.remove(owner) != null; }

    Attempt rightClick(UUID owner, Object player, Object world, boolean mainHandStick, boolean permitted) {
        if (!mainHandStick) return Attempt.pass();
        Arm arm = arms.get(owner);
        if (arm == null) return Attempt.pass();
        if (!permitted || arm.player() != player || arm.world() != world || expired(arm, clock.getAsLong())) {
            arms.remove(owner);
            return Attempt.refuse();
        }
        return new Attempt(Decision.INSPECT, arm);
    }

    boolean mayReturn(UUID owner, Object player, Object world, Arm expected, boolean permitted) {
        return permitted && expected != null && arms.get(owner) == expected && expected.player() == player
            && expected.world() == world && !expired(expected, clock.getAsLong());
    }

    private static boolean expired(Arm arm, long now) { return now - arm.started() >= LIFETIME; }
}
