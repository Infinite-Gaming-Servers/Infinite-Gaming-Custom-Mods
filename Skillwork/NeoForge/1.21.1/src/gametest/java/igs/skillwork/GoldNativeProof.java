// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.biome.Biomes;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.*;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import static igs.skillwork.TimberNativeProof.*;

/** Disposable GameTest actors use an in-memory connection; this is not a login test. */
final class GoldNativeProof {
    private static String env(String k){return System.getenv("SK_FIXTURE_"+k);}
    private static void check(String id,boolean ok){if(!ok)throw new AssertionError(id); System.out.println("PASS GOLD "+id);}
    private static final long EXPECTED=3L*(1300+1900);
    private static final UUID MINER=UUID.fromString("00000000-0000-4000-8000-000000000091");
    private static final UUID DENIED=UUID.fromString("00000000-0000-4000-8000-000000000092");
    private static Map<Block,List<BlockPos>> sites(ServerLevel w){
        var found=Map.of(Blocks.GOLD_ORE,new ArrayList<BlockPos>(),Blocks.DEEPSLATE_GOLD_ORE,new ArrayList<BlockPos>());
        var center=w.findClosestBiome3d(b->b.is(Biomes.BADLANDS)||b.is(Biomes.ERODED_BADLANDS)||b.is(Biomes.WOODED_BADLANDS),new BlockPos(2048,76,2048),4096,32,32);
        var cp=new ChunkPos(center==null?new BlockPos(2048,76,2048):center.getFirst());
        for(int r=0;r<=7;r++)for(int dx=-r;dx<=r;dx++)for(int dz=-r;dz<=r;dz++){
            if(Math.max(Math.abs(dx),Math.abs(dz))!=r)continue;
            int x=cp.x+dx,z=cp.z+dz;w.setChunkForced(x,z,true);var c=w.getChunk(x,z);
            c.findBlocks(TimberHarvest::gold,(p,s)->{var positions=found.get(s.getBlock());
                if(positions.size()<12&&((TimberChunk)c).skillwork$clean(p.asLong()))positions.add(p.immutable());});
            if(found.values().stream().allMatch(l->l.size()>=12))return Map.copyOf(found);
        }
        throw new AssertionError("Not enough natural gold ore: "+found.entrySet().stream().map(e->e.getKey()+":"+e.getValue().size()).toList());
    }

