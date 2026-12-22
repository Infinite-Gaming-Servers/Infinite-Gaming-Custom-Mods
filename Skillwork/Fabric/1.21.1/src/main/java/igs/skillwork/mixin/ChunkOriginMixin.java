// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.mixin;

import java.util.HashSet;
import java.util.Set;
import igs.skillwork.FreshChunk;
import igs.skillwork.ArchaeologyObservation;
import igs.skillwork.SuperCoalObservation;
import igs.skillwork.MiningObservation;
import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value=class_2818.class,remap=false)
abstract class ChunkOriginMixin implements FreshChunk {
    @Unique private boolean skillwork$fresh, skillwork$closed;
    @Unique private Set<Long> skillwork$tainted;
    @Override public synchronized void skillwork$generatedFromStockNoise(){if(!skillwork$closed)skillwork$fresh=true;}
    @Override public synchronized void skillwork$closeOrigin(){skillwork$closed=true;skillwork$tainted=null;}
    @Override public synchronized boolean skillwork$eligible(long pos){
        return skillwork$fresh&&!skillwork$closed&&(skillwork$tainted==null||!skillwork$tainted.contains(pos));
    }

    @Inject(method="method_12010(Lnet/minecraft/class_2338;Lnet/minecraft/class_2680;Z)Lnet/minecraft/class_2680;",
        at=@At("HEAD"),require=1,remap=false)
    private void skillwork$observeFullChunkWrite(class_2338 x,class_2680 next,boolean moving,CallbackInfoReturnable<class_2680> cb){
        ArchaeologyObservation.wrote((class_2818)(Object)this,x);
        SuperCoalObservation.wrote((class_2818)(Object)this,x);
        MiningObservation.mutation((class_2818)(Object)this,x,next);
        if(!MiningObservation.enabled()||!MiningObservation.tracked(next))return;
        if(MiningObservation.redstone(next)&&MiningObservation.litTransition(((class_2818)(Object)this).method_8320(x),next))return;
        synchronized(this){
            if(skillwork$closed)return;
            if(skillwork$tainted==null)skillwork$tainted=new HashSet<>();
            if(skillwork$tainted.size()>=4096){skillwork$closeOrigin();return;}
            skillwork$tainted.add(x.method_10063());
        }
    }
}
