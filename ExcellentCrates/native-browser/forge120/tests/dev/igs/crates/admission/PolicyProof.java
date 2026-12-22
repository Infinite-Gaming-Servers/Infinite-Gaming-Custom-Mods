package dev.igs.crates.admission;

import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import static dev.igs.crates.admission.OpeningPolicy.*;

public final class PolicyProof {
    private static final Scope s=new Scope(new UUID(922,23),new UUID(922,24),"recovery-realm","managed-test-epoch");
    private static void yes(String label,boolean condition){
        if(!condition)throw new AssertionError(label);
        System.out.println("PASS P "+label);
    }
    private static StartSettings cfg(String raw){return StartSettings.parse(raw.getBytes(StandardCharsets.UTF_8));}
    private static Before item(int n,boolean vanilla,boolean strict,boolean occupied,boolean legacy){
        return new Before(Mode.ITEM_COST,s,2,!occupied,0,"minecraft:iron_ingot",n,strict,vanilla,legacy,null,null);
    }
    private static Before free(int n,int held,String realm,boolean source){
        return new Before(Mode.FREE_VIRTUAL,s,2,true,-1,null,0,true,false,false,
            new ProtectedCredit(s.owner(),realm,s.epoch(),n,held,source),null);
    }
    private static Before key(boolean consumed,boolean trusted,boolean isolated,UUID owner,String format,boolean legacy){
        return new Before(Mode.ISSUED_KEY,s,2,true,3,"minecraft:trial_key",1,true,false,legacy,null,
            new Issued(new UUID(99,81),owner,s.realm(),s.epoch(),"gold-trial",format,isolated,trusted,trusted,consumed));
    }
    private static final Count unlimited=new Count(0,0);
    private static final Cooldown off=new Cooldown(RewardClock.FIXED_INTERVAL,0,null,0);
    private static final Period none=new Period(PeriodKind.NONE,0,0),fixed=new Period(PeriodKind.FIXED,2,60),
        permanent=new Period(PeriodKind.PERMANENT,2,-1);
    private static Limits policy(long now,Period p,long until,int streak,Count crate,Count owner,Count global,Cooldown cooldown,boolean partial,boolean permit){
        return new Limits(true,permit,true,partial,now,p,until,streak,crate,owner,global,cooldown,off);
    }
    public static void main(String[] args)throws Exception{
        runFixture(Path.of(args[0]),args);
    }
    public static void runFixture(Path fixtureRoot,String[] args)throws Exception{
        Path lab=fixtureRoot.toRealPath();
        yes("absent settings stay off without creating a file",StartSettings.read(lab.resolve("absent.start")).kind()==StartSettings.Kind.DEFAULT_OFF
            &&Files.notExists(lab.resolve("absent.start")));
        yes("explicit off intact",cfg("schema=1\nopening=off\n").kind()==StartSettings.Kind.EXPLICIT_OFF);
        var requested=cfg("schema=1\nopening=on\nmodes=FREE_VIRTUAL,ITEM_COST,ISSUED_KEY\n");
        yes("all distinct modes parse as requested but never activate",requested.kind()==StartSettings.Kind.REQUESTED_BUT_INERT
            &&requested.modes().size()==3);
        yes("request without declared mode refuses",cfg("schema=1\nopening=on\n").kind()==StartSettings.Kind.MALFORMED);
        yes("unknown mode refuses",cfg("schema=1\nopening=on\nmodes=ECONOMY\n").kind()==StartSettings.Kind.MALFORMED);
        yes("duplicate mode refuses",cfg("schema=1\nopening=on\nmodes=ITEM_COST,ITEM_COST").kind()==StartSettings.Kind.MALFORMED);
        yes("duplicate state key cannot change disabled startup",cfg("schema=1\nopening=off\nopening=on").kind()==StartSettings.Kind.MALFORMED);
        yes("unknown key refuses including any injected backend parameter",cfg("schema=1\nopening=on\nendpoint=localhost").kind()==StartSettings.Kind.MALFORMED);
        yes("binary or overlong config refuses",StartSettings.parse(new byte[]{(byte)0xc3,(byte)0x28}).kind()==StartSettings.Kind.MALFORMED
            &&StartSettings.parse(new byte[1025]).kind()==StartSettings.Kind.MALFORMED);
        var real=lab.resolve("content");Files.writeString(real,"schema=1\nopening=off\n");
        var alias=lab.resolve("symlink");Files.createSymbolicLink(alias,real);
        yes("symlink settings cannot stand in for actual file",StartSettings.read(alias).kind()==StartSettings.Kind.MALFORMED);
        var still=StartGate.hold(requested,new StartGate.Observed(true,true,true,true,true));
        yes("even perfect structural observations cannot substitute for real login provenance",still.contains(StartGate.Obstacle.NO_AUTHENTICATED_LOGIN_PROVENANCE));
        yes("even perfect structural observations cannot substitute for scoped canonical stock writer",still.contains(StartGate.Obstacle.NO_FENCED_CANONICAL_STOCK_WRITE_AND_RELOAD));
        yes("even perfect structural observations cannot substitute for independent verified MariaDB authority",still.contains(StartGate.Obstacle.NO_INDEPENDENT_MARIADB_LIVE_AUTHORITY));
        yes("known offline/redirected absence accumulates concrete reasons, never ready",StartGate.hold(requested,
            new StartGate.Observed(false,false,false,false,false)).size()==14);
        yes("three plain native iron match bounded read-only item-cost",shape(item(3,true,true,false,false))==Status.MATCH_READ_ONLY);
        yes("too little iron does not match",shape(item(2,true,true,false,false))==Status.UNSUPPORTED_SHAPE);
        yes("oversized iron does not match",shape(item(65,true,true,false,false))==Status.UNSUPPORTED_SHAPE);
        yes("component-modified iron does not match",shape(item(8,false,true,false,false))==Status.UNSUPPORTED_SHAPE);
        yes("partial or invalid native codec does not match",shape(item(8,true,false,false,false))==Status.INVALID_INPUT);
        yes("occupied award slot does not match",shape(item(8,true,true,true,false))==Status.UNSUPPORTED_SHAPE);
        yes("unrelated imported legacy marker is not a known opening basis",shape(item(8,true,true,false,true))==Status.UNSUPPORTED_SHAPE);
        yes("virtual compares protected source to reserved count without spending",shape(free(2,1,s.realm(),true))==Status.MATCH_READ_ONLY);
        yes("fully reserved virtual quantity refuses",shape(free(2,2,s.realm(),true))==Status.SOURCE_UNVERIFIED);
        yes("wrong source realm and unverified funding refuse independently",shape(free(2,1,"another-realm",true))==Status.SOURCE_UNVERIFIED
            &&shape(free(2,1,s.realm(),false))==Status.SOURCE_UNVERIFIED);
        var f="igs.crates.physical.v1";
        yes("bounded key classification needs isolated exact protected serial and owner",shape(key(false,true,true,s.owner(),f,false))==Status.MATCH_READ_ONLY);
        yes("consumed serial refuses",shape(key(true,true,true,s.owner(),f,false))==Status.SOURCE_UNVERIFIED);
        yes("unprotected or mixed physical-key carrier refuses",shape(key(false,false,true,s.owner(),f,false))==Status.SOURCE_UNVERIFIED
            &&shape(key(false,true,false,s.owner(),f,false))==Status.SOURCE_UNVERIFIED);
        yes("wrong physical key owner refuses",shape(key(false,true,true,new UUID(922,85),f,false))==Status.SOURCE_UNVERIFIED);
        yes("historical QA key format cannot become deployed issuer authority",shape(key(false,true,true,s.owner(),"igs.qa.physical.v1",false))==Status.SOURCE_UNVERIFIED);
        yes("old category-only plugin key cannot be silently reissued",shape(key(false,true,true,s.owner(),f,true))==Status.UNSUPPORTED_SHAPE);
        yes("bounded fixed cap remains held at exact upstream deadline",limits(policy(5000,fixed,5000,2,unlimited,unlimited,unlimited,off,false,true))==Status.LIMIT_HOLD);
        yes("bounded fixed cap expires strictly after deadline",limits(policy(5001,fixed,5000,2,unlimited,unlimited,unlimited,off,false,true))==Status.MATCH_READ_ONLY);
        yes("permanent cap does not expire",limits(policy(Long.MAX_VALUE,permanent,-1,2,unlimited,unlimited,unlimited,off,false,true))==Status.LIMIT_HOLD);
        yes("clean initialized bounded period has no streak",limits(policy(5000,fixed,0,0,unlimited,unlimited,unlimited,off,false,true))==Status.MATCH_READ_ONLY);
        yes("invalid negative fixed anchor or streak without window refuses",limits(policy(5000,fixed,-1,2,unlimited,unlimited,unlimited,off,false,true))==Status.POLICY_UNVERIFIED
            &&limits(policy(5000,fixed,0,1,unlimited,unlimited,unlimited,off,false,true))==Status.POLICY_UNVERIFIED);
        yes("expired period cannot erase separate persistent crate cap",limits(policy(5001,fixed,5000,2,new Count(2,2),unlimited,unlimited,off,false,true))==Status.LIMIT_HOLD);
        yes("rolling reward owner and global caps are checked separately",limits(policy(5000,none,0,0,unlimited,new Count(1,1),unlimited,off,false,true))==Status.LIMIT_HOLD
            &&limits(policy(5000,none,0,0,unlimited,unlimited,new Count(1,1),off,false,true))==Status.LIMIT_HOLD);
        yes("permission denial and outstanding custody are not eligible",limits(policy(5000,none,0,0,unlimited,unlimited,unlimited,off,false,false))==Status.POLICY_UNVERIFIED
            &&limits(policy(5000,none,0,0,unlimited,unlimited,unlimited,off,true,true))==Status.POLICY_UNVERIFIED);
        long start=Instant.parse("2026-03-08T05:30:00Z").toEpochMilli(), edge=Instant.parse("2026-03-09T04:00:00Z").toEpochMilli();
        var daily=new Cooldown(RewardClock.DAILY_ZONE,0,"America/New_York",start);
        yes("next configured midnight observes DST transition and exact deadline hold",daily.until()==edge
            &&limits(policy(edge,none,0,0,unlimited,unlimited,unlimited,daily,false,true))==Status.LIMIT_HOLD);
        yes("daily reward interval ends strictly after local midnight",limits(policy(edge+1,none,0,0,unlimited,unlimited,unlimited,daily,false,true))==Status.MATCH_READ_ONLY);
        yes("unrecognized zone cannot be interpreted as server local time",limits(policy(edge,none,0,0,unlimited,unlimited,unlimited,
            new Cooldown(RewardClock.DAILY_ZONE,0,"not-a-time-zone",start),false,true))==Status.POLICY_UNVERIFIED);
        yes("future database-completion time is refused, not clamped",limits(policy(5000,none,0,0,unlimited,unlimited,unlimited,
            new Cooldown(RewardClock.FIXED_INTERVAL,10,null,5001),false,true))==Status.POLICY_UNVERIFIED);
    }
}
