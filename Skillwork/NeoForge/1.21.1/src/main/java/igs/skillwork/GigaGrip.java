// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;
import java.util.*;
import java.util.concurrent.TimeUnit;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.server.permission.PermissionAPI;
import net.neoforged.neoforge.server.permission.nodes.*;

/** In-memory native identity extends neither the database cooldown nor an old grant across a restart. */
public final class GigaGrip {
    static final PermissionNode<Boolean> NODE=new PermissionNode<>("mcmmo","ability.excavation.gigadrillbreaker",PermissionTypes.BOOLEAN,(p,id,ctx)->p!=null&&p.hasPermissions(2));
    private static final Map<UUID,Grip> grips=new HashMap<>();
    private record Due(GigaDrill.Request request,ItemStack shovel,int wear,long untilTick){}
    private static final Map<UUID,Due> due=new HashMap<>();
    private static GigaDrill.Request remember(ServerLevel w,ServerPlayer p,ItemStack t,GigaDrill.Request r){
        due.put(p.getUUID(),new Due(r,t,t.getDamageValue(),(long)w.getServer().getTickCount()+100));return r;
    }
    private enum Stage { READY, PENDING, ACTIVE }
    private record Grip(ServerLevel world,ServerPlayer owner,Object wire,ItemStack shovel,int slot,UUID epoch,Stage stage,long untilTick,long untilNano,long activeTick){
        boolean matches(ServerLevel w,ServerPlayer p,ItemStack tool){
            return w==world&&p==owner&&p.connection==wire&&p.getInventory().selected==slot&&p.getMainHandItem()==shovel&&tool==shovel
                &&p.getOffhandItem().isEmpty()&&TimberHarvest.player(w,p)&&plain(tool)&&allowed(p);
        }
        boolean active(){return stage==Stage.ACTIVE&&System.nanoTime()-untilNano<0&&world.getServer().getTickCount()<activeTick;}
        boolean ready(){return stage==Stage.READY&&world.getServer().getTickCount()<untilTick;}
    }
    private static boolean plain(ItemStack t){return t.is(Items.IRON_SHOVEL)&&TimberHarvest.plain(t);}
    private static boolean allowed(ServerPlayer p){return DirtTreasures.allowed(p)&&PermissionAPI.getPermission(p,NODE);}
    private static boolean enabled(ServerLevel w){return GigaDrill.ENABLED&&SkillworkNeo.loaded()!=null&&SkillworkNeo.loaded().gigaReady(w.getServer());}
    public static void ready(ServerLevel w,ServerPlayer p,ItemStack t,InteractionHand hand,InteractionResultHolder<ItemStack> result){
        if(!enabled(w)||hand!=InteractionHand.MAIN_HAND||result.getResult()!=InteractionResult.PASS||result.getObject()!=t||
           p.getMainHandItem()!=t||!p.getOffhandItem().isEmpty()||!plain(t)||!TimberHarvest.player(w,p)||!allowed(p))return;
        var id=p.getUUID();var old=grips.get(id);
        if(old!=null&&old.matches(w,p,t)&&(old.ready()||old.active()||old.stage==Stage.PENDING&&w.getServer().getTickCount()<old.untilTick))return;
        if(grips.size()>=256&&!grips.containsKey(id))return;
        grips.put(id,new Grip(w,p,p.connection,t,p.getInventory().selected,UUID.randomUUID(),Stage.READY,(long)w.getServer().getTickCount()+GigaDrill.WIN_TICKS,0,0));
        p.sendSystemMessage(Component.literal("Skillwork: shovel ready."));
    }
    static GigaDrill.Request accepted(ServerLevel w,ServerPlayer p,ItemStack t){
        if(!enabled(w)||!plain(t)||t.getDamageValue()>=t.getMaxDamage()-2)return null;
        var g=grips.get(p.getUUID());if(g==null||!g.matches(w,p,t)||due.containsKey(p.getUUID()))return null;
        if(g.active())return remember(w,p,t,new GigaDrill.Request(g.epoch,false,g.untilNano));
        if(!g.ready())return null;
        grips.put(p.getUUID(),new Grip(w,p,g.wire,t,g.slot,g.epoch,Stage.PENDING,(long)w.getServer().getTickCount()+GigaDrill.WIN_TICKS,-1,0));
        return remember(w,p,t,new GigaDrill.Request(g.epoch,true,System.nanoTime()+TimeUnit.SECONDS.toNanos(2)));
    }
    static void refused(ServerLevel w,ServerPlayer p,GigaDrill.Request req){
        if(req==null||!w.getServer().isSameThread())return;
        var held=due.get(p.getUUID());if(held!=null&&held.request==req)due.remove(p.getUUID(),held);
        if(!req.start())return;
        var g=grips.get(p.getUUID());if(g!=null&&g.owner==p&&g.world==w&&g.epoch.equals(req.epoch())&&g.stage==Stage.PENDING)grips.remove(p.getUUID(),g);
    }
    static boolean effect(ServerLevel w,ServerPlayer p,ItemStack t,GigaDrill.Grant grant,long sent,GigaDrill.Request req){
        var held=due.get(p.getUUID());if(held==null||held.request!=req||held.shovel!=t||held.wear!=t.getDamageValue()||w.getServer().getTickCount()>=held.untilTick)return false;
        var g=grips.get(p.getUUID());if(g==null||!grant.epoch().equals(g.epoch)||!g.matches(w,p,t)||!enabled(w)||t.getDamageValue()>=t.getMaxDamage()-1)return false;
        if(grant.start()){
            long limit=grant.deadline(sent);if(g.stage!=Stage.PENDING||w.getServer().getTickCount()>=g.untilTick||System.nanoTime()-limit>=0)return false;
            grips.put(p.getUUID(),new Grip(w,p,g.wire,t,g.slot,g.epoch,Stage.ACTIVE,0,limit,(long)w.getServer().getTickCount()+grant.millis()/50));
            p.sendSystemMessage(Component.literal("Skillwork: Giga Drill Breaker active."));
        }else if(!g.active())return false;
        int wear=t.getDamageValue();t.hurtAndBreak(1,p,EquipmentSlot.MAINHAND);
        return p.getMainHandItem()==t&&t.getDamageValue()==wear+1;
    }
    static boolean stillBound(ServerLevel w,ServerPlayer p,ItemStack t){
        var g=grips.get(p.getUUID());return g!=null&&g.active()&&g.matches(w,p,t);
    }
    public static float speed(ServerLevel w,ServerPlayer p,BlockState s,BlockPos x,float value){
        if(!enabled(w)||due.containsKey(p.getUUID())||p.getMainHandItem().getDamageValue()>=p.getMainHandItem().getMaxDamage()-3||value!=.4f||!s.is(Blocks.DIRT)||!w.mayInteract(p,x)||!p.canInteractWithBlock(x,1d))return value;
        var g=grips.get(p.getUUID());var c=w.getChunkSource().getChunkNow(x.getX()>>4,x.getZ()>>4);
        return g!=null&&g.active()&&g.matches(w,p,p.getMainHandItem())&&c!=null&&c.getBlockState(x)==s&&((TimberChunk)c).skillwork$clean(x.asLong())?(6f+26f)/.5f/30f:value;
    }
    static void tick(MinecraftServer s){due.entrySet().removeIf(e->s.getTickCount()>=e.getValue().untilTick);grips.entrySet().removeIf(e->{var g=e.getValue();return g.world.getServer()==s&&(!g.matches(g.world,g.owner,g.shovel)||(!g.active()&&!g.ready()&&(g.stage!=Stage.PENDING||s.getTickCount()>=g.untilTick)));});}
    static void close(MinecraftServer s){due.clear();grips.entrySet().removeIf(e->e.getValue().world.getServer()==s);}
    private GigaGrip(){}
}