    static void verify(GameTestHelper h){
        if(!"1".equals(System.getenv("SK_NATIVE_TIMBER_FIXTURE"))||!env("SCHEMA").matches("skillwork_fixture_[A-Za-z0-9_]+"))throw new IllegalStateException("Throwaway fixture required");
        var w=h.getLevel();var server=w.getServer();var mod=SkillworkNeo.loaded();
        w.getGameRules().getRule(GameRules.RULE_DOBLOCKDROPS).set(true,server);
        mod.begin(server,"127.0.0.1",Integer.parseInt(env("PORT")),env("SCHEMA"),Path.of(env("CA")),env("USER"),env("PASSWORD"),UUID.fromString(env("WORLD")));
        var balance=new AtomicLong(-1);var denied=new AtomicLong(-1);boolean reopen="1".equals(env("REOPEN"));
        h.startSequence().thenWaitUntil(()->h.assertTrue(mod.readyFor(server),"waiting for TLS MariaDB writer")).thenExecute(()->{
            var p=actor(w,MINER,"GoldMiner");var q=actor(w,DENIED,"GoldGuest");
            if(!reopen)for(var row:sites(w).entrySet()){
                Block ore=row.getKey();var at=row.getValue();String kind=ore==Blocks.GOLD_ORE?"stone":"deep";
                Item[] picks={Items.IRON_PICKAXE,Items.DIAMOND_PICKAXE,Items.NETHERITE_PICKAXE};
                for(int i=0;i<picks.length;i++){
                    var t=tool(p,picks[i]);t.setDamageValue(i);var a=at.get(i);
                    check(kind+" "+picks[i]+" plain harvest preserves one raw gold and one point of wear",
                        harvest(w,p,a)&&drops(w,a,Items.RAW_GOLD)==1&&t.getDamageValue()==i+1);
                }
                var low=at.get(3);tool(q,Items.STONE_PICKAXE);
                check(kind+" stone pick breaks the ore without gold",harvest(w,q,low)&&drops(w,low,Items.RAW_GOLD)==0);
                var replaced=at.get(4);w.setBlockAndUpdate(replaced,Blocks.AIR.defaultBlockState());w.setBlockAndUpdate(replaced,ore.defaultBlockState());tool(q,Items.IRON_PICKAXE);
                check(kind+" full-chunk replacement remains vanilla-only",!((TimberChunk)w.getChunkAt(replaced)).skillwork$clean(replaced.asLong())&&harvest(w,q,replaced)&&drops(w,replaced,Items.RAW_GOLD)==1);
                var veto=at.get(5);var kept=tool(q,Items.DIAMOND_PICKAXE);
                Consumer<BlockEvent.BreakEvent> v=e->{if(e.getPos().equals(veto))e.setCanceled(true);};NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST,v);
                try{check(kind+" canceled break leaves ore and pick intact",!harvest(w,q,veto)&&w.getBlockState(veto).is(ore)&&kept.getDamageValue()==0);}
                finally{NeoForge.EVENT_BUS.unregister(v);}
                var noItem=at.get(6);Consumer<EntityJoinLevelEvent> reject=e->{if(e.getEntity() instanceof ItemEntity it&&it.blockPosition().equals(noItem))e.setCanceled(true);};
                NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST,reject);
                try{check(kind+" rejected native ore drop grants no item",harvest(w,q,noItem)&&drops(w,noItem,Items.RAW_GOLD)==0);}finally{NeoForge.EVENT_BUS.unregister(reject);}
                var named=at.get(7);var nt=tool(q,Items.DIAMOND_PICKAXE);nt.set(DataComponents.CUSTOM_NAME,Component.literal("Fixture"));
                check(kind+" named pick preserves vanilla loot",harvest(w,q,named)&&nt.getDamageValue()==1&&drops(w,named,Items.RAW_GOLD)==1);
                var last=at.get(8);var ft=tool(q,Items.IRON_PICKAXE);ft.setDamageValue(ft.getMaxDamage()-1);
                check(kind+" breaking tool preserves vanilla loot and breakage",harvest(w,q,last)&&q.getMainHandItem().isEmpty()&&drops(w,last,Items.RAW_GOLD)==1);
                var swapped=at.get(9);tool(q,Items.IRON_PICKAXE);
                Consumer<BlockDropsEvent> swap=e->{if(e.getPos().equals(swapped))e.getDrops().getFirst().setItem(new ItemStack(Items.GOLD_NUGGET));};
                NeoForge.EVENT_BUS.addListener(swap);
                try{check(kind+" other-mod loot substitution retained",harvest(w,q,swapped)&&drops(w,swapped,Items.GOLD_NUGGET)==1&&drops(w,swapped,Items.RAW_GOLD)==0);}finally{NeoForge.EVENT_BUS.unregister(swap);}
                var creative=at.get(10);q.setGameMode(GameType.CREATIVE);
                check(kind+" creative removes ore without drops",harvest(w,q,creative)&&drops(w,creative,Items.RAW_GOLD)==0);q.setGameMode(GameType.SURVIVAL);
                var cloned=at.get(11);tool(q,Items.NETHERITE_PICKAXE);
                Consumer<BlockDropsEvent> clone=e->{if(e.getPos().equals(cloned)){var original=e.getDrops().getFirst();e.getDrops().set(0,new ItemEntity(w,original.getX(),original.getY(),original.getZ(),original.getItem().copy()));}};
                NeoForge.EVENT_BUS.addListener(clone);
                try{check(kind+" identical replacement entity retained but uncredited",harvest(w,q,cloned)&&drops(w,cloned,Items.RAW_GOLD)==1);}finally{NeoForge.EVENT_BUS.unregister(clone);}
            }
            check("queued ordered owner and denial SQL balance reads",mod.requestCommittedXp(p,XpStore.Skill.MINING,balance::set)&&mod.requestCommittedXp(q,XpStore.Skill.MINING,denied::set));
        }).thenWaitUntil(()->h.assertTrue(balance.get()>=0&&denied.get()>=0,"waiting for committed balances")).thenExecute(()->{
            check(reopen?"new native process recovers exact 9600 Mining XP":"six ore harvests credit exact 9600 Mining XP",balance.get()==EXPECTED);
            check(reopen?"denied actor remains at zero after DB restart":"all vanilla-only and rejected harvests credit no Mining XP",denied.get()==0);
        }).thenSucceed();
    }
}
