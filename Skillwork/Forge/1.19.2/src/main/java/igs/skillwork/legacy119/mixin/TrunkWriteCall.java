// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.legacy119.mixin;
import igs.skillwork.legacy119.NativeGeneration;
import java.util.function.*;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelSimulatedReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration;
import net.minecraft.world.level.levelgen.feature.trunkplacers.TrunkPlacer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
@Mixin(value=TrunkPlacer.class,remap=false)
abstract class TrunkWriteCall {
    private static final String ARGS="(Lnet/minecraft/world/level/LevelSimulatedReader;Ljava/util/function/BiConsumer;Lnet/minecraft/util/RandomSource;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/levelgen/feature/configurations/TreeConfiguration;Ljava/util/function/Function;)Z";
    @Redirect(method={"placeLog"+ARGS,"m_226175_"+ARGS},at=@At(value="INVOKE",target="Ljava/util/function/BiConsumer;accept(Ljava/lang/Object;Ljava/lang/Object;)V"),require=1,allow=1)
    private void sw119$stockTrunk(BiConsumer<BlockPos,BlockState> fn,Object outPos,Object outState,LevelSimulatedReader w,
                                 BiConsumer<BlockPos,BlockState> writer,RandomSource r,BlockPos requested,TreeConfiguration conf,Function<BlockState,BlockState> transform){
        var x=(BlockPos)outPos;var state=(BlockState)outState;
        if(fn!=writer){fn.accept(x,state);return;}
        NativeGeneration.trunk(this,w,writer,conf,requested,x,state,()->fn.accept(x,state));
    }
}
