// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.legacy119.mixin;
import igs.skillwork.legacy119.NativeGeneration;
import net.minecraft.world.level.*;
import net.minecraft.world.level.chunk.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
@Mixin(value=ChunkStatus.class,remap=false)
abstract class DecorationCall {
    private static final String DESC="(Lnet/minecraft/world/level/WorldGenLevel;Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/world/level/StructureManager;)V";
    @Group(name="sw119$decorate",min=1,max=1)
    @Redirect(method="lambda$static$12",at=@At(value="INVOKE",target="Lnet/minecraft/world/level/chunk/ChunkGenerator;applyBiomeDecoration"+DESC),require=0,expect=0)
    private static void sw119$named(ChunkGenerator g,WorldGenLevel w,ChunkAccess c,StructureManager s){
        NativeGeneration.decorate(g,w,c,()->g.applyBiomeDecoration(w,c,s));
    }
    @Group(name="sw119$decorate",min=1,max=1)
    @Redirect(method="m_223313_",at=@At(value="INVOKE",target="Lnet/minecraft/world/level/chunk/ChunkGenerator;m_213609_"+DESC),require=0,expect=0)
    private static void sw119$srg(ChunkGenerator g,WorldGenLevel w,ChunkAccess c,StructureManager s){
        NativeGeneration.decorate(g,w,c,()->g.applyBiomeDecoration(w,c,s));
    }
}
