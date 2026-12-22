package dev.igs.crates.policy;

import java.util.*;

/** A checked equality of bytes/records is a fact, not a player write permit, grant or verified live authority. */
public final class CustodyFacts {
    private CustodyFacts(){}
    public record NativePair(String primary,String immediateBackup) {
        public NativePair{
            if(!hex(primary)||!hex(immediateBackup)||primary.equals(immediateBackup))throw new IllegalArgumentException("Unusable canonical generation");
        }
    }
    private static boolean hex(String a){return a!=null&&a.matches("[a-f0-9]{64}");}
    public static boolean extendsExact(NativePair last,NativePair next){
        return last!=null&&next!=null&&next.immediateBackup().equals(last.primary())&&!next.primary().equals(last.immediateBackup());
    }
    public static boolean samePredecessor(String verifiedCanonical,NativePair next){
        return hex(verifiedCanonical)&&next!=null&&next.immediateBackup().equals(verifiedCanonical);
    }
    /** These independent classes of evidence are not supplied by this read-only server candidate. */
    public enum MissingAuthority { AUTHENTICATED_SESSION_PROVENANCE, FENCED_CANONICAL_SAVE_AND_RELOAD, INDEPENDENT_MARIADB }
    public static Set<MissingAuthority> missingLiveAuthority(){
        return Set.of(MissingAuthority.AUTHENTICATED_SESSION_PROVENANCE,MissingAuthority.FENCED_CANONICAL_SAVE_AND_RELOAD,
            MissingAuthority.INDEPENDENT_MARIADB);
    }
}
