// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.forge120.mixin;
import igs.skillwork.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(value=LevelChunk.class,remap=false)
abstract class ChunkWrites implements ForgeTimberChunk {
    @Unique private final ForgeSiteTrust skillwork$trust=new ForgeSiteTrust();
    public ForgeSiteTrust skillwork$siteTrust(){return skillwork$trust;}
    private static final String PUT="(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;";
    @Inject(method={"setBlockState"+PUT,"m_6978_"+PUT},at=@At("HEAD"),require=1,allow=1)
    private void skillwork$writing(BlockPos pos,BlockState next,boolean moving,CallbackInfoReturnable<BlockState> ci){
        if(!ForgeSkillwork.trackingConfigured())return;
        ForgeTimber.write((LevelChunk)(Object)this,pos,next);
        if(ForgeTimber.enabledFor(next)&&(!igs.skillwork.ForgeOres.redstone(next)||!igs.skillwork.ForgeOres.litOnly(((LevelChunk)(Object)this).getBlockState(pos),next)))skillwork$trust.replacing(pos.asLong());
    }
}
