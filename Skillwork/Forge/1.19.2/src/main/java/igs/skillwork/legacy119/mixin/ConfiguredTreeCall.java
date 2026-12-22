// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.legacy119.mixin;
import igs.skillwork.legacy119.NativeGeneration;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.*;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
@Mixin(value=ConfiguredFeature.class,remap=false)
abstract class ConfiguredTreeCall {
    private static final String ARGS="(Lnet/minecraft/world/level/levelgen/feature/configurations/FeatureConfiguration;Lnet/minecraft/world/level/WorldGenLevel;Lnet/minecraft/world/level/chunk/ChunkGenerator;Lnet/minecraft/util/RandomSource;Lnet/minecraft/core/BlockPos;)Z";
    @Group(name="sw119$tree",min=1,max=1)
    @Redirect(method="place",at=@At(value="INVOKE",target="Lnet/minecraft/world/level/levelgen/feature/Feature;place"+ARGS),require=0,expect=0)
    private boolean sw119$named(Feature<FeatureConfiguration> f,FeatureConfiguration c,WorldGenLevel w,ChunkGenerator g,RandomSource r,BlockPos x){
        return NativeGeneration.feature((ConfiguredFeature<?,?>)(Object)this,f,c,w,g,()->f.place(c,w,g,r,x));
    }
    @Group(name="sw119$tree",min=1,max=1)
    @Redirect(method="m_224953_",at=@At(value="INVOKE",target="Lnet/minecraft/world/level/levelgen/feature/Feature;m_225028_"+ARGS),require=0,expect=0)
    private boolean sw119$srg(Feature<FeatureConfiguration> f,FeatureConfiguration c,WorldGenLevel w,ChunkGenerator g,RandomSource r,BlockPos x){
        return NativeGeneration.feature((ConfiguredFeature<?,?>)(Object)this,f,c,w,g,()->f.place(c,w,g,r,x));
    }
}
