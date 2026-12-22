package dev.igs.crates.admission;

import java.time.*;
import java.util.*;
import dev.igs.crates.policy.OpeningTiming;

/**
 * Read-only reconstructed compatibility classifier; never supplies an entitlement, draw,
 * mutation, persistence acknowledgment, or grant. Callers must not treat MATCH as authority.
 */
final class OpeningPolicy {
    private OpeningPolicy() {}
    static final int AWARD=2, MATERIAL=0, KEY=3, DEBIT=3;
    enum Mode { FREE_VIRTUAL, ITEM_COST, ISSUED_KEY }
    enum Status { MATCH_READ_ONLY, INVALID_INPUT, UNSUPPORTED_SHAPE, SOURCE_UNVERIFIED, POLICY_UNVERIFIED, LIMIT_HOLD }
    enum PeriodKind { NONE, FIXED, PERMANENT }
    enum RewardClock { FIXED_INTERVAL, DAILY_ZONE }
    record Scope(UUID owner,UUID attempt,String realm,String epoch){
        boolean exact(){
            return owner!=null&&attempt!=null&&realm!=null&&realm.matches("[a-z][a-z0-9_-]{0,47}")&&epoch!=null&&epoch.matches("[A-Za-z0-9_-]{16,96}");
        }
    }
    record Before(Mode mode,Scope scope,int awardSlot,boolean awardEmpty,int chargeSlot,String nativeId,int nativeCount,
        boolean completeNativeCodec,boolean exactVanillaStack,boolean anyLegacyCredential,ProtectedCredit credit,Issued issued){}
    record ProtectedCredit(UUID owner,String realm,String epoch,int rawBalance,int reserved,boolean sourceMatched){}
    record Issued(UUID serial,UUID owner,String realm,String epoch,String category,String format,
        boolean isolatedNativeTag,boolean categoryAndFormatApproved,boolean independentlyIssued,boolean alreadyConsumed){}
    record Period(PeriodKind kind,int max,int seconds) {
        boolean exact(){
            if (kind==null) return false;
            return switch(kind){
                case NONE -> max==0&&seconds==0;
                case FIXED -> max>=1&&max<=99999&&seconds>=1&&seconds<=2592000;
                case PERMANENT -> max>=1&&max<=99999&&seconds==-1;
            };
        }
    }
    record Count(int cap,long consumed){
        boolean valid(){return cap>=0&&cap<=99999&&consumed>=0;}
        boolean exhausted(){return cap!=0&&consumed>=cap;}
    }
    record Cooldown(RewardClock clock,int seconds,String zone,long lastCompletionMillis){
        boolean exact(){
            if(clock==null||lastCompletionMillis<0)return false;
            if(clock==RewardClock.FIXED_INTERVAL)return zone==null&&seconds>=0&&seconds<=2592000;
            if(seconds!=0||zone==null||!ZoneId.getAvailableZoneIds().contains(zone))return false;
            try{return ZoneId.of(zone).getId().equals(zone);}catch(DateTimeException bad){return false;}
        }
        long until(){
            return clock==RewardClock.FIXED_INTERVAL?Math.addExact(lastCompletionMillis,Math.multiplyExact(seconds,1000L)):
                new OpeningTiming.Daily(zone).next(lastCompletionMillis);
        }
    }
    record Limits(boolean exactPolicy,boolean permissionEligible,boolean exactDurableSource,boolean pendingOrPartial,long dbClockMillis,
                   Period period,long periodUntil,int streak,Count crateLifetime,Count rewardOwner,Count rewardGlobal,
                   Cooldown ownerCooldown,Cooldown globalCooldown) { }
    static Status shape(Before s){
        if(s==null||s.mode()==null||s.scope()==null||!s.scope().exact()||!s.completeNativeCodec())return Status.INVALID_INPUT;
        if(s.awardSlot()!=AWARD||!s.awardEmpty()||s.anyLegacyCredential())return Status.UNSUPPORTED_SHAPE;
        return switch(s.mode()){
            case FREE_VIRTUAL -> free(s);
            case ITEM_COST -> item(s);
            case ISSUED_KEY -> key(s);
        };
    }
    private static Status free(Before s){
        if(s.chargeSlot()!=-1||s.nativeId()!=null||s.nativeCount()!=0||s.issued()!=null)return Status.UNSUPPORTED_SHAPE;
        var c=s.credit();var x=s.scope();
        if(c==null||!c.sourceMatched()||!x.owner().equals(c.owner())||!x.realm().equals(c.realm())||!x.epoch().equals(c.epoch())
            ||c.rawBalance()<0||c.reserved()<0||c.reserved()>=c.rawBalance()) return Status.SOURCE_UNVERIFIED;
        return Status.MATCH_READ_ONLY;
    }
    private static Status item(Before s){
        return s.chargeSlot()==MATERIAL&&"minecraft:iron_ingot".equals(s.nativeId())&&s.exactVanillaStack()
            &&s.nativeCount()>=DEBIT&&s.nativeCount()<=64&&s.credit()==null&&s.issued()==null
            ?Status.MATCH_READ_ONLY:Status.UNSUPPORTED_SHAPE;
    }
    private static Status key(Before s){
        var k=s.issued();var x=s.scope();
        if(s.chargeSlot()!=KEY||!"minecraft:trial_key".equals(s.nativeId())||s.nativeCount()!=1||s.credit()!=null)
            return Status.UNSUPPORTED_SHAPE;
        if(k==null||k.serial()==null||!k.isolatedNativeTag()||!k.categoryAndFormatApproved()||!k.independentlyIssued()||k.alreadyConsumed()
            ||!x.owner().equals(k.owner())||!x.realm().equals(k.realm())||!x.epoch().equals(k.epoch())
            ||k.category()==null||!k.category().matches("[a-z][a-z0-9_-]{0,63}")||!"igs.crates.physical.v1".equals(k.format()))
            return Status.SOURCE_UNVERIFIED;
        // An independently approved installed issuer is absent. This is a typed compatibility result only.
        return Status.MATCH_READ_ONLY;
    }
    static Status limits(Limits l){
        if(l==null||!l.exactPolicy()||!l.permissionEligible()||!l.exactDurableSource()||l.pendingOrPartial()||l.dbClockMillis()<=0
                ||l.period()==null||!l.period().exact()||l.streak()<0||l.streak()>100000
                ||l.crateLifetime()==null||!l.crateLifetime().valid()||l.rewardOwner()==null||!l.rewardOwner().valid()
                ||l.rewardGlobal()==null||!l.rewardGlobal().valid()||l.ownerCooldown()==null||!l.ownerCooldown().exact()
                ||l.globalCooldown()==null||!l.globalCooldown().exact())return Status.POLICY_UNVERIFIED;
        var p=l.period();long now=l.dbClockMillis();long end=l.periodUntil();
        boolean invalid=switch(p.kind()){
            case NONE -> end!=0||l.streak()!=0;
            case FIXED -> end<0||(end==0)!=(l.streak()==0);
            case PERMANENT -> end!=0&&end!=-1||(end==0)!=(l.streak()==0);
        };
        if(invalid||l.ownerCooldown().lastCompletionMillis()>now||l.globalCooldown().lastCompletionMillis()>now)return Status.POLICY_UNVERIFIED;
        int effective=p.kind()==PeriodKind.NONE?0:new OpeningTiming.Window(end,l.streak()).at(now).streak();
        if(p.kind()!=PeriodKind.NONE&&effective>=p.max()||l.crateLifetime().exhausted()||l.rewardOwner().exhausted()
                ||l.rewardGlobal().exhausted())return Status.LIMIT_HOLD;
        try{
            if(waiting(l.ownerCooldown(),now)||waiting(l.globalCooldown(),now))return Status.LIMIT_HOLD;
        }catch(DateTimeException|ArithmeticException malformed){return Status.POLICY_UNVERIFIED;}
        return Status.MATCH_READ_ONLY;
    }
    private static boolean waiting(Cooldown c,long now){
        return c.lastCompletionMillis()!=0&&(c.clock()!=RewardClock.FIXED_INTERVAL||c.seconds()!=0)&&now<=c.until();
    }
}
