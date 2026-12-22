package dev.igs.crates.admission;

import java.util.*;
import dev.igs.crates.policy.CustodyFacts;
import dev.igs.crates.policy.ProtectedSaveVerification;

/** Internal read-only verdict. There is deliberately no authorization, grant or ready state. */
final class StartGate {
    enum Obstacle {
        DEFAULT_DISABLED, EXPLICITLY_DISABLED, INVALID_CONFIGURATION, UNSUPPORTED_LOADER_OR_SAVE_SCHEMA,
        NOT_DEDICATED_ONLINE_SERVER, NOT_SERVER_THREAD, PLAYER_DIRECTORY_NOT_CANONICAL, NO_EXACT_STOCK_REGISTRY_PLAYER,
        NO_AUTHENTICATED_LOGIN_PROVENANCE, NO_FENCED_CANONICAL_STOCK_WRITE_AND_RELOAD, NO_INDEPENDENT_MARIADB_LIVE_AUTHORITY,
        SOURCE_PROOF_UNVERIFIED, EXTERNAL_WRITER_LIMITS_UNVERIFIED, NO_PROTECTED_SAVE_PROVIDER,
        FORGE_STOCK_SAVE_REQUIRES_CONNECTION, FORGE_SAVING_EVENT_NOT_DURABLE, FORGE_BACKUP_NOT_STOCK_RELOAD_AUTHORITY
    }
    record Observed(boolean exactTarget,boolean dedicatedOnline,boolean serverThread,boolean saveDirectory,boolean currentRegistry) {}
    private StartGate(){}
    static Set<Obstacle> hold(StartSettings settings,Observed observed){
        return hold(settings,observed,ProtectedSaveVerification.unavailable());
    }
    static Set<Obstacle> hold(StartSettings settings,Observed observed,ProtectedSaveVerification.Report inspection){
        var o=EnumSet.noneOf(Obstacle.class);
        CustodyFacts.missingLiveAuthority().forEach(authority->o.add(switch(authority){
            case AUTHENTICATED_SESSION_PROVENANCE->Obstacle.NO_AUTHENTICATED_LOGIN_PROVENANCE;
            case FENCED_CANONICAL_SAVE_AND_RELOAD->Obstacle.NO_FENCED_CANONICAL_STOCK_WRITE_AND_RELOAD;
            case INDEPENDENT_MARIADB->Obstacle.NO_INDEPENDENT_MARIADB_LIVE_AUTHORITY;
        }));
        if(inspection.finding(ProtectedSaveVerification.Gate.SOURCE)!=ProtectedSaveVerification.Finding.MATCHES_READ_ONLY)
            o.add(Obstacle.SOURCE_PROOF_UNVERIFIED);
        if(inspection.finding(ProtectedSaveVerification.Gate.WRITERS)!=ProtectedSaveVerification.Finding.MATCHES_READ_ONLY)
            o.add(Obstacle.EXTERNAL_WRITER_LIMITS_UNVERIFIED);
        if(inspection.finding(ProtectedSaveVerification.Gate.NATIVE_SAVE)==ProtectedSaveVerification.Finding.MISSING)
            o.add(Obstacle.NO_PROTECTED_SAVE_PROVIDER);
        o.add(Obstacle.FORGE_STOCK_SAVE_REQUIRES_CONNECTION);
        o.add(Obstacle.FORGE_SAVING_EVENT_NOT_DURABLE);
        o.add(Obstacle.FORGE_BACKUP_NOT_STOCK_RELOAD_AUTHORITY);
        switch(settings.kind()){
            case DEFAULT_OFF -> o.add(Obstacle.DEFAULT_DISABLED);
            case EXPLICIT_OFF -> o.add(Obstacle.EXPLICITLY_DISABLED);
            case MALFORMED -> o.add(Obstacle.INVALID_CONFIGURATION);
            case REQUESTED_BUT_INERT -> { }
        }
        if(!observed.exactTarget())o.add(Obstacle.UNSUPPORTED_LOADER_OR_SAVE_SCHEMA);
        if(!observed.dedicatedOnline())o.add(Obstacle.NOT_DEDICATED_ONLINE_SERVER);
        if(!observed.serverThread())o.add(Obstacle.NOT_SERVER_THREAD);
        if(!observed.saveDirectory())o.add(Obstacle.PLAYER_DIRECTORY_NOT_CANONICAL);
        if(!observed.currentRegistry())o.add(Obstacle.NO_EXACT_STOCK_REGISTRY_PLAYER);
        return Collections.unmodifiableSet(o);
    }
}
