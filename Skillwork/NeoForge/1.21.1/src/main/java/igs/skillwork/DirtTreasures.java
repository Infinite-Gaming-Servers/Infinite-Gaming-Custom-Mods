// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.server.permission.PermissionAPI;
import net.neoforged.neoforge.server.permission.events.PermissionGatherEvent;
import net.neoforged.neoforge.server.permission.nodes.*;

/** Physical offers are bounded, at most once per accepted canonical Dirt receipt, and never replayed after a crash. */
public final class DirtTreasures {
    static final boolean ENABLED="1".equals(System.getenv("SKILLWORK_DIRT_ARCHAEOLOGY_PREVIEW"));
    static final PermissionNode<Boolean> NODE=new PermissionNode<>("mcmmo","ability.excavation.archaeology",PermissionTypes.BOOLEAN,
        (player,uuid,ctx)->player!=null&&player.hasPermissions(2));
    static void permissions(PermissionGatherEvent.Nodes e){e.addNodes(NODE,GigaGrip.NODE);}
    private record Site(LevelChunk chunk,long xyz){}
    private record Pending(MinecraftServer server,long expiration){}
    private static final ConcurrentHashMap<Site,Pending> waiting=new ConcurrentHashMap<>();
    public static void changed(LevelChunk chunk,BlockPos pos){
        if(ENABLED&&!waiting.isEmpty())waiting.remove(new Site(chunk,pos.asLong()));
    }
    static void close(MinecraftServer server){waiting.entrySet().removeIf(e->e.getValue().server==server);}
    static void tick(MinecraftServer server){if(!waiting.isEmpty())waiting.entrySet().removeIf(e->e.getValue().server==server&&e.getValue().expiration<server.getTickCount());}
    static boolean allowed(ServerPlayer p){return PermissionAPI.getPermission(p,NODE);}
    static void accepted(AwardWorker worker,ServerLevel w,ServerPlayer player,BlockPos at,XpStore.Award base){
        if(!ENABLED)return;
        var server=w.getServer();var pos=at.immutable();var socket=player.connection;
        var chunk=w.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
        if(chunk==null||!((TimberChunk)chunk).skillwork$clean(pos.asLong()))return;
        if(!allowed(player)||waiting.size()>=256){worker.submit(base,(a,outcome)->{});return;}
        var site=new Site(chunk,pos.asLong());var pending=new Pending(server,(long)server.getTickCount()+100);
        if(waiting.putIfAbsent(site,pending)!=null)return;
        var shovel=player.getMainHandItem();
        long sent=System.nanoTime();var request=GigaGrip.accepted(w,player,shovel);
        boolean queued=worker.submitArchaeology(base,request,(xp,result,grant)->{
            if(result!=XpStore.Outcome.APPLIED){waiting.remove(site,pending);if(request!=null)server.execute(()->GigaGrip.refused(w,player,request));return;}
            var rolls=new java.util.ArrayList<java.util.List<Archaeology.Found>>();
            int total=grant.epoch()==null?1:3;for(int r=0;r<total;r++)rolls.add(Archaeology.plan(xp));
            server.execute(()->{
                try{
                    if(!valid(worker,w,player,socket,site,pending,pos))return;
                    if(grant.epoch()!=null&&!GigaGrip.effect(w,player,shovel,grant,sent,request))return;
                    for(int r=0;r<total;r++)for(var f:rolls.get(r)){
                        if(r>0&&!GigaGrip.stillBound(w,player,shovel))return;
                        if(!valid(worker,w,player,socket,site,pending,pos))return;
                        var t=f.treasure();var type=BuiltInRegistries.ITEM.getOptional(ResourceLocation.withDefaultNamespace(t.id()));
                        if(type.isEmpty())continue;
                        var expected=new ItemStack(type.get());var ent=new ItemEntity(w,pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5,expected.copy());
                        if(!w.addFreshEntity(ent)||!TimberHarvest.indexed(w,ent)||!pos.equals(ent.blockPosition())
                           ||ent.getItem().getCount()!=1||!ItemStack.isSameItemSameComponents(ent.getItem(),expected))continue;
                        if(!valid(worker,w,player,socket,site,pending,pos))return;
                        if(f.orb()>0)w.addFreshEntity(new ExperienceOrb(w,pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5,f.orb()));
                        var id=UUID.nameUUIDFromBytes(("skillwork:dirt-treasure:v1:"+base.event()+":"+t.id()+(r==0?"":":roll:"+r)).getBytes(StandardCharsets.US_ASCII));
                        worker.submit(new XpStore.Award(id,player.getUUID(),XpStore.Skill.EXCAVATION,t.xp()),(a,outcome)->{});
                    }
                }finally{waiting.remove(site,pending);GigaGrip.refused(w,player,request);}
            });
        });
        if(!queued){waiting.remove(site,pending);GigaGrip.refused(w,player,request);}
    }
    private static boolean valid(AwardWorker worker,ServerLevel w,ServerPlayer p,Object socket,Site site,Pending rec,BlockPos pos){
        var s=w.getServer();return waiting.get(site)==rec&&s==rec.server&&s.getTickCount()<=rec.expiration&&s.isSameThread()
            &&worker.isReady()&&SkillworkNeo.loaded().readyFor(s)&&s.getPlayerList().getPlayer(p.getUUID())==p
            &&p.getClass()==ServerPlayer.class&&p.connection==socket&&p.serverLevel()==w&&p.isAlive()
            &&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&p.canInteractWithBlock(pos,1)&&allowed(p)
            &&w.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4)==site.chunk
            &&((TimberChunk)site.chunk).skillwork$clean(site.xyz)&&site.chunk.getBlockState(pos).isAir();
    }
    private DirtTreasures(){}
}
