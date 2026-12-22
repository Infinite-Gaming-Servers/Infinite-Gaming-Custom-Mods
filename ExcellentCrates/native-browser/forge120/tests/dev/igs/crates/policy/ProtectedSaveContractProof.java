package dev.igs.crates.policy;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import dev.igs.crates.policy.CustodyFacts.NativePair;
import static dev.igs.crates.policy.ProtectedSaveVerification.*;
import static dev.igs.crates.policy.ProtectedSaveVerification.Gate.*;
import static dev.igs.crates.policy.ProtectedSaveVerification.Finding.*;
import static dev.igs.crates.policy.ProtectedSaveVerification.Origin.*;

/** Model-only input shapes, never actual login, live runtime claims, or database credentials. */
public final class ProtectedSaveContractProof {
    private static final String MODULE="7bb245e5b48e8bc9ee8285ee1c75104c514ac24686975d7cdf399196a1428c3d";
    private static final String STOCK="96b670de4a5f79a6df33d6577d74531da8be6f487daa262f2037a0ed1e7b7838";
    private static final String CANARY="must_not_expose_review_canary";
    private static final Lineage L=new Lineage(new UUID(0,1),CANARY,"reviewed-epoch",new UUID(0,2),new UUID(0,3),new UUID(0,4),3,hex(8),hex(7));
    private static final Lineage WRONG_LEASE=new Lineage(L.owner(),L.realm(),L.epoch(),L.session(),new UUID(0,22),L.attempt(),L.generation(),L.binding(),L.candidateDigest());
    private static final Target WRONG_TARGET=new Target("forge","1.20.1","47.4.23","net.minecraftforge+20230612.114412",3126);
    private static final NativePair BASE=new NativePair(hex(1),hex(2));
    private static final NativePair CURRENT=new NativePair(hex(3),hex(1));
    private static final Request REQ=new Request(TARGET,L,BASE);
    private static final SourceProof PIN=new SourceProof(TARGET,MODULE,STOCK,hex(7),SCOPED_REHEARSAL);
    private static final NativeReadback SAVE=new NativeReadback(TARGET,L,BASE,CURRENT,SCOPED_REHEARSAL,true,true,true);
    private static final LedgerView A=new LedgerView(ReceiptSide.GAME_RECORD,L,CURRENT,12L,"write_a","read_a");
    private static final LedgerView B=new LedgerView(ReceiptSide.PROTECTED_MIRROR,L,CURRENT,12L,"write_b","read_b");
    private static final ProtectedReceiptPair RECEIPTS=new ProtectedReceiptPair(A,B,SCOPED_REHEARSAL,true,true,true);
    private static final WriterCoverage STOCK_ONLY=new WriterCoverage(L,SCOPED_REHEARSAL,Map.of(
        WriterPath.NATIVE_CANONICAL_WRITE,CoverageKind.FENCED_IN_REHEARSAL,
        WriterPath.NATIVE_LOAD_AND_OLDER_RESTORE,CoverageKind.FENCED_IN_REHEARSAL),false);
    private static final Snapshot FORM=new Snapshot(PIN,SAVE,RECEIPTS,null,STOCK_ONLY);
    private static String hex(int n){return (""+n).repeat(64);}
    private static void ck(String label,boolean good){if(!good)throw new AssertionError(label);System.out.println("PASS V "+label);}
    private static Report check(Snapshot s){var out=inspect(REQ,r->Optional.of(s));if(out.finding(ROUTE)!=HARD_DISABLED)throw new AssertionError("A data type attempted to activate");return out;}
    private static Snapshot src(SourceProof p){return new Snapshot(p,SAVE,RECEIPTS,null,STOCK_ONLY);}
    private static Snapshot sav(NativeReadback n){return new Snapshot(PIN,n,RECEIPTS,null,STOCK_ONLY);}
    private static Snapshot rec(ProtectedReceiptPair p){return new Snapshot(PIN,SAVE,p,null,STOCK_ONLY);}
    private static Snapshot fs(WriterCoverage c){return new Snapshot(PIN,SAVE,RECEIPTS,null,c);}
    private static LedgerView mirror(Lineage l,NativePair p,long time,String writer,String reader){return new LedgerView(ReceiptSide.PROTECTED_MIRROR,l,p,time,writer,reader);}
    private static ProtectedReceiptPair pair(LedgerView mirror){return new ProtectedReceiptPair(A,mirror,SCOPED_REHEARSAL,true,true,true);}
    private static Map<WriterPath,CoverageKind> all(CoverageKind k){
        var all=new EnumMap<WriterPath,CoverageKind>(WriterPath.class);for(var p:WriterPath.values())all.put(p,k);return all;
    }
    public static void main(String... noInputs){
        var invariant=unavailable();
        ck("installed default provides no authority or provider and is unconditionally held",invariant.finding(ROUTE)==HARD_DISABLED
            &&Arrays.stream(Gate.values()).filter(x->x!=ROUTE).allMatch(x->invariant.finding(x)==MISSING));
        ck("null provider, missing cache and null observation do not fall back",inspect(REQ,null).finding(WRITERS)==MISSING
            &&inspect(REQ,r->Optional.empty()).finding(SOURCE)==MISSING&&inspect(REQ,r->null).finding(SOURCE)==REFUSED);
        var calls=new AtomicInteger();var wrong=inspect(new Request(WRONG_TARGET,L,BASE),r->{calls.incrementAndGet();return Optional.of(FORM);});
        ck("incompatible target never consults a dependency",calls.get()==0&&wrong.finding(SOURCE)==MISMATCH&&wrong.finding(ROUTE)==HARD_DISABLED);
        var exception=inspect(REQ,r->{throw new IllegalStateException(CANARY);});
        ck("exception detail cannot leak to startup diagnostics or grant anything",exception.finding(SOURCE)==REFUSED&&exception.finding(ROUTE)==HARD_DISABLED
            &&!exception.toString().contains(CANARY));
        var normal=check(FORM);
        ck("typed complete rehearsal file and ledger evidence remains rehearsal only, missing true session and external writer safety",
            normal.finding(SOURCE)==REHEARSAL_ONLY&&normal.finding(NATIVE_SAVE)==REHEARSAL_ONLY&&normal.finding(PAIRED_AUTHORITY)==REHEARSAL_ONLY
            &&normal.finding(SESSION)==MISSING&&normal.finding(WRITERS)==INCOMPLETE&&!normal.toString().contains(CANARY));
        ck("missing exact source is gated separately even with paired native and ledger observations",
            check(src(null)).finding(SOURCE)==MISSING&&check(src(null)).finding(PAIRED_AUTHORITY)==REHEARSAL_ONLY);
        ck("mismatched source checkpoint has no impact on accurate native description but cannot pass source",
            check(src(new SourceProof(TARGET,hex(9),STOCK,hex(7),SCOPED_REHEARSAL))).finding(SOURCE)==MISMATCH);
        ck("stock source proof from another save schema or different stock hash is refused",
            check(src(new SourceProof(WRONG_TARGET,MODULE,STOCK,hex(7),SCOPED_REHEARSAL))).finding(SOURCE)==MISMATCH
            &&check(src(new SourceProof(TARGET,MODULE,hex(9),hex(7),SCOPED_REHEARSAL))).finding(SOURCE)==MISMATCH);
        ck("hash match without an independently scoped source classification is incomplete",
            check(src(new SourceProof(TARGET,MODULE,STOCK,hex(7),UNATTESTED))).finding(SOURCE)==INCOMPLETE);
        ck("sealed source claims for another candidate artifact cannot splice into the same native and receipt facts",
            check(src(new SourceProof(TARGET,MODULE,STOCK,hex(6),SCOPED_REHEARSAL))).finding(SOURCE)==MISMATCH);
        ck("canonical save wrong exact lease or wrong save version cannot support protected matching",
            check(sav(new NativeReadback(TARGET,WRONG_LEASE,BASE,CURRENT,SCOPED_REHEARSAL,true,true,true))).finding(NATIVE_SAVE)==MISMATCH
            &&check(sav(new NativeReadback(WRONG_TARGET,L,BASE,CURRENT,SCOPED_REHEARSAL,true,true,true))).finding(PAIRED_AUTHORITY)==MISMATCH);
        ck("older restoration and swapped or unextended pair fail exact ancestry",
            check(sav(new NativeReadback(TARGET,L,BASE,new NativePair(hex(1),hex(3)),SCOPED_REHEARSAL,true,true,true))).finding(NATIVE_SAVE)==MISMATCH
            &&check(sav(new NativeReadback(TARGET,L,BASE,new NativePair(hex(2),hex(1)),SCOPED_REHEARSAL,true,true,true))).finding(NATIVE_SAVE)==MISMATCH);
        ck("missing native force/read, strict codec or same-generation reload withholds paired trust",
            check(sav(new NativeReadback(TARGET,L,BASE,CURRENT,SCOPED_REHEARSAL,false,true,true))).finding(NATIVE_SAVE)==INCOMPLETE
            &&check(sav(new NativeReadback(TARGET,L,BASE,CURRENT,SCOPED_REHEARSAL,true,false,true))).finding(PAIRED_AUTHORITY)==INCOMPLETE
            &&check(sav(new NativeReadback(TARGET,L,BASE,CURRENT,SCOPED_REHEARSAL,true,true,false))).finding(NATIVE_SAVE)==INCOMPLETE);
        ck("protected authority must supply both separately named exact sides, not one row twice",
            check(rec(pair(null))).finding(PAIRED_AUTHORITY)==INCOMPLETE&&check(rec(pair(A))).finding(PAIRED_AUTHORITY)==MISMATCH);
        ck("separate receipt rows with mismatching lease, native bytes or commit timestamp refused",
            check(rec(pair(mirror(WRONG_LEASE,CURRENT,12,"write_b","read_b")))).finding(PAIRED_AUTHORITY)==MISMATCH
            &&check(rec(pair(mirror(L,new NativePair(hex(5),hex(1)),12,"write_b","read_b")))).finding(PAIRED_AUTHORITY)==MISMATCH
            &&check(rec(pair(mirror(L,CURRENT,13,"write_b","read_b")))).finding(PAIRED_AUTHORITY)==MISMATCH);
        ck("identical or crossed producer/read roles cannot imitate protected independent readback",
            check(rec(pair(mirror(L,CURRENT,12,"write_a","read_b")))).finding(PAIRED_AUTHORITY)==MISMATCH
            &&check(rec(pair(mirror(L,CURRENT,12,"write_b","read_a")))).finding(PAIRED_AUTHORITY)==MISMATCH
            &&check(rec(pair(mirror(L,CURRENT,12,"read_a","read_b")))).finding(PAIRED_AUTHORITY)==MISMATCH
            &&check(rec(pair(mirror(L,CURRENT,12,"shared","shared")))).finding(PAIRED_AUTHORITY)==MISMATCH);
        ck("unverified TLS or readback atomicity means matching receipts are advisory only",
            check(rec(new ProtectedReceiptPair(A,B,SCOPED_REHEARSAL,true,false,true))).finding(PAIRED_AUTHORITY)==INCOMPLETE
            &&check(rec(new ProtectedReceiptPair(A,B,SCOPED_REHEARSAL,true,true,false))).finding(PAIRED_AUTHORITY)==INCOMPLETE);
        ck("deployment label on rehearsed bytes cannot upgrade the protected pair",
            check(rec(new ProtectedReceiptPair(A,B,INDEPENDENT_DEPLOYMENT_ATTESTATION,true,true,true))).finding(PAIRED_AUTHORITY)==INCOMPLETE);
        var missing=all(CoverageKind.FENCED_IN_REHEARSAL);missing.remove(WriterPath.DIRECT_ITEMSTACK_AND_COLLECTION_ALIASES);
        ck("even one uncovered inventory alias prevents full native boundary description",
            check(fs(new WriterCoverage(L,SCOPED_REHEARSAL,missing,true))).finding(WRITERS)==INCOMPLETE);
        ck("all claimed writer hooks without independent external process/shared storage scope remain incomplete",
            check(fs(new WriterCoverage(L,SCOPED_REHEARSAL,all(CoverageKind.FENCED_IN_REHEARSAL),false))).finding(WRITERS)==INCOMPLETE);
        ck("all rehearsal fences can never be relabelled deployment evidence",
            check(fs(new WriterCoverage(L,INDEPENDENT_DEPLOYMENT_ATTESTATION,all(CoverageKind.FENCED_IN_REHEARSAL),true))).finding(WRITERS)==INCOMPLETE
            &&check(fs(new WriterCoverage(L,SCOPED_REHEARSAL,all(CoverageKind.FENCED_IN_REHEARSAL),true))).finding(WRITERS)==REHEARSAL_ONLY);
        ck("lookalike writer scope under altered registry lease is independently rejected",
            check(fs(new WriterCoverage(WRONG_LEASE,SCOPED_REHEARSAL,all(CoverageKind.FENCED_IN_REHEARSAL),true))).finding(WRITERS)==MISMATCH);
        ck("writers independently unverified still hold even if exact source matches a declared audited input shape",
            check(new Snapshot(new SourceProof(TARGET,MODULE,STOCK,hex(7),INDEPENDENT_DEPLOYMENT_ATTESTATION),SAVE,RECEIPTS,null,null)).finding(WRITERS)==MISSING);
        ck("source independently missing still holds even if writer coverage shape is individually complete",
            check(new Snapshot(null,SAVE,RECEIPTS,null,new WriterCoverage(L,INDEPENDENT_DEPLOYMENT_ATTESTATION,all(CoverageKind.INDEPENDENTLY_FENCED),true))).finding(SOURCE)==MISSING);
        ck("a stale or missing authenticated session does not become active via native equality",
            check(new Snapshot(PIN,SAVE,RECEIPTS,new SessionEvidence(WRONG_LEASE,SCOPED_REHEARSAL,false),STOCK_ONLY)).finding(SESSION)==MISMATCH
            &&check(new Snapshot(PIN,SAVE,RECEIPTS,new SessionEvidence(L,SCOPED_REHEARSAL,false),STOCK_ONLY)).finding(SESSION)==INCOMPLETE);
    }
}
