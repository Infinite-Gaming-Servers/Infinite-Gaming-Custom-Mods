// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.forge120.mixin;
import igs.skillwork.ForgeTimber;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
@Mixin(value=Block.class,remap=false)
abstract class StockDrop {
    private static final String P="(Lnet/minecraft/world/level/Level;Ljava/util/function/Supplier;Lnet/minecraft/world/item/ItemStack;)V";
    private static final String ENT="(Lnet/minecraft/world/entity/Entity;)Z";
    @Group(name="skillwork$pop",min=1,max=1)
    @Redirect(method="popResource"+P,at=@At(value="INVOKE",target="Lnet/minecraft/world/level/Level;addFreshEntity"+ENT),require=0,expect=0)
    private static boolean skillwork$named(Level w,Entity e,Level original,java.util.function.Supplier<net.minecraft.world.entity.item.ItemEntity> factory,net.minecraft.world.item.ItemStack source){return ForgeTimber.add(w,e,source);}
    @Group(name="skillwork$pop",min=1,max=1)
    @Redirect(method="m_152440_"+P,at=@At(value="INVOKE",target="Lnet/minecraft/world/level/Level;m_7967_"+ENT),require=0,expect=0)
    private static boolean skillwork$srg(Level w,Entity e,Level original,java.util.function.Supplier<net.minecraft.world.entity.item.ItemEntity> factory,net.minecraft.world.item.ItemStack source){return ForgeTimber.add(w,e,source);}
}
