package com.infinitegamingservers.prism;

/** Fixture logger only; not part of product or loader verification. */
final class Prism {
    static final CheckLog LOG = new CheckLog();
    static final class CheckLog {
        void error(String message, Object... args) { throw new AssertionError(message); }
    }
}
