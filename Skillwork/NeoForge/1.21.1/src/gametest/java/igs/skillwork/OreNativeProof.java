// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import static igs.skillwork.TimberNativeProof.*;

/** Tests inspect existing stock noise-generated deposits. No ore placement, generation or provenance overrides. */
final class OreNativeProof {
    private record Expected(Block block,Item drop,int lo,int hi,int xp) {}
    private static final List<Expected> ROWS=List.of(
        new Expected(Blocks.COAL_ORE,Items.COAL,1,1,400),new Expected(Blocks.DEEPSLATE_COAL_ORE,Items.COAL,1,1,700),
        new Expected(Blocks.COPPER_ORE,Items.RAW_COPPER,2,5,500),new Expected(Blocks.DEEPSLATE_COPPER_ORE,Items.RAW_COPPER,2,5,750),
        new Expected(Blocks.IRON_ORE,Items.RAW_IRON,1,1,900),new Expected(Blocks.DEEPSLATE_IRON_ORE,Items.RAW_IRON,1,1,1300),
        new Expected(Blocks.GOLD_ORE,Items.RAW_GOLD,1,1,1300),new Expected(Blocks.DEEPSLATE_GOLD_ORE,Items.RAW_GOLD,1,1,1900),
        new Expected(Blocks.REDSTONE_ORE,Items.REDSTONE,4,5,600),new Expected(Blocks.DEEPSLATE_REDSTONE_ORE,Items.REDSTONE,4,5,900),
        new Expected(Blocks.LAPIS_ORE,Items.LAPIS_LAZULI,4,9,800),new Expected(Blocks.DEEPSLATE_LAPIS_ORE,Items.LAPIS_LAZULI,4,9,1400),
        new Expected(Blocks.DIAMOND_ORE,Items.DIAMOND,1,1,2400),new Expected(Blocks.DEEPSLATE_DIAMOND_ORE,Items.DIAMOND,1,1,3600),
        new Expected(Blocks.EMERALD_ORE,Items.EMERALD,1,1,1000),new Expected(Blocks.DEEPSLATE_EMERALD_ORE,Items.EMERALD,1,1,1700),
        new Expected(Blocks.NETHER_GOLD_ORE,Items.GOLD_NUGGET,2,6,1300),new Expected(Blocks.NETHER_QUARTZ_ORE,Items.QUARTZ,1,1,300),
        new Expected(Blocks.ANCIENT_DEBRIS,Items.ANCIENT_DEBRIS,1,1,7777));
    private static String id(Block b){return BuiltInRegistries.BLOCK.getKey(b).toString();}
    private static boolean nether(Block b){return b==Blocks.NETHER_GOLD_ORE||b==Blocks.NETHER_QUARTZ_ORE||b==Blocks.ANCIENT_DEBRIS;}
    private static String env(String k){return System.getenv("SK_FIXTURE_"+k);}
    private static void check(String name,boolean ok){if(!ok)throw new AssertionError(name);System.out.println("PASS ORES "+name);}
    private static final class Locations {
        final Map<Block,BlockPos> original=new IdentityHashMap<>();
        final List<BlockPos> copper=new ArrayList<>(),diamond=new ArrayList<>(),red=new ArrayList<>();
        final Map<Block,Set<BlockPos>> extra=new IdentityHashMap<>();
        void scan(ServerLevel w,ChunkPos at){
            var c=w.getChunk(at.x,at.z);
            c.findBlocks(TimberHarvest::ore,(p,s)->{
                Block b=s.getBlock();
                if(!((TimberChunk)c).skillwork$clean(p.asLong()))return;
                if(original.putIfAbsent(b,p.immutable())==null){System.out.println("FOUND "+id(b)+" "+p.toShortString());return;}
                List<BlockPos> list=b==Blocks.COPPER_ORE?copper:b==Blocks.DEEPSLATE_DIAMOND_ORE?diamond:b==Blocks.DEEPSLATE_REDSTONE_ORE?red:null;
                if(list!=null&&list.size()<3&&!original.get(b).equals(p)&&extra.computeIfAbsent(b,ignored->new HashSet<>()).add(p.immutable()))list.add(p.immutable());
            });
            // Retain only the chunks which contain evidence to be harvested later in this test.
            if(original.entrySet().stream().anyMatch(e->nether(e.getKey())==(w.dimension()==Level.NETHER)&&new ChunkPos(e.getValue()).equals(at))
                ||(w.dimension()!=Level.NETHER&&java.util.stream.Stream.of(copper,red,diamond).flatMap(List::stream).anyMatch(p->new ChunkPos(p).equals(at))))
                w.setChunkForced(at.x,at.z,true);
        }
        boolean complete(boolean n){return ROWS.stream().filter(r->nether(r.block)==n).allMatch(r->original.containsKey(r.block))&&(n||(!copper.isEmpty()&&!diamond.isEmpty()&&!red.isEmpty()));}
    }
    private static Locations discover(ServerLevel ow,ServerLevel nw){
        var loc=new Locations();
        if(ow.getSeed()!=0L||nw.getSeed()!=0L)throw new AssertionError("Expected stock GameTest seed 0");
        // These seed-0 chunks were found by inspecting untouched stock generator output.
        // Looking up the deposits again is cheaper than a full mountain search in every CI job.
        for(int[] point:new int[][]{{1861,2242},{1870,2268},{1394,2638},{-2068,-577}})
            loc.scan(ow,new ChunkPos(point[0]>>4,point[1]>>4));
        for(int[] point:new int[][]{{1138,-918},{1121,-939},{1122,-917}})
            loc.scan(nw,new ChunkPos(point[0]>>4,point[1]>>4));
        if(!loc.complete(false)||!loc.complete(true))throw new AssertionError("Missing stock deposit or negative control");
        return loc;
    }
    private static void move(ServerPlayer p,ServerLevel w,BlockPos x){
        if(p.serverLevel()!=w)p.teleportTo(w,x.getX()+.5,x.getY()+1.05,x.getZ()+.5,0,90);
    }
    private static Item stockPick(Block b){
        if(b==Blocks.COAL_ORE)return Items.WOODEN_PICKAXE;
        if(b==Blocks.NETHER_QUARTZ_ORE)return Items.GOLDEN_PICKAXE;
        if(b==Blocks.COPPER_ORE||b==Blocks.DEEPSLATE_IRON_ORE)return Items.STONE_PICKAXE;
        if(b==Blocks.REDSTONE_ORE||b==Blocks.DEEPSLATE_EMERALD_ORE)return Items.IRON_PICKAXE;
        if(b==Blocks.ANCIENT_DEBRIS)return Items.NETHERITE_PICKAXE;
        return Items.DIAMOND_PICKAXE;
    }
    static void verify(GameTestHelper h){
        if(!"1".equals(System.getenv("SK_NATIVE_TIMBER_FIXTURE"))||!env("SCHEMA").matches("skillwork_fixture_[A-Za-z0-9_]+"))throw new IllegalStateException("Throwaway fixture required");
        var w=h.getLevel();var server=w.getServer();var nw=Objects.requireNonNull(server.getLevel(Level.NETHER));
        for(var l:List.of(w,nw))l.getGameRules().getRule(GameRules.RULE_DOBLOCKDROPS).set(true,server);
        var mod=SkillworkNeo.loaded();var value=new AtomicLong(-1);var negative=new AtomicLong(-1);boolean replay="1".equals(env("REOPEN"));
        mod.begin(server,"127.0.0.1",Integer.parseInt(env("PORT")),env("SCHEMA"),Path.of(env("CA")),env("USER"),env("PASSWORD"),UUID.fromString(env("WORLD")));
        h.startSequence().thenWaitUntil(()->h.assertTrue(mod.readyFor(server),"TLS MariaDB writer not yet ready")).thenExecute(()->{
            var p=actor(w,new UUID(0,131),"OreMiner");var q=actor(w,new UUID(0,132),"OreGuest"); Locations loc;
            var folder=Path.of(env("ORE_SITES"));
            try{
                if(replay){
                    loc=new Locations();var lines=Files.readAllLines(folder);if(lines.size()!=ROWS.size())throw new AssertionError("Missing pinned test positions");
                    for(int i=0;i<ROWS.size();i++){var tokens=lines.get(i).split("\\t");var row=ROWS.get(i);
                        if(tokens.length!=2||!tokens[0].equals(id(row.block)))throw new AssertionError("Invalid fixture record");
                        loc.original.put(row.block,BlockPos.of(Long.parseLong(tokens[1])));}
                }else{
                    loc=discover(w,nw);
                    Files.write(folder,ROWS.stream().map(row->id(row.block)+"\t"+loc.original.get(row.block).asLong()).toList(),StandardOpenOption.CREATE_NEW);
                }
            }catch(java.io.IOException ex){throw new IllegalStateException("Unable to stage fixture coordinates",ex);}
            for(var row:ROWS){
                var level=nether(row.block)?nw:w;var x=loc.original.get(row.block);var c=level.getChunkAt(x);level.setChunkForced(x.getX()>>4,x.getZ()>>4,true);
                check((replay?"regenerated ":"untouched ")+id(row.block),c.getBlockState(x).is(row.block)&&((TimberChunk)c).skillwork$clean(x.asLong()));
                move(p,level,x);var pick=tool(p,stockPick(row.block));
                if(row.block==Blocks.REDSTONE_ORE||row.block==Blocks.DEEPSLATE_REDSTONE_ORE){
                    level.getBlockState(x).attack(level,x,p);
                    check((replay?"replay ":"")+"vanilla redstone light transition "+id(row.block),level.getBlockState(x).getValue(RedStoneOreBlock.LIT)&&((TimberChunk)c).skillwork$clean(x.asLong()));
                }
                int before=drops(level,x,row.drop);boolean success=harvest(level,p,x);int count=drops(level,x,row.drop)-before;
                check((replay?"replay ":"")+"native "+id(row.block)+" vanilla drops and pick wear",success&&count>=row.lo&&count<=row.hi&&pick.getDamageValue()==1);
            }
            if(!replay){
                var a=loc.diamond.getFirst();tool(q,Items.STONE_PICKAXE);
                check("wrong tier keeps normal empty diamond harvest",harvest(w,q,a)&&drops(w,a,Items.DIAMOND)==0);
                var b=loc.copper.getFirst();tool(q,Items.DIAMOND_PICKAXE);
                Consumer<BlockDropsEvent> mutate=e->{if(e.getPos().equals(b)){var st=e.getDrops().getFirst().getItem();st.setCount(st.getCount()==2?3:2);}};
                NeoForge.EVENT_BUS.addListener(mutate);
                try{check("within-range post-event copper count change preserves vanilla-modified output but no credit",harvest(w,q,b)&&drops(w,b,Items.RAW_COPPER)>=2);}
                finally{NeoForge.EVENT_BUS.unregister(mutate);}
                var rx=loc.red.getFirst();w.setBlockAndUpdate(rx,Blocks.AIR.defaultBlockState());w.setBlockAndUpdate(rx,Blocks.DEEPSLATE_REDSTONE_ORE.defaultBlockState());
                w.getBlockState(rx).attack(w,rx,q);
                check("lit redstone replacement remains permanently ineligible after normal brightness change",!((TimberChunk)w.getChunkAt(rx)).skillwork$clean(rx.asLong())&&harvest(w,q,rx));
                var cow=Objects.requireNonNull(EntityType.COW.create(w));cow.setNoAi(true);cow.moveTo(q.getX(),q.getY(),q.getZ()+.5,0,0);check("fixture cow accepted",w.addFreshEntity(cow));
                float hp=cow.getHealth();tool(q,Items.WOODEN_SWORD);q.attack(cow);check("normal melee still damages fixture cow without any progression",cow.getHealth()<hp);
            }
            check("queued both current owner balances",mod.requestCommittedXp(p,XpStore.Skill.MINING,value::set)&&mod.requestCommittedXp(q,XpStore.Skill.MINING,negative::set));
        }).thenWaitUntil(()->h.assertTrue(value.get()>=0&&negative.get()>=0,"waiting for committed balances")).thenExecute(()->{
            check(replay?"native reharvests do not duplicate 29527 committed XP":"all 19 native ore payouts sum to exactly 29527 XP",value.get()==29527);
            check("player with denial cases remains at zero Mining XP",negative.get()==0);
        }).thenSucceed();
    }
}
