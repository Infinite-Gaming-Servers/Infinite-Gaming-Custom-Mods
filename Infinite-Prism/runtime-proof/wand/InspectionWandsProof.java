package com.infinitegamingservers.prism;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

final class InspectionWandsProof {
    private static int passes;
    private static void check(String name, boolean value) {
        if (!value) throw new AssertionError(name);
        System.out.println("PASS " + (++passes) + " " + name);
    }
    public static void main(String[] args) {
        var clock = new AtomicLong();
        var wands = new InspectionWands(clock::get);
        var a = new UUID(0, 1);
        var b = new UUID(0, 2);
        var actor = new Object();
        var world = new Object();
        var different = new Object();
        check("default-off interaction passes unchanged", !wands.armed(a) && wands.rightClick(a, actor, world, true, true).decision() == InspectionWands.Decision.PASS);
        wands.arm(a, actor, world, InspectionWands.Mode.ADJACENT);
        check("offhand or nonstick passes unchanged", wands.armed(a) && wands.rightClick(a, actor, world, false, true).decision() == InspectionWands.Decision.PASS);
        check("unarmed second UUID cannot inherit action", !wands.armed(b) && wands.rightClick(b, actor, world, true, true).decision() == InspectionWands.Decision.PASS);
        var first = wands.rightClick(a, actor, world, true, true);
        check("explicit right-click opt-in uses adjacent mode", first.decision() == InspectionWands.Decision.INSPECT && first.arm().mode() == InspectionWands.Mode.ADJACENT);
        check("matching current scope may return", wands.mayReturn(a, actor, world, first.arm(), true));
        check("other UUID cannot return first scope", !wands.mayReturn(b, actor, world, first.arm(), true));
        check("lost permission denies outstanding reply", !wands.mayReturn(a, actor, world, first.arm(), false));
        check("lost permission refuses first ensuing interaction", wands.rightClick(a, actor, world, true, false).decision() == InspectionWands.Decision.REFUSE);
        check("permission failure disarms scope", !wands.armed(a) && wands.rightClick(a, actor, world, true, true).decision() == InspectionWands.Decision.PASS);
        wands.arm(a, actor, world, InspectionWands.Mode.CLICKED);
        var target = wands.rightClick(a, actor, world, true, true);
        check("clicked mode explicitly selected", target.decision() == InspectionWands.Decision.INSPECT && target.arm().mode() == InspectionWands.Mode.CLICKED);
        wands.arm(a, actor, world, InspectionWands.Mode.CLICKED);
        check("re-arm same mode invalidates stale callback", !wands.mayReturn(a, actor, world, target.arm(), true));
        target = wands.rightClick(a, actor, world, true, true);
        check("wrong world blocks callback", !wands.mayReturn(a, actor, different, target.arm(), true));
        check("world change refuses protected attempt", wands.rightClick(a, actor, different, true, true).decision() == InspectionWands.Decision.REFUSE);
        wands.arm(a, actor, world, InspectionWands.Mode.CLICKED);
        target = wands.rightClick(a, actor, world, true, true);
        check("same UUID new player object blocks callback", !wands.mayReturn(a, different, world, target.arm(), true));
        check("same UUID replacement session cannot inherit wand", wands.rightClick(a, different, world, true, true).decision() == InspectionWands.Decision.REFUSE);
        wands.arm(a, actor, world, InspectionWands.Mode.CLICKED);
        target = wands.rightClick(a, actor, world, true, true);
        check("off clears opt-in", wands.off(a) && !wands.armed(a) && !wands.mayReturn(a, actor, world, target.arm(), true));
        check("off is idempotent", !wands.off(a));
        wands.arm(a, actor, world, InspectionWands.Mode.CLICKED);
        clock.set(InspectionWands.LIFETIME - 1);
        check("just before deadline still armed", wands.rightClick(a, actor, world, true, true).decision() == InspectionWands.Decision.INSPECT);
        clock.incrementAndGet();
        check("inspection does not refresh deadline", wands.rightClick(a, actor, world, true, true).decision() == InspectionWands.Decision.REFUSE);
        clock.set(Long.MAX_VALUE - 10);
        wands.arm(a, actor, world, InspectionWands.Mode.CLICKED);
        clock.addAndGet(InspectionWands.LIFETIME);
        check("monotonic clock overflow safe", wands.rightClick(a, actor, world, true, true).decision() == InspectionWands.Decision.REFUSE);
        wands.arm(a, actor, world, InspectionWands.Mode.CLICKED);
        for (int i = 1; i <= InspectionWands.MAX_ACTIVE; i++) wands.arm(new UUID(1, i), actor, world, InspectionWands.Mode.CLICKED);
        check("bounded scope storage evicts oldest", !wands.armed(a) && wands.rightClick(a, actor, world, true, true).decision() == InspectionWands.Decision.PASS);
        check("bounded scope storage retains newest", wands.rightClick(new UUID(1, InspectionWands.MAX_ACTIVE), actor, world, true, true).decision() == InspectionWands.Decision.INSPECT);
    }
}
