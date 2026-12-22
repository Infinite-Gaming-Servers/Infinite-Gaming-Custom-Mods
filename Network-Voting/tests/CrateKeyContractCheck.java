// SPDX-License-Identifier: GPL-3.0-only
import dev.igs.recovery.CrateKeyId;
import java.lang.invoke.*;
import java.util.ArrayList;

/**
 * Compares the voting gateway JAR with the exact Crates catalogue parser on the classpath.
 * One JVM per loader. No server, account, SQL, network listener or stateful entry point.
 */
public final class CrateKeyContractCheck {
    private record Case(String label, String id, boolean ok) {}
    public static void main(String[] args) throws Throwable {
        var catalog = Class.forName("dev.igs.crates.preview.UpstreamCatalogue");
        var parser = MethodHandles.privateLookupIn(catalog, MethodHandles.lookup())
            .findStatic(catalog, "id", MethodType.methodType(String.class, Object.class));
        var cases = new ArrayList<Case>();
        cases.add(new Case("single-letter", "a", true));
        cases.add(new Case("literal-case-sensitive-key", "normal", true));
        cases.add(new Case("digits-after-letter", "v12", true));
        cases.add(new Case("hyphen-and-underscore", "vote-key_1", true));
        cases.add(new Case("max-32", "x".repeat(32), true));
        cases.add(new Case("empty", "", false));
        cases.add(new Case("null", null, false));
        cases.add(new Case("upper-initial", "Normal", false));
        cases.add(new Case("upper-tail", "nOrmal", false));
        cases.add(new Case("numeric-initial", "1vote", false));
        cases.add(new Case("colon", "igs:vote", false));
        cases.add(new Case("period", "vote.key", false));
        cases.add(new Case("initial-underscore", "_key", false));
        cases.add(new Case("initial-hyphen", "-key", false));
        cases.add(new Case("no-trimming", "normal ", false));
        cases.add(new Case("ascii-only", "vot\u00e9", false));
        cases.add(new Case("over-32", "x".repeat(33), false));
        cases.add(new Case("prior-token-bound-64", "x".repeat(64), false));
        for (Case c : cases) {
            String exact;
            boolean nativeAccepted;
            try { exact=(String)parser.invokeExact((Object)c.id());nativeAccepted=true; }
            catch (IllegalArgumentException expected) { exact=null;nativeAccepted=false; }
            if (nativeAccepted != c.ok() || (nativeAccepted && !c.id().equals(exact)))
                throw new AssertionError("Unexpected catalogue verdict: " + c.label());
            boolean gatewayAccepted;
            try { String result=CrateKeyId.require(c.id()); gatewayAccepted=true;
                if (!result.equals(exact)) throw new AssertionError("Different key: "+c.label());
            } catch(IllegalArgumentException expected) { gatewayAccepted=false; }
            if (gatewayAccepted != nativeAccepted || CrateKeyId.accepts(c.id()) != nativeAccepted)
                throw new AssertionError("Key contract differs: "+c.label());
            System.out.println("PASS "+c.label());
        }
    }
}
