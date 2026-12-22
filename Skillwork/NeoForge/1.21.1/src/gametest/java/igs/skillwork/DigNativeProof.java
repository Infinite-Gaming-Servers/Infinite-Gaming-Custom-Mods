// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.*;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import static igs.skillwork.TimberNativeProof.*;

/** Ordinary shovel fixture, using existing natural full chunks only and an isolated synthetic GameTest player. */
final class DigNativeProof {
    private record Row(Block b,Item drop,int count,int xp){}
    private static final List<Row> ROWS=List.of(new Row(Blocks.CLAY,Items.CLAY_BALL,4,40),new Row(Blocks.DIRT,Items.DIRT,1,40),
        new Row(Blocks.ROOTED_DIRT,Items.ROOTED_DIRT,1,60),new Row(Blocks.COARSE_DIRT,Items.COARSE_DIRT,1,40),new Row(Blocks.PODZOL,Items.DIRT,1,40),
        new Row(Blocks.GRASS_BLOCK,Items.DIRT,1,40),new Row(Blocks.GRAVEL,Items.GRAVEL,1,40),new Row(Blocks.MYCELIUM,Items.DIRT,1,40),
        new Row(Blocks.SAND,Items.SAND,1,40),new Row(Blocks.RED_SAND,Items.RED_SAND,1,40),new Row(Blocks.SNOW,Items.SNOWBALL,0,20),new Row(Blocks.SNOW_BLOCK,Items.SNOWBALL,4,40),
        new Row(Blocks.SOUL_SAND,Items.SOUL_SAND,1,40),new Row(Blocks.SOUL_SOIL,Items.SOUL_SOIL,1,40),new Row(Blocks.MUD,Items.MUD,1,80),new Row(Blocks.MUDDY_MANGROVE_ROOTS,Items.MUDDY_MANGROVE_ROOTS,1,90));
    private static final Item[] SHOVELS={Items.WOODEN_SHOVEL,Items.STONE_SHOVEL,Items.GOLDEN_SHOVEL,Items.IRON_SHOVEL,Items.DIAMOND_SHOVEL,Items.NETHERITE_SHOVEL};
    static boolean nether(Block b){return b==Blocks.SOUL_SAND||b==Blocks.SOUL_SOIL;}
    static String id(Block b){return BuiltInRegistries.BLOCK.getKey(b).toString();}
    static String env(String k){return System.getenv("SK_FIXTURE_"+k);}
    static void ck(String n,boolean v){if(!v)throw new AssertionError(n);System.out.println("PASS DIG "+n);}
    private static final class Sites {
        final Map<Block,BlockPos> at=new IdentityHashMap<>();final Map<Block,List<BlockPos>> spare=new IdentityHashMap<>();
        final Set<String> seen=new HashSet<>();
        void scan(ServerLevel w,ChunkPos pos){
            if(!seen.add(w.dimension().location()+":"+pos))return;
            var c=w.getChunk(pos.x,pos.z); int[] n={0};
            c.findBlocks(TimberHarvest::dig,(p,s)->{
                if(!((TimberChunk)c).skillwork$clean(p.asLong()))return;
                var b=s.getBlock();var v=p.immutable();
                if(at.putIfAbsent(b,v)==null){System.out.println("FOUND DIG "+id(b)+" "+p.toShortString());n[0]++;return;}
                var l=spare.computeIfAbsent(b,k->new ArrayList<>()); if(l.size()<6&&l.stream().noneMatch(old->old.distManhattan(v)<2)&&at.get(b).distManhattan(v)>1){l.add(v);n[0]++;}
            });
            if(n[0]>0)w.setChunkForced(pos.x,pos.z,true);
        }
    }
    private static Sites discover(ServerLevel w,ServerLevel n){
        var s=new Sites();
        // Seed-0 chunk coordinates previously found by looking through natural biome/terrain output.
        // Reinspect each untouched chunk and its witness every run. Nothing is placed or premarked.
        for(int[] point:new int[][]{{1857,2246},{1403,2637},{645,3156},{690,3231},{-1077,5776},{384,-1840},{-1024,-552},{1439,2470}})
            s.scan(w,new ChunkPos(point[0]>>4,point[1]>>4));
        s.scan(n,new ChunkPos(1729>>4,2128>>4));
        if(!ROWS.stream().allMatch(r->s.at.containsKey(r.b)))throw new AssertionError("Incomplete native stock dig catalog");
        return s;
    }
    static void move(ServerPlayer p,ServerLevel w,BlockPos x){if(p.serverLevel()!=w)p.teleportTo(w,x.getX()+.5,x.getY()+1.05,x.getZ()+.5,0,90);}
    static void verify(GameTestHelper h){
        if(!"1".equals(System.getenv("SK_NATIVE_TIMBER_FIXTURE"))||!env("SCHEMA").matches("skillwork_fixture_[A-Za-z0-9_]+"))throw new IllegalArgumentException("Requires throwaway synthetic fixture");
        var w=h.getLevel();var server=w.getServer();var n=Objects.requireNonNull(server.getLevel(Level.NETHER));
        for(var l:List.of(w,n))l.getGameRules().getRule(GameRules.RULE_DOBLOCKDROPS).set(true,server);
        var m=SkillworkNeo.loaded();var own=new AtomicLong(-1);var denied=new AtomicLong(-1);
        boolean reopen="1".equals(env("REOPEN"));boolean old="1".equals(env("OLD_DIG"));
        m.begin(server,"127.0.0.1",Integer.parseInt(env("PORT")),env("SCHEMA"),Path.of(env("CA")),env("USER"),env("PASSWORD"),UUID.fromString(env("WORLD")));
        h.startSequence().thenWaitUntil(()->h.assertTrue(m.readyFor(server),"MariaDB writer pending")).thenExecute(()->{
            ck("stock fixture seed",w.getSeed()==0&&n.getSeed()==0);
            var p=actor(w,new UUID(0,331),"DigOwner");var q=actor(w,new UUID(0,332),"DigGuest");var folder=Path.of(env("ORE_SITES"));Sites s;BlockPos reserve;
            try{
                if(reopen||old){
                    // Recreate the same seed and load order for fresh native decoration; the reopened original is never reclassified.
                    s=old?new Sites():discover(w,n);var lines=Files.readAllLines(folder);if(lines.size()!=17)throw new AssertionError("Wrong saved fixture site count");
                    for(int i=0;i<ROWS.size();i++){var z=lines.get(i).split("\t");var row=ROWS.get(i);if(!z[0].equals(id(row.b)))throw new AssertionError();s.at.put(row.b,BlockPos.of(Long.parseLong(z[1])));}
                    reserve=BlockPos.of(Long.parseLong(lines.getLast().split("\t")[1]));
                }else{
                    s=discover(w,n);reserve=s.spare.get(Blocks.SAND).getFirst();var out=new ArrayList<String>();
                    ROWS.forEach(r->out.add(id(r.b)+"\t"+s.at.get(r.b).asLong()));out.add("reserve:sand\t"+reserve.asLong());Files.write(folder,out,StandardOpenOption.CREATE_NEW);
                }
            }catch(java.io.IOException e){throw new IllegalStateException(e);}
            if(old){
                var c=w.getChunkAt(reserve);ck("still-natural unmined reserve in reopened chunk has no verified origin",c.getBlockState(reserve).is(Blocks.SAND)&&!((TimberChunk)c).skillwork$clean(reserve.asLong()));
                tool(q,Items.DIAMOND_SHOVEL);ck("reloaded sand remains a normal harvest without XP",harvest(w,q,reserve)&&drops(w,reserve,Items.SAND)==1);
            }else{
                int index=0;
                for(var r:ROWS){
                    var l=nether(r.b)?n:w;var x=s.at.get(r.b);var c=l.getChunkAt(x);var state=c.getBlockState(x);move(p,l,x);
                    int need=r.b==Blocks.SNOW?state.getValue(SnowLayerBlock.LAYERS):r.count;
                    boolean nativeSite=state.is(r.b)&&((TimberChunk)c).skillwork$clean(x.asLong());
                    if(!nativeSite)System.out.println("Unexpected stock site "+id(r.b)+" at "+x.toShortString()+": actual "+state+" trusted="+((TimberChunk)c).skillwork$clean(x.asLong()));
                    ck((reopen?"regenerated ":"untouched ")+id(r.b)+" from current new chunk",nativeSite);
                    var shovel=tool(p,SHOVELS[index++%6]);int start=drops(l,x,r.drop)+(r.b==Blocks.GRAVEL?drops(l,x,Items.FLINT):0);
                    boolean done=harvest(l,p,x);int got=drops(l,x,r.drop)+(r.b==Blocks.GRAVEL?drops(l,x,Items.FLINT):0)-start;
                    ck((reopen?"replay ":"")+id(r.b)+" exact stock drops and shovel wear",done&&need==got&&shovel.getDamageValue()==1);
                }
                if(!reopen){
                    var a=s.spare.get(Blocks.GRASS_BLOCK).getFirst();tool(q,Items.DIAMOND_PICKAXE);ck("wrong tool still receives normal dirt and no progress",harvest(w,q,a)&&drops(w,a,Items.DIRT)==1);
                    var b=s.spare.get(Blocks.GRAVEL).getFirst();tool(q,Items.DIAMOND_SHOVEL);
                    Consumer<BlockDropsEvent> change=e->{if(e.getPos().equals(b)){var stack=e.getDrops().getFirst();stack.setItem(new ItemStack(stack.getItem().is(Items.FLINT)?Items.GRAVEL:Items.FLINT));}};
                    NeoForge.EVENT_BUS.addListener(change);try{ck("another mod exchanging the two legal gravel outputs cannot earn credit",harvest(w,q,b));}finally{NeoForge.EVENT_BUS.unregister(change);}
                    var t=s.spare.get(Blocks.DIRT).getFirst();w.setBlockAndUpdate(t,Blocks.AIR.defaultBlockState());w.setBlockAndUpdate(t,Blocks.DIRT.defaultBlockState());tool(q,Items.WOODEN_SHOVEL);
                    ck("dirt removed and replaced at original site remains tainted",!((TimberChunk)w.getChunkAt(t)).skillwork$clean(t.asLong())&&harvest(w,q,t));
                    var z=s.spare.get(Blocks.CLAY).getFirst();tool(q,Items.STONE_SHOVEL);Consumer<BlockDropsEvent> quantity=e->{if(e.getPos().equals(z))e.getDrops().getFirst().getItem().setCount(3);};
                    NeoForge.EVENT_BUS.addListener(quantity);try{ck("modified clay yield kept in game without XP",harvest(w,q,z)&&drops(w,z,Items.CLAY_BALL)==3);}finally{NeoForge.EVENT_BUS.unregister(quantity);}
                    for(var name:List.of("snow_bricks","snow_brick_stairs","snow_brick_slab","snow_brick_wall")){
                        var id=net.minecraft.resources.ResourceLocation.withDefaultNamespace(name);
                        ck(name+" is absent from the actual stock server registry and unrewarded",BuiltInRegistries.BLOCK.getOptional(id).isEmpty()&&GatheringCatalog.block(id.toString())==null);
                    }
                    ck("unsupported diggable and suspicious blocks cannot enter catalog",GatheringCatalog.block("minecraft:farmland")==null&&!TimberHarvest.dig(Blocks.SUSPICIOUS_SAND.defaultBlockState())&&GatheringCatalog.block("other:snow_bricks")==null);
                }
            }
            ck("accepted owner and denied actor balance reads queued",m.requestCommittedXp(p,XpStore.Skill.EXCAVATION,own::set)&&m.requestCommittedXp(q,XpStore.Skill.EXCAVATION,denied::set));
        }).thenWaitUntil(()->h.assertTrue(own.get()>=0&&denied.get()>=0,"waiting for committed balances")).thenExecute(()->{
            ck(old?"reopened reserve did not mint an award":reopen?"all original sites replay without changed balance":"sixteen stock harvests commit exactly 730 Excavation XP",own.get()==730&&denied.get()==0);
        }).thenSucceed();
    }
}
