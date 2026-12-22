// SPDX-License-Identifier: GPL-3.0-only
package dev.igs.recovery;

import java.util.regex.Pattern;

/** Catalogue identifiers from all four native ExcellentCrates readers, not arbitrary realm or receipt tokens. */
public final class CrateKeyId {
    private static final Pattern ID = Pattern.compile("[a-z][a-z0-9_-]{0,31}");
    private CrateKeyId() {}

    public static boolean accepts(String id) { return id != null && ID.matcher(id).matches(); }

    public static String require(String id) {
        if (!accepts(id)) throw new IllegalArgumentException("Invalid ExcellentCrates key ID");
        return id; // Never fold, trim, truncate or alias a denomination.
    }
}
