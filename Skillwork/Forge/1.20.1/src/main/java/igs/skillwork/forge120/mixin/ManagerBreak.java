// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.forge120.mixin;
import igs.skillwork.ForgeTimber;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Stock 47.4.23 production SRG and official developer names. Exactly one redirect must match. */
@Mixin(value=ServerPlayerGameMode.class,remap=false)
abstract class ManagerBreak {
    private static final String D="(Lnet/minecraft/core/BlockPos;)Z";
    private static final String PD="(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/item/ItemStack;)V";
    @Inject(method={"destroyBlock"+D,"m_9280_"+D},at=@At("HEAD"),require=1,allow=1)
    private void skillwork$start(BlockPos x,CallbackInfoReturnable<Boolean> c){ForgeTimber.enter((ServerPlayerGameMode)(Object)this,x);}
    @Inject(method={"destroyBlock"+D,"m_9280_"+D},at=@At("RETURN"),require=1)
    private void skillwork$end(BlockPos x,CallbackInfoReturnable<Boolean> c){ForgeTimber.finish((ServerPlayerGameMode)(Object)this,x,c.getReturnValueZ());}
    @Group(name="skillwork$destroy",min=1,max=1)
    @Redirect(method="destroyBlock"+D,at=@At(value="INVOKE",target="Lnet/minecraft/world/level/block/Block;playerDestroy"+PD),require=0,expect=0)
    private void skillwork$named(Block b,Level w,Player p,BlockPos x,BlockState s,BlockEntity e,ItemStack a){ForgeTimber.nativeDrop(b,w,p,x,s,e,a,()->b.playerDestroy(w,p,x,s,e,a));}
    @Group(name="skillwork$destroy",min=1,max=1)
    @Redirect(method="m_9280_"+D,at=@At(value="INVOKE",target="Lnet/minecraft/world/level/block/Block;m_6240_"+PD),require=0,expect=0)
    private void skillwork$srg(Block b,Level w,Player p,BlockPos x,BlockState s,BlockEntity e,ItemStack a){ForgeTimber.nativeDrop(b,w,p,x,s,e,a,()->b.playerDestroy(w,p,x,s,e,a));}
}
