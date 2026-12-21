// SPDX-License-Identifier: GPL-3.0-only
import igs.skillwork.XpStore;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.UUID;

public final class Checks {
    private static int checks;
    private static void check(boolean okay, String name) {
        if (!okay) throw new AssertionError(name);
        ++checks;
        System.out.println("PASS " + name);
    }
    private static void illegal(Runnable action, String title) {
        try { action.run(); } catch (IllegalArgumentException expected) { check(true, title); return; }
        throw new AssertionError(title);
    }
    private static String env(String n) {
        String v = System.getenv(n);
        if (v == null || v.isBlank()) throw new IllegalStateException(n + " required");
        return v;
    }
    private static XpStore open(UUID world) throws SQLException {
        return XpStore.open("localhost", Integer.parseInt(env("SK_FIXTURE_PORT")), env("SK_FIXTURE_SCHEMA"),
                Path.of(env("SK_FIXTURE_CA")), env("SK_FIXTURE_USER"), env("SK_FIXTURE_PASSWORD"), world);
    }
    @FunctionalInterface private interface CheckSql { void run() throws SQLException; }
    private static void refused(CheckSql action, String title) throws SQLException {
        try { action.run(); } catch (SQLException expected) { check(true, title); return; }
        throw new AssertionError(title);
    }
    public static void main(String[] args) throws SQLException {
        var player = UUID.randomUUID();
        var id = UUID.randomUUID();
        var skill = XpStore.Skill.MINING;
        illegal(() -> new XpStore.Award(id, player, skill, 0), "zero XP refused");
        illegal(() -> new XpStore.Award(id, player, skill, -1), "negative XP refused");
        illegal(() -> new XpStore.Award(id, player, skill, Long.MIN_VALUE), "minimum signed XP refused");
        for (var f : XpStore.Skill.values()) check(!f.name().matches("SWORDS|AXES|ARCHERY|UNARMED|TAMING"),
                "supported noncombat skill " + f);
        if (args.length == 0) {
            System.out.println(checks + " pure validation checks; MariaDB not run");
            return;
        }
        // The operator must provision this world in a fresh disposable database before running.
        var world = UUID.fromString(env("SK_FIXTURE_WORLD"));
        if (!env("SK_FIXTURE_SCHEMA").startsWith("skillwork_fixture_"))
            throw new IllegalArgumentException("Need an expressly named disposable fixture schema");
        var award = new XpStore.Award(id, player, skill, 12);
        try (var store = open(world)) {
            long before = store.revision();
            refused(() -> open(world).close(), "competing session cannot obtain lease");
            check(store.award(before + 1, award).outcome() == XpStore.Outcome.STALE, "stale version refused");
            check(store.revision() == before, "stale attempt changes no revision");
            check(store.award(before, award).equals(new XpStore.Result(XpStore.Outcome.APPLIED, before + 1)),
                    "new award returns only after SQL commit");
            check(store.award(before, award).outcome() == XpStore.Outcome.REPLAY, "same receipt stays idempotent");
            check(store.award(before, new XpStore.Award(id, player, skill, 13)).outcome() == XpStore.Outcome.CONFLICT,
                    "changed receipt delta refused");
            check(store.award(before, new XpStore.Award(id, UUID.randomUUID(), skill, 12))
                    .outcome() == XpStore.Outcome.CONFLICT, "changed player refused");
            check(store.revision() == before + 1, "replay or conflict did not increase revision");
            check(store.balance(player, skill) == 12, "requesting player sees committed balance");
            check(store.balance(UUID.randomUUID(), skill) == 0, "different player sees no award");
        }
        try (var store = open(world)) {
            check(store.award(store.revision(), award).outcome() == XpStore.Outcome.REPLAY,
                    "new leased session reopens recorded receipt");
        }
        long revision;
        var overflow = new XpStore.Award(UUID.randomUUID(), player, skill, Long.MAX_VALUE);
        try (var store = open(world)) {
            revision = store.revision();
            refused(() -> store.award(revision, overflow), "real SQL XP overflow aborts whole transaction");
            refused(() -> store.revision(), "failed live session remains fenced");
        }
        try (var store = open(world)) {
            check(store.revision() == revision, "failed write rolled back revision");
            check(store.award(revision, new XpStore.Award(overflow.event(), player, skill, 1))
                    .outcome() == XpStore.Outcome.APPLIED, "failed transaction left no conflicting receipt");
        }
        refused(() -> open(UUID.randomUUID()).close(), "unknown world not provisioned on connect");
        System.out.println(checks + " checks passed");
    }
}
