package dev.igs.recovery;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.*;
import net.minecraft.server.MinecraftServer;
import dev.igs.recovery.mixin.StockSaverAccess;

/** Separate test-only save shim. Never packaged in the disabled admission candidate. */
public final class SyntheticOwner {
    static final UUID OWNER=new UUID(0x437261746573L,0x4d69786564L);
    private record Once(MinecraftServer server,class_3222 actor,class_1661 inventory,AtomicBoolean used){}
    private static final ThreadLocal<Once> ALLOWED=new ThreadLocal<>();
    private SyntheticOwner(){}
    static boolean detachedShape(MinecraftServer s,class_3222 p) {
        return s!=null&&s.getClass()==class_6306.class&&s.method_18854()&&p!=null&&p.getClass()==class_3222.class
            &&OWNER.equals(p.method_5667())&&p.field_13987==null&&p.method_51469().method_8503()==s
            &&s.method_3847(p.method_51469().method_27983())==p.method_51469()
            &&p.method_51469().method_18766(q->OWNER.equals(q.method_5667())).isEmpty();
    }
    static boolean exact(MinecraftServer s,class_3222 p) {
        return detachedShape(s,p)&&s.method_3760().method_14602(OWNER)==null
            &&s.method_3760().method_14571().stream().noneMatch(q->OWNER.equals(q.method_5667()));
    }
    public static boolean denyWrite(class_29 h,class_1657 p) {
        if(!OWNER.equals(p.method_5667()))return false;
        if(StockCustody.permitHead(h,p))return false;
        var q=ALLOWED.get();
        return q==null||((StockSaverAccess)q.server().method_3760()).igs$fixtureSaveHandler()!=h||q.actor()!=p||q.inventory()!=p.method_31548()||!exact(q.server(),q.actor())||!q.used().compareAndSet(false,true);
    }
    static boolean baseline(MinecraftServer s,class_3222 p){return !MixedFreeze.held()&&once(s,p);}
    static boolean mutation(MixedFreeze.Frozen f){return MixedFreeze.authorizeSave(f)&&once(f.server(),f.actor());}
    private static boolean once(MinecraftServer server,class_3222 actor) {
        if(!Boolean.getBoolean("igs.crates.native-timer.private-qa")||!exact(server,actor)||ALLOWED.get()!=null)
            return false;
        var q=new Once(server,actor,actor.method_31548(),new AtomicBoolean());
        ALLOWED.set(q);
        try{
            ((StockSaverAccess)server.method_3760()).igs$fixtureSave(actor);
            // The head was reached; this return is deliberately not a durability or success signal.
            return q.used().get();
        }finally{ALLOWED.remove();}
    }
    static void attemptedStale(MinecraftServer server,class_3222 stale){
        ((StockSaverAccess)server.method_3760()).igs$fixtureSave(stale);
    }
}
