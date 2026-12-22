// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.legacy119.mixin;
import igs.skillwork.legacy119.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
@Mixin(value=LevelChunk.class,remap=false)
abstract class FullProvenance implements NativeSites {
    @Unique private volatile SiteEvidence sw119$trace;
    public synchronized SiteEvidence skillwork$sites(){if(sw119$trace==null)sw119$trace=new SiteEvidence();return sw119$trace;}
    @Inject(method="<init>(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/ProtoChunk;Lnet/minecraft/world/level/chunk/LevelChunk$PostLoadProcessor;)V",at=@At("RETURN"),require=1,allow=1)
    private void sw119$promoted(ServerLevel w,ProtoChunk p,LevelChunk.PostLoadProcessor proc,CallbackInfo cb){
        if(NativeGeneration.ENABLED&&p.getClass()==ProtoChunk.class&&p.getPos().equals(((LevelChunk)(Object)this).getPos()))
            sw119$trace=((NativeSites)p).skillwork$sites().promote();
    }
    private static final String A="(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;";
    @Inject(method={"setBlockState"+A,"m_6978_"+A},at=@At("HEAD"),require=1,allow=1)
    private void sw119$invalidate(BlockPos x,BlockState next,boolean moving,CallbackInfoReturnable<BlockState> cb){
        var s=sw119$trace;if(s!=null)s.invalidate(x.asLong());
    }
}
