package dev.igs.recovery;

import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.*;
import net.minecraft.server.MinecraftServer;
import static dev.igs.recovery.MixedCustodyProof.*;

/** Test-only single owner, stock setter/save barriers, not a general mutable-inventory or external writer fence. */
public final class MixedFreeze {
    record Frozen(MinecraftServer server,class_3222 actor,class_1661 inventory,Quote quote,boolean recovery,
            AtomicBoolean applied,AtomicBoolean saved){}
    private record Setter(Frozen f,int slot,class_1799 stack){}
    private static final ThreadLocal<Setter> STEPPER=new ThreadLocal<>();
    private static volatile Frozen current;
    private MixedFreeze(){}
    static boolean held(){return current!=null;}
    static Frozen hold(MinecraftServer s,class_3222 p,Quote q,boolean recovery){
        if(!SyntheticOwner.exact(s,p)||current!=null||!SyntheticOwner.OWNER.equals(q.owner()))throw new IllegalStateException("No exact owner for freeze");
        var f=new Frozen(s,p,p.method_31548(),q,recovery,new AtomicBoolean(),new AtomicBoolean());current=f;return f;
    }
    static boolean active(Frozen f){
        return f!=null&&current==f&&SyntheticOwner.exact(f.server(),f.actor())&&f.actor().method_31548()==f.inventory();
    }
    public static boolean denySetter(class_1661 inventory,int slot,class_1799 item){
        var f=current;
        if(f==null||inventory!=f.inventory())return false;
        var p=STEPPER.get();
        return p==null||p.f()!=f||p.slot()!=slot||p.stack()!=item||!active(f)||f.recovery();
    }
    private static void set(Frozen f,int n,class_1799 item){
        if(STEPPER.get()!=null||!active(f)||f.recovery())throw new IllegalStateException("Wrong native stock setter boundary");
        STEPPER.set(new Setter(f,n,item));
        try{f.inventory().method_5447(n,item);}finally{STEPPER.remove();}
        if(f.inventory().method_5438(n)!=item)throw new IllegalStateException("Setting exact native stock failed");
    }
    static boolean stage(Frozen f){
        if(!active(f)||f.recovery()||!f.applied().compareAndSet(false,true))return false;
        var q=f.quote();
        switch(q.mode()){
            case FREE_VIRTUAL->{}
            case ITEM_COST->set(f,ITEM_SLOT,q.count()==TAKE?class_1799.field_8037:new class_1799(class_1802.field_8620,q.count()-TAKE));
            case ISSUED_KEY->set(f,KEY_SLOT,class_1799.field_8037);
        }
        set(f,q.award(),NativeMixedWitness.reward(q));
        return true;
    }
    static boolean authorizeSave(Frozen f){
        return active(f)&&!f.recovery()&&f.applied().get()&&f.saved().compareAndSet(false,true);
    }
    static boolean release(Frozen f,Observation approval,Result ack)throws Exception{
        if(!active(f)||!f.quote().equals(approval.quote())||(ack!=Result.RECORDED_ONLY&&ack!=Result.HISTORICAL_ONLY)
            ||(!f.recovery()&&(!f.applied().get()||!f.saved().get()))
            ||!approval.equals(NativeMixedWitness.exact(NativeMixedWitness.paired(f.server(),false),f.quote())))return false;
        current=null;return true;
    }
}
