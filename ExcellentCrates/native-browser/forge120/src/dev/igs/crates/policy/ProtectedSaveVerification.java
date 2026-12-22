package dev.igs.crates.policy;

import java.util.*;
import dev.igs.crates.policy.CustodyFacts.NativePair;

/**
 * Off-thread collected, read-only evidence boundary. A structural match never becomes a write permit.
 * The installed candidate does not discover/connect providers; it calls only unavailable().
 */
public final class ProtectedSaveVerification {
    public enum Origin { UNATTESTED, SCOPED_REHEARSAL, INDEPENDENT_DEPLOYMENT_ATTESTATION }
    public enum Gate { SOURCE, NATIVE_SAVE, PAIRED_AUTHORITY, SESSION, WRITERS, ROUTE }
    public enum Finding { MISSING, REFUSED, MISMATCH, INCOMPLETE, REHEARSAL_ONLY, MATCHES_READ_ONLY, HARD_DISABLED }
    public enum WriterPath {
        NATIVE_CANONICAL_WRITE, NATIVE_LOAD_AND_OLDER_RESTORE, EXACT_CURRENT_SESSION_TRANSFERS,
        VANILLA_INVENTORY_MUTATION, DIRECT_ITEMSTACK_AND_COLLECTION_ALIASES, OTHER_MOD_SAVE_OR_INVENTORY_WRITE,
        EXTERNAL_HOST_OR_PROCESS_WRITE, SHARED_STORAGE_WRITER
    }
    public enum CoverageKind { OBSERVED_ONLY, FENCED_IN_REHEARSAL, INDEPENDENTLY_FENCED }
    public enum ReceiptSide { GAME_RECORD, PROTECTED_MIRROR }
    private static final String PINNED_MODULE_SOURCE="7bb245e5b48e8bc9ee8285ee1c75104c514ac24686975d7cdf399196a1428c3d";
    private static final String PINNED_STOCK_SOURCE="96b670de4a5f79a6df33d6577d74531da8be6f487daa262f2037a0ed1e7b7838";
    public static final Target TARGET=new Target("forge","1.20.1","47.4.23","net.minecraftforge+20230612.114412",3125);
    private ProtectedSaveVerification(){}

