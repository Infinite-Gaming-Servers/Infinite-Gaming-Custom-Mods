// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.legacy119.mixin;
import igs.skillwork.legacy119.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ProtoChunk;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(value=ProtoChunk.class,remap=false)
abstract class ProtoProvenance implements NativeSites {
    @Unique private volatile SiteEvidence sw119$trace;
    public synchronized SiteEvidence skillwork$sites(){if(sw119$trace==null)sw119$trace=new SiteEvidence();return sw119$trace;}
    private static final String A="(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;";
    @Inject(method={"setBlockState"+A,"m_6978_"+A},at=@At("HEAD"),require=1,allow=1)
    private void sw119$before(BlockPos x,BlockState next,boolean moving,CallbackInfoReturnable<BlockState> cb){
        if(NativeGeneration.ENABLED&&sw119$trace!=null)NativeGeneration.before((ProtoChunk)(Object)this,x,next);
    }
    @Inject(method={"setBlockState"+A,"m_6978_"+A},at=@At("RETURN"),require=1)
    private void sw119$after(BlockPos x,BlockState next,boolean moving,CallbackInfoReturnable<BlockState> cb){
        if(NativeGeneration.ENABLED&&sw119$trace!=null)NativeGeneration.returned((ProtoChunk)(Object)this,x,next,cb.getReturnValue());
    }
}
