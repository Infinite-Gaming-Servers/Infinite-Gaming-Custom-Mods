// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

/** Inputs are read from trusted server state. No synthetic events or class-name reflection. */
final class MiningRules {
    static long eligible(boolean miningOre, boolean survival, boolean fakePlayer, boolean validTool,
                         boolean placedOrUnknown, boolean acceptedDrop) {
        return miningOre && survival && !fakePlayer && validTool && !placedOrUnknown && acceptedDrop ? 50L : 0;
    }

    private MiningRules() { }
}