    public record Target(String loader,String game,String loaderVersion,String apiVersion,int saveVersion){
        public Target{
            if(!label(loader)||!label(game)||!label(loaderVersion)||!label(apiVersion)||saveVersion<1||saveVersion>100_000)
                throw new IllegalArgumentException("Invalid target version");
        }
    }
    public record SourceProof(Target target,String moduleSource,String stockSource,String candidateDigest,Origin origin){
        public SourceProof{
            if(target==null||!hash(moduleSource)||!hash(stockSource)||!hash(candidateDigest)||origin==null)throw new IllegalArgumentException("Invalid source fact");
        }
    }
    public record Lineage(UUID owner,String realm,String epoch,UUID session,UUID lease,UUID attempt,long generation,String binding,String candidateDigest) {
        public Lineage{
            if(owner==null||!label(realm)||!label(epoch)||session==null||lease==null||attempt==null||generation<2||!hash(binding)||!hash(candidateDigest))
                throw new IllegalArgumentException("Invalid protected lineage");
        }
    }
    public record Request(Target target,Lineage lineage,NativePair prior){
        public Request{
            if(target==null||lineage==null||prior==null)throw new IllegalArgumentException("Invalid native readback request");
        }
    }
    public record NativeReadback(Target target,Lineage lineage,NativePair prior,NativePair canonical,Origin origin,
                                 boolean canonicalAndBackupIndependentlyRead,boolean matchedStrictNativeCodec,boolean sameGenerationAfterReload){
        public NativeReadback{
            if(target==null||lineage==null||prior==null||canonical==null||origin==null)throw new IllegalArgumentException("Invalid native evidence");
        }
    }
    public record LedgerView(ReceiptSide side,Lineage lineage,NativePair pair,long commitClock,String authorityId,String readerId){
        public LedgerView{
            if(side==null||lineage==null||pair==null||commitClock<1||!label(authorityId)||!label(readerId))
                throw new IllegalArgumentException("Invalid receipt view");
        }
    }
    public record ProtectedReceiptPair(LedgerView game,LedgerView mirror,Origin origin,boolean independentlyObservedReadback,
                                       boolean verifiedScopedTls,boolean immutablePairedReadback){
        public ProtectedReceiptPair{if(origin==null)throw new IllegalArgumentException("Invalid receipt origin");}
    }
    public record SessionEvidence(Lineage lineage,Origin origin,boolean matchedAuthenticatedCurrentOwner){
        public SessionEvidence{if(lineage==null||origin==null)throw new IllegalArgumentException("Invalid session evidence");}
    }
    public record WriterCoverage(Lineage lineage,Origin origin,Map<WriterPath,CoverageKind> protectedPaths,boolean independentExternalWriterBoundary){
        public WriterCoverage{
            if(lineage==null||origin==null||protectedPaths==null)throw new IllegalArgumentException("Invalid writer scope");
            protectedPaths=Map.copyOf(protectedPaths);
        }
    }
    /** Null slots mean unavailable; factories intentionally never fetch secrets, native files, or live receipts. */
    public record Snapshot(SourceProof source,NativeReadback nativeSave,ProtectedReceiptPair receipts,SessionEvidence session,WriterCoverage writers){}
    /** An optional provider is a read-cache dependency contract. It cannot register, alter, or activate a route. */
    @FunctionalInterface public interface CachedInspection {
        Optional<Snapshot> capturePreviouslyCollected(Request request);
    }
    public static final class Report {
        private final Map<Gate,Finding> findings;
        private Report(Map<Gate,Finding> findings){
            if(!findings.keySet().equals(EnumSet.allOf(Gate.class))||findings.get(Gate.ROUTE)!=Finding.HARD_DISABLED)
                throw new IllegalArgumentException("Only a complete held diagnostic is valid");
            this.findings=Collections.unmodifiableMap(new EnumMap<>(findings));
        }
        public Finding finding(Gate g){return findings.get(Objects.requireNonNull(g));}
        @Override public String toString(){return findings.toString();} // Never narrate supplied evidence, IDs, names, or provider exceptions.
    }
    private static boolean label(String s){return s!=null&&s.matches("[A-Za-z0-9+_.-]{1,96}");}
    private static boolean hash(String s){return s!=null&&s.matches("[a-f0-9]{64}");}
    private static Report empty(Finding status){
        var out=new EnumMap<Gate,Finding>(Gate.class);
        for(var g:Gate.values())out.put(g,status);
        out.put(Gate.ROUTE,Finding.HARD_DISABLED);return new Report(out);
    }
    public static Report unavailable(){return empty(Finding.MISSING);}
    /** Explicit diagnostic use only. The installed entrypoint never calls any provider. */
    public static Report inspect(Request request,CachedInspection available){
        if(request==null||available==null)return unavailable();
        if(!TARGET.equals(request.target()))return empty(Finding.MISMATCH);
        try{return available.capturePreviouslyCollected(request).map(e->assess(request,e)).orElseGet(ProtectedSaveVerification::unavailable);}
        catch(RuntimeException refused){return empty(Finding.REFUSED);}
    }
    private static Finding confidence(Origin o){
        return switch(o){
            case UNATTESTED -> Finding.INCOMPLETE;
            case SCOPED_REHEARSAL -> Finding.REHEARSAL_ONLY;
            case INDEPENDENT_DEPLOYMENT_ATTESTATION -> Finding.MATCHES_READ_ONLY;
        };
    }
    private static Report assess(Request r,Snapshot s){
        final var data=new EnumMap<Gate,Finding>(Gate.class);
        final Finding source=source(r,s.source());data.put(Gate.SOURCE,source);
        final Finding nativeSave=nativeReadback(r,s.nativeSave());data.put(Gate.NATIVE_SAVE,nativeSave);
        data.put(Gate.PAIRED_AUTHORITY,receipt(r,s.nativeSave(),nativeSave,s.receipts()));
        data.put(Gate.SESSION,session(r,s.session()));
        data.put(Gate.WRITERS,writers(r,s.writers()));
        data.put(Gate.ROUTE,Finding.HARD_DISABLED);
        return new Report(data);
    }
    private static Finding source(Request r,SourceProof p){
        if(p==null)return Finding.MISSING;
        if(!r.target().equals(p.target())||!PINNED_MODULE_SOURCE.equals(p.moduleSource())||!PINNED_STOCK_SOURCE.equals(p.stockSource())
            ||!r.lineage().candidateDigest().equals(p.candidateDigest()))return Finding.MISMATCH;
        return confidence(p.origin());
    }
    private static Finding nativeReadback(Request r,NativeReadback e){
        if(e==null)return Finding.MISSING;
        if(!r.target().equals(e.target())||!r.lineage().equals(e.lineage())||!r.prior().equals(e.prior())
            ||!CustodyFacts.extendsExact(r.prior(),e.canonical()))return Finding.MISMATCH;
        if(!e.canonicalAndBackupIndependentlyRead()||!e.matchedStrictNativeCodec()||!e.sameGenerationAfterReload())return Finding.INCOMPLETE;
        return confidence(e.origin());
    }
    private static Finding receipt(Request r,NativeReadback e,Finding nativeStatus,ProtectedReceiptPair p){
        if(p==null)return Finding.MISSING;
        if(p.game()==null||p.mirror()==null||e==null||nativeStatus==Finding.INCOMPLETE||nativeStatus==Finding.MISSING)return Finding.INCOMPLETE;
        if(nativeStatus==Finding.MISMATCH)return Finding.MISMATCH;
        var a=p.game();var b=p.mirror();
        if(a.side()!=ReceiptSide.GAME_RECORD||b.side()!=ReceiptSide.PROTECTED_MIRROR||!a.lineage().equals(r.lineage())||!b.lineage().equals(r.lineage())
           ||!a.pair().equals(e.canonical())||!b.pair().equals(e.canonical())||a.commitClock()!=b.commitClock()
           ||new HashSet<>(List.of(a.authorityId(),b.authorityId(),a.readerId(),b.readerId())).size()!=4)
            return Finding.MISMATCH;
        if(!p.independentlyObservedReadback()||!p.verifiedScopedTls()||!p.immutablePairedReadback())return Finding.INCOMPLETE;
        // A historical native image cannot become installed authority via a stronger label on its SQL copies.
        if(nativeStatus==Finding.REHEARSAL_ONLY&&p.origin()==Origin.INDEPENDENT_DEPLOYMENT_ATTESTATION)return Finding.INCOMPLETE;
        return confidence(p.origin());
    }
    private static Finding writers(Request r,WriterCoverage c){
        if(c==null)return Finding.MISSING;
        if(!r.lineage().equals(c.lineage()))return Finding.MISMATCH;
        if(!c.independentExternalWriterBoundary()||!c.protectedPaths().keySet().equals(EnumSet.allOf(WriterPath.class))
           ||c.protectedPaths().containsValue(CoverageKind.OBSERVED_ONLY))return Finding.INCOMPLETE;
        if(c.origin()==Origin.INDEPENDENT_DEPLOYMENT_ATTESTATION&&c.protectedPaths().containsValue(CoverageKind.FENCED_IN_REHEARSAL))return Finding.INCOMPLETE;
        return confidence(c.origin());
    }
    private static Finding session(Request r,SessionEvidence e){
        if(e==null)return Finding.MISSING;
        if(!r.lineage().equals(e.lineage()))return Finding.MISMATCH;
        return e.matchedAuthenticatedCurrentOwner()?confidence(e.origin()):Finding.INCOMPLETE;
    }
}
