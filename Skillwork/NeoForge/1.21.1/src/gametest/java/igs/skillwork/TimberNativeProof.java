// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.*;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;

import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.*;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("skillwork")
@PrefixGameTestTemplate(false)
public final class TimberNativeProof {
    private static void ck(String label,boolean ok) {
        if(!ok)throw new AssertionError(label);
        System.out.println("PASS NEO-TIMBER "+label);
    }
    private static String env(String k){return System.getenv("SK_FIXTURE_"+k);}
    private static final UUID OWNER=UUID.fromString("00000000-0000-4000-8000-000000000021");
    private static final UUID OTHER=UUID.fromString("00000000-0000-4000-8000-000000000022");
    private static final Item[] axes={Items.WOODEN_AXE,Items.STONE_AXE,Items.IRON_AXE,Items.GOLDEN_AXE,Items.DIAMOND_AXE,Items.NETHERITE_AXE};
    static ServerPlayer actor(ServerLevel w, UUID id, String n){
        var cookie=CommonListenerCookie.createInitial(new GameProfile(id,n),false);
        var p=new ServerPlayer(w.getServer(),w,cookie.gameProfile(),cookie.clientInformation());
        var conn=new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(conn);w.getServer().getPlayerList().placeNewPlayer(conn,p,cookie);p.setGameMode(GameType.SURVIVAL);
        p.setNoGravity(true);return p;
    }
    private static List<BlockPos> discover(ServerLevel w,Block wood,ResourceKey<Biome> biome,int count) {
        var found=new ArrayList<BlockPos>();var cols=new HashSet<Long>();var visited=new HashSet<Long>();
        int[] anchors=wood==Blocks.OAK_LOG?new int[]{2048,2048,-2048,2048}:
            new int[]{-2048,-2048,864,0,0,-1024,0,1536,-1408,0,1264,1264,-1696,-1504,2900,830,1950,-2200,-2400,1332};
        for(int i=0;i<anchors.length;i+=2){
            var anchor=w.findClosestBiome3d(b->b.is(biome),new BlockPos(anchors[i],64,anchors[i+1]),4096,32,32);
            if(anchor==null)continue;var center=new ChunkPos(anchor.getFirst());
            var forced=new ArrayList<ChunkPos>();
            for(int r=0;r<=5;r++)for(int dx=-r;dx<=r;dx++)for(int dz=-r;dz<=r;dz++){
                if(Math.max(Math.abs(dx),Math.abs(dz))!=r)continue;
                int x=center.x+dx,z=center.z+dz;if(!visited.add(ChunkPos.asLong(x,z)))continue;
                w.setChunkForced(x,z,true);var c=w.getChunk(x,z);forced.add(new ChunkPos(x,z));
                c.findBlocks(s->s.is(wood),(p,s)->{
                    if(((TimberChunk)c).skillwork$clean(p.asLong())&&cols.add(ChunkPos.asLong(p.getX(),p.getZ()))&&found.size()<count)
                        found.add(p.immutable());
                });
                if(found.size()==count)return found;
            }
            for(var c:forced)if(found.stream().noneMatch(x->new ChunkPos(x).equals(c)))w.setChunkForced(c.x,c.z,false);
        }
        throw new AssertionError("Only "+found.size()+" fresh natural "+wood);
    }
    static ItemStack tool(ServerPlayer p,Item it){var t=new ItemStack(it);p.setItemInHand(InteractionHand.MAIN_HAND,t);return t;}
    static boolean harvest(ServerLevel w,ServerPlayer p,BlockPos pos) {
        p.moveTo(pos.getX()+.5,pos.getY()+1.05,pos.getZ()+.5,0,90);p.setOnGround(true);
        return p.gameMode.destroyBlock(pos) && w.getBlockState(pos).isAir();
    }
    private static final Map<BlockPos,List<ItemEntity>> actual=new HashMap<>();
    public static void recorded(ItemEntity i){if("1".equals(System.getenv("SK_NATIVE_TIMBER_FIXTURE")))actual.computeIfAbsent(i.blockPosition(),k->new ArrayList<>()).add(i);}
    static int drops(ServerLevel w,BlockPos x,Item item) {
        return actual.getOrDefault(x,List.of()).stream()
                .filter(e->e.level()==w&&e.blockPosition().equals(x)&&e.isAddedToLevel()&&e.getItem().is(item)).mapToInt(e->e.getItem().getCount()).sum();
    }
    @GameTest(template="empty",batch="timber",timeoutTicks=6000)
    public static void verifyNativeTimber(GameTestHelper h) {
        if("1".equals(System.getenv("SK_NATIVE_DIG_FIXTURE"))){DigNativeProof.verify(h);return;}
        if("1".equals(System.getenv("SK_NATIVE_ORE_FIXTURE"))){OreNativeProof.verify(h);return;}
        if("1".equals(System.getenv("SK_NATIVE_GOLD_FIXTURE"))){GoldNativeProof.verify(h);return;}
        if(!"1".equals(System.getenv("SK_NATIVE_TIMBER_FIXTURE")))throw new IllegalStateException("Disposable fixture is required");
        if(!env("SCHEMA").matches("skillwork_fixture_[A-Za-z0-9_]+"))throw new AssertionError("Not a throwaway realm");
        var w=h.getLevel();var server=w.getServer(); var mod=SkillworkNeo.loaded();
        w.getGameRules().getRule(GameRules.RULE_DOBLOCKDROPS).set(true,server);
        mod.begin(server,"127.0.0.1",Integer.parseInt(env("PORT")),env("SCHEMA"),Path.of(env("CA")),env("USER"),env("PASSWORD"),UUID.fromString(env("WORLD")));
        var own=new AtomicLong(-1);var oth=new AtomicLong(-1);
        h.startSequence().thenWaitUntil(()->h.assertTrue(mod.readyFor(server),"Writer not yet ready")).thenExecute(()->{
            var p=actor(w,OWNER,"TimberOwner");var q=actor(w,OTHER,"TimberOther");
            for(var block:List.of(Blocks.OAK_LOG,Blocks.BIRCH_LOG)){
                var name=block==Blocks.OAK_LOG?"oak":"birch";var sites=discover(w,block,block==Blocks.OAK_LOG?Biomes.FOREST:Biomes.BIRCH_FOREST,16);
                for(int i=0;i<6;i++){
                    var t=tool(p,axes[i]); int d=i==0?4:0;t.setDamageValue(d);
                    var pos=sites.get(i);ck(name+" "+axes[i]+" vanilla drop and wear",harvest(w,p,pos)&&t.getDamageValue()==d+1&&drops(w,pos,block.asItem())==1);
                }
                var x=sites.get(6); tool(q,Items.IRON_SHOVEL);
                ck(name+" wrong tool remains a vanilla harvest",harvest(w,q,x)&&drops(w,x,block.asItem())==1);
                var placed=sites.get(7);w.setBlockAndUpdate(placed,Blocks.AIR.defaultBlockState());w.setBlockAndUpdate(placed,block.defaultBlockState());
                var c=w.getChunkAt(placed);tool(q,Items.DIAMOND_AXE);
                ck(name+" full chunk replacement tainted but not vanilla-blocked",!((TimberChunk)c).skillwork$clean(placed.asLong())&&harvest(w,q,placed)&&drops(w,placed,block.asItem())==1);
                var veto=sites.get(8);Consumer<BlockEvent.BreakEvent> v=e->{if(e.getPos().equals(veto))e.setCanceled(true);};
                NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST,v);
                try{ck(name+" upstream break veto does not consume axe or block",!harvest(w,q,veto)&&w.getBlockState(veto).is(block)&&drops(w,veto,block.asItem())==0);}
                finally{NeoForge.EVENT_BUS.unregister(v);}
                var reject=sites.get(9);Consumer<EntityJoinLevelEvent> j=e->{if(e.getEntity() instanceof ItemEntity a&&a.blockPosition().equals(reject))e.setCanceled(true);};
                NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST,j);
                try{ck(name+" rejected native item insertion has no physical loot",harvest(w,q,reject)&&drops(w,reject,block.asItem())==0);}
                finally{NeoForge.EVENT_BUS.unregister(j);}
                var fin=sites.get(10);var last=tool(q,Items.GOLDEN_AXE);last.setDamageValue(last.getMaxDamage()-1);
                ck(name+" last durability retains vanilla tool break and drop",harvest(w,q,fin)&&q.getMainHandItem().isEmpty()&&drops(w,fin,block.asItem())==1);
                var alt=sites.get(11);tool(q,Items.STONE_AXE);
                Consumer<BlockDropsEvent> swap=e->{if(e.getPos().equals(alt)){e.getDrops().getFirst().setItem(new ItemStack(Items.STICK));}};
                NeoForge.EVENT_BUS.addListener(swap);
                try{ck(name+" substituted native loot is preserved but not credited",harvest(w,q,alt)&&drops(w,alt,Items.STICK)==1&&drops(w,alt,block.asItem())==0);}
                finally{NeoForge.EVENT_BUS.unregister(swap);}
                var two=sites.get(12);Consumer<BlockDropsEvent> extra=e->{if(e.getPos().equals(two))e.getDrops().add(new ItemEntity(w,two.getX()+.5,two.getY()+.5,two.getZ()+.5,new ItemStack(block)));};
                NeoForge.EVENT_BUS.addListener(extra);
                try{ck(name+" extra native stack preserved with no credit",harvest(w,q,two)&&drops(w,two,block.asItem())==2);}
                finally{NeoForge.EVENT_BUS.unregister(extra);}
                var air=sites.get(13);q.setGameMode(GameType.CREATIVE);tool(q,Items.IRON_AXE);
                ck(name+" creative stays vanilla no drop",harvest(w,q,air)&&drops(w,air,block.asItem())==0);q.setGameMode(GameType.SURVIVAL);
                var forged=sites.get(15);tool(q,Items.STONE_AXE);
                Consumer<BlockDropsEvent> same=e->{if(e.getPos().equals(forged)){
                    var a=e.getDrops().getFirst();e.getDrops().set(0,new ItemEntity(w,a.getX(),a.getY(),a.getZ(),a.getItem().copy()));
                }};
                NeoForge.EVENT_BUS.addListener(same);
                try{ck(name+" same-kind replacement entity still drops but is not credited",harvest(w,q,forged)&&drops(w,forged,block.asItem())==1);}
                finally{NeoForge.EVENT_BUS.unregister(same);}
                var custom=sites.get(14);var t=tool(q,Items.IRON_AXE);t.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("Not stock"));
                ck(name+" modified axe does not change vanilla harvest",harvest(w,q,custom)&&t.getDamageValue()==1&&drops(w,custom,block.asItem())==1);
            }
            ck("ordered owner ledger read accepted",mod.requestCommittedXp(p,XpStore.Skill.WOODCUTTING,own::set));
            ck("second owner ledger read accepted",mod.requestCommittedXp(q,XpStore.Skill.WOODCUTTING,oth::set));
        }).thenWaitUntil(()->h.assertTrue(own.get()!=-1&&oth.get()!=-1,"Waiting for both committed balances"))
          .thenExecute(()->{ck("12 native oak/birch awards total 960 committed woodcutting XP",own.get()==960);
                            ck("all denial cases give other live player no committed XP",oth.get()==0);})
          .thenSucceed();
    }
}
