// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.event.level.BlockEvent;

/** Reads the version-specific native destroyBlock -> playerDestroy -> popResource call chain; no synthetic rewards. */
public final class ForgeTimber {
    private static final Set<Item> AXES=Set.of(Items.WOODEN_AXE,Items.STONE_AXE,Items.IRON_AXE,Items.GOLDEN_AXE,Items.DIAMOND_AXE,Items.NETHERITE_AXE);
    private static final ThreadLocal<Attempt> ACTIVE=new ThreadLocal<>();
    private static final class Attempt {
        final ServerPlayerGameMode manager; final BlockPos pos;
        int depth=1,writes,offerings,spawns; boolean invalid,seenEvent,inDrop,air;
        ServerLevel w;ServerPlayer p;LevelChunk c;BlockState state;ItemStack axe;ItemEntity accepted;
        Object socket;int wear,slot;
        Attempt(ServerPlayerGameMode m,BlockPos x){manager=m;pos=x.immutable();}
    }
    private ForgeTimber(){}
    public static boolean tracks(BlockState s){return s.is(Blocks.OAK_LOG)||s.is(Blocks.BIRCH_LOG);}
    static boolean player(ServerLevel w,ServerPlayer p){
        return p.getClass()==ServerPlayer.class&&p.isAlive()&&w.getServer().isSameThread()&&p.serverLevel()==w
          &&p.connection!=null&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&w.getServer().getPlayerList().getPlayer(p.getUUID())==p;
    }
    static boolean stockAxe(ItemStack t){
        if(t==null||t.isEmpty()||t.getCount()!=1||!AXES.contains(t.getItem()))return false;
        var plain=new ItemStack(t.getItem());int d=t.getDamageValue();
        if(t.getMaxDamage()!=plain.getMaxDamage()||d<0||d>=plain.getMaxDamage()-1)return false;
        plain.setDamageValue(d);
        return ItemStack.isSameItemSameTags(t,plain);
    }
    private static boolean clean(LevelChunk c,BlockPos pos){return c!=null&&((ForgeTimberChunk)c).skillwork$siteTrust().clean(pos.asLong());}
    private static LevelChunk chunk(ServerLevel w,BlockPos pos){return w.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);}
    public static void enter(ServerPlayerGameMode m,BlockPos pos){
        if(!ForgeSkillwork.observing())return;
        var a=ACTIVE.get();
        if(a!=null){a.invalid=true;a.depth++;}else ACTIVE.set(new Attempt(m,pos));
    }
    public static void endTick(){ACTIVE.remove();} // Any exceptional abandoned invocation stays uncreditable.
    static void breakEvent(BlockEvent.BreakEvent e){
        var a=ACTIVE.get();
        if(a==null)return;
        if(a.depth!=1||a.seenEvent){a.invalid=true;return;}
        a.seenEvent=true;
        if(e.isCanceled()||!e.getPos().equals(a.pos)||!(e.getLevel() instanceof ServerLevel w)
          ||!(e.getPlayer() instanceof ServerPlayer p)||a.manager!=p.gameMode||!ForgeSkillwork.ready(w)
          ||!player(w,p)||!w.mayInteract(p,a.pos)||!p.canReach(a.pos,0d))return;
        var c=chunk(w,a.pos);var s=e.getState();var axe=p.getMainHandItem();
        if(!clean(c,a.pos)||c.getBlockState(a.pos)!=s||!tracks(s)||!s.is(BlockTags.MINEABLE_WITH_AXE)||!stockAxe(axe))return;
        a.w=w;a.p=p;a.c=c;a.state=s;a.axe=axe;a.wear=axe.getDamageValue();a.slot=p.getInventory().selected;a.socket=p.connection;
    }
    public static void write(LevelChunk c,BlockPos x,BlockState next){
        var a=ACTIVE.get();if(a!=null&&a.depth==1&&a.c==c&&a.pos.equals(x)){if(a.writes<2)a.writes++;a.air=next.isAir();}
    }
    public static void nativeDrop(Block b,Level w,Player p,BlockPos x,BlockState s,BlockEntity entity,ItemStack tool,Runnable vanilla){
        var a=ACTIVE.get();
        if(a==null||a.c==null){vanilla.run();return;}
        if(++a.offerings!=1||a.depth!=1||a.inDrop||a.w!=w||a.p!=p||!a.pos.equals(x)||a.state!=s
          ||s.getBlock()!=b||entity!=null||!stockAxe(tool)||tool.getItem()!=a.axe.getItem()||tool.getDamageValue()!=a.wear){
            a.invalid=true;vanilla.run();return;
        }
        a.inDrop=true;
        try{vanilla.run();}finally{a.inDrop=false;}
    }
    private static boolean ordinary(Attempt a,ItemEntity i){
        return i.getClass()==ItemEntity.class&&i.level()==a.w&&i.blockPosition().equals(a.pos)&&i.getItem().getCount()==1
          &&ItemStack.isSameItemSameTags(i.getItem(),new ItemStack(a.state.getBlock()));
    }
    public static boolean add(Level w,Entity e){
        var a=ACTIVE.get();
        if(a==null||!a.inDrop||a.w!=w)return w.addFreshEntity(e);
        a.spawns++;boolean before=e instanceof ItemEntity i&&ordinary(a,i);
        boolean ok=w.addFreshEntity(e);
        if(ok&&before&&e instanceof ItemEntity i&&ordinary(a,i)&&i.isAddedToWorld()&&!i.isRemoved()&&a.w.getEntity(i.getUUID())==i)a.accepted=i;
        else a.invalid=true;
        return ok;
    }
    public static void finish(ServerPlayerGameMode m,BlockPos pos,boolean result){
        var a=ACTIVE.get();if(a==null)return;
        if(--a.depth>0)return;
        ACTIVE.remove();
        if(!result||a.invalid||a.manager!=m||!a.pos.equals(pos)||a.c==null||a.writes!=1||!a.air||a.offerings!=1||a.spawns!=1||a.accepted==null)return;
        if(!player(a.w,a.p)||a.p.connection!=a.socket||a.p.getInventory().selected!=a.slot||a.p.getMainHandItem()!=a.axe)return;
        var expected=new ItemStack(a.axe.getItem());expected.setDamageValue(a.wear+1);
        if(a.axe.getCount()!=1||!ItemStack.isSameItemSameTags(a.axe,expected)||chunk(a.w,pos)!=a.c||!clean(a.c,pos)||!a.w.getBlockState(pos).isAir())return;
        if(!ordinary(a,a.accepted)||a.accepted.isRemoved()||!a.accepted.isAddedToWorld()||a.w.getEntity(a.accepted.getUUID())!=a.accepted)return;
        ForgeSkillwork.offer(a.w,a.p,pos,a.state.is(Blocks.OAK_LOG)?70:90);
    }
}
