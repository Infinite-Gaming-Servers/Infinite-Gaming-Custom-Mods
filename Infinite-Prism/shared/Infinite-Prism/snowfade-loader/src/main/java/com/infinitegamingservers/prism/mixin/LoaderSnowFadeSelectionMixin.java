package com.infinitegamingservers.prism.mixin;
import com.infinitegamingservers.prism.SnowFadeAudit;
import com.infinitegamingservers.prism.CropGrowthAudit;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
@Mixin(ServerLevel.class)
abstract class LoaderSnowFadeSelectionMixin {
    // NeoForge uses official names; Forge production uses SRG. Require exactly one actual call.
    @WrapOperation(method={"tickChunk(Lnet/minecraft/world/level/chunk/LevelChunk;I)V","m_8714_(Lnet/minecraft/world/level/chunk/LevelChunk;I)V"},
      at={@At(value="INVOKE", target="Lnet/minecraft/world/level/block/state/BlockState;randomTick(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/util/RandomSource;)V", remap=false),
          @At(value="INVOKE", target="Lnet/minecraft/world/level/block/state/BlockState;m_222972_(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/util/RandomSource;)V", remap=false)},
      remap=false, require=1, allow=1)
    private void naturalWorldChoice(BlockState state,ServerLevel level,BlockPos at,RandomSource random,Operation<Void> original){
        var snow=SnowFadeAudit.selected(state,level,at);
        var crop=CropGrowthAudit.startTick(state,level,at);
        boolean ok=false;try{original.call(state,level,at,random);ok=true;}finally{try{CropGrowthAudit.endTick(crop,ok);}finally{SnowFadeAudit.ended(snow,ok);}}
    }
}
