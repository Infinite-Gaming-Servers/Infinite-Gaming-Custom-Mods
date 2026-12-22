// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

import java.math.BigInteger;
import java.util.Map;
import java.util.Objects;

/** Read-only default Retro linear profile for the five skills this recovered runtime credits. */
final class GatheringProfile {
    private static final long BASE = 1020;
    private static final long STEP = 20;
    private static final long SATURATED_RUNG = Integer.MAX_VALUE;
    private static final int SATURATED_AT = (int)((SATURATED_RUNG - BASE + STEP - 1) / STEP);

    record Meter(int level, long raw, long within, long step) {
        boolean capped() { return level == Integer.MAX_VALUE; }
    }

    // n is a count of completed ranks, starting at 0. Even the Int.MAX_VALUE prefix fits in long.
    static long threshold(int n) {
        if (n < 0) throw new IllegalArgumentException("Negative level");
        long linear = Math.min(n, SATURATED_AT);
        return linear * BASE + linear * (linear - 1) * (STEP / 2)
                + ((long)n - linear) * SATURATED_RUNG;
    }

    static Meter meter(long raw) {
        if (raw < 0) throw new IllegalArgumentException("Negative XP");
        int lo = 0, hi = Integer.MAX_VALUE;
        while (lo < hi) {
            int mid = (int)(lo + ((long)hi - lo + 1L) / 2L);
            if (threshold(mid) <= raw) lo = mid;
            else hi = mid - 1;
        }
        return new Meter(lo, raw, raw - threshold(lo),
                lo == Integer.MAX_VALUE ? 0 : Math.min(SATURATED_RUNG, BASE + lo * STEP));
    }

    static String label(XpStore.Skill skill) {
        return skill.name().toLowerCase(java.util.Locale.ROOT);
    }

    static String line(XpStore.Skill skill, Map<XpStore.Skill, Long> balances) {
        Meter m = meter(balances.getOrDefault(skill, 0L));
        return label(skill) + " level " + m.level() + "; " + (m.capped() ? "level cap reached"
                : m.within() + "/" + m.step() + " XP toward level " + (m.level() + 1))
                + " (" + m.raw() + " committed XP)";
    }

    static String display(Map<XpStore.Skill, Long> balances) {
        Objects.requireNonNull(balances);
        BigInteger total = BigInteger.ZERO;
        var text = new StringBuilder("Skillwork noncombat profile");
        for (var skill : XpStore.Skill.values()) {
            text.append('\n').append(line(skill, balances));
            total = total.add(BigInteger.valueOf(balances.getOrDefault(skill, 0L)));
        }
        return text.append("\nTotal committed XP: ").append(total).toString();
    }

    /** Identity, not matching UUID alone: no late reply crosses session, dimension, socket, or player replacement. */
    static boolean sameRecipient(Object capturedPlayer, Object rosterPlayer, Object capturedConn,
                                 Object currentConn, Object capturedLevel, Object currentLevel) {
        return capturedPlayer != null && capturedPlayer == rosterPlayer && capturedConn != null
                && capturedConn == currentConn && capturedLevel != null && capturedLevel == currentLevel;
    }

    private GatheringProfile() { }
}
