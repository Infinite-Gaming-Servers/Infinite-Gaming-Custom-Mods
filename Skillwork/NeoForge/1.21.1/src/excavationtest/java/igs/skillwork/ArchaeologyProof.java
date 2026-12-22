// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.nio.file.Path;
import java.util.function.Consumer;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.*;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.*;

/** Real NeoForge native actions and TLS developer fixture: no online accounts, existing worlds or production data. */
@GameTestHolder("skillwork")
@PrefixGameTestTemplate(false)
public final class ArchaeologyProof {
    private static final UUID OWNER=new UUID(0,61),OTHER=new UUID(0,62),LOW=new UUID(0,63),HIGH=new UUID(0,64);
    private static final AtomicInteger draws=new AtomicInteger();
    private static volatile boolean all;
    public static int draw(){if("1".equals(System.getenv("SK_NATIVE_GIGA_FIXTURE")))return GigaProof.draw();return all||draws.getAndIncrement()<2?0:9999;}
    private static String env(String n){return Objects.requireNonNull(System.getenv("SK_FIXTURE_"+n));}
    private static int count;
    private static void ck(String text,boolean ok){if(!ok)throw new AssertionError(text);System.out.println("PASS NEO-DIRT "+(++count)+" "+text);}
    private final List<Entity> seen=new ArrayList<>();private int refused;
    private BlockPos rejectBase,rejectTreasure;
    private void joining(EntityJoinLevelEvent e){
        var a=e.getEntity();
        if(a instanceof ItemEntity i){
            if((i.getItem().is(Items.DIRT)&&a.blockPosition().equals(rejectBase))||
                  (i.getItem().is(Items.POTATO)&&a.blockPosition().equals(rejectTreasure))){
                refused++;e.setCanceled(true);return;
            }
        }
        if(a instanceof ItemEntity||a instanceof ExperienceOrb)seen.add(a);
    }
    private int items(BlockPos x,Item kind){return seen.stream().filter(e->e instanceof ItemEntity&&e.blockPosition().equals(x)&&e.isAddedToLevel()).mapToInt(e->{var i=((ItemEntity)e).getItem();return i.is(kind)?i.getCount():0;}).sum();}
    private int orbs(BlockPos x){return seen.stream().filter(e->e instanceof ExperienceOrb&&e.blockPosition().equals(x)&&e.isAddedToLevel()).mapToInt(e->((ExperienceOrb)e).getValue()).sum();}
    static ServerPlayer actor(ServerLevel w,UUID id,String name,boolean op){
        var cookie=CommonListenerCookie.createInitial(new GameProfile(id,name),false);
        var p=new ServerPlayer(w.getServer(),w,cookie.gameProfile(),cookie.clientInformation());
        var wire=new Connection(PacketFlow.SERVERBOUND);new EmbeddedChannel(wire);
        w.getServer().getPlayerList().placeNewPlayer(wire,p,cookie);p.setGameMode(GameType.SURVIVAL);p.setNoGravity(true);
        if(op)w.getServer().getPlayerList().getOps().add(new ServerOpListEntry(cookie.gameProfile(),2,false));
        return p;
    }
    static ItemStack tool(ServerPlayer p,Item item){var s=new ItemStack(item);p.setItemInHand(InteractionHand.MAIN_HAND,s);return s;}
    static boolean harvest(ServerLevel w,ServerPlayer p,BlockPos x){
        p.moveTo(x.getX()+.5,x.getY()+1.05,x.getZ()+.5,0,90);p.setOnGround(true);
        return p.gameMode.destroyBlock(x)&&w.getBlockState(x).isAir();
    }
    static List<BlockPos> discover(ServerLevel w){
        List<BlockPos> sites=new ArrayList<>();
        for(int k=0;k<12&&sites.size()<12;k++){
            int cx=63+k,cz=65;w.setChunkForced(cx,cz,true);var c=w.getChunk(cx,cz);
            var collected=new ArrayList<BlockPos>();c.findBlocks(s->s.is(Blocks.DIRT),(p,s)->{
                if((p.getX()&15)>=2&&(p.getX()&15)<=13&&(p.getZ()&15)>=2&&(p.getZ()&15)<=13
                   &&((TimberChunk)c).skillwork$clean(p.asLong()))collected.add(p.immutable());});
            collected.sort(Comparator.<BlockPos>comparingInt(p->p.getX()).thenComparingInt(p->p.getZ()).thenComparing(Comparator.<BlockPos>comparingInt(p->p.getY()).reversed()));
            var cols=new HashSet<Long>();for(var p:collected)if(cols.add(ChunkPos.asLong(p.getX(),p.getZ()))&&sites.size()<12)sites.add(p);
        }
        if(sites.size()!=12)throw new AssertionError("No untouched stock generator Dirt");return sites;
    }
    private ServerPlayer p,q,low,high;private volatile long max=-1;private List<BlockPos>x;private volatile long own=-1,other=-1,small=-1;
    private void balances(SkillworkNeo mod){
        if(!mod.requestCommittedXp(p,XpStore.Skill.EXCAVATION,a->own=a)||
           !mod.requestCommittedXp(q,XpStore.Skill.EXCAVATION,a->other=a)||
           !mod.requestCommittedXp(low,XpStore.Skill.EXCAVATION,a->small=a))throw new AssertionError("Profile read unavailable");
    }
    @GameTest(template="empty",batch="dirt",timeoutTicks=3600)
    public static void excavation(GameTestHelper h){if("1".equals(System.getenv("SK_NATIVE_GIGA_FIXTURE")))new GigaProof().run(h);else new ArchaeologyProof().run(h);}
    private void run(GameTestHelper h){
        if(!DirtTreasures.ENABLED||!env("SCHEMA").matches("skillwork_fixture_[A-Za-z0-9_]+"))throw new AssertionError("Disposable database and explicit feature required");
        boolean replay="1".equals(System.getenv("SK_FIXTURE_REOPEN"));var mod=SkillworkNeo.loaded();var w=h.getLevel();var s=w.getServer();
        w.getGameRules().getRule(GameRules.RULE_DOBLOCKDROPS).set(true,s);
        Consumer<EntityJoinLevelEvent> listener=this::joining;NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST,listener);
        mod.begin(s,"127.0.0.1",Integer.parseInt(env("PORT")),env("SCHEMA"),Path.of(env("CA")),env("USER"),env("PASSWORD"),UUID.fromString(env("WORLD")));
        var seq=h.startSequence().thenWaitUntil(()->h.assertTrue(mod.readyFor(s),"Waiting for real writer")).thenExecute(()->{
            p=actor(w,OWNER,"DirtOwner",true);q=actor(w,OTHER,"DirtNeighbor",false);low=actor(w,LOW,"DirtNew",true);high=actor(w,HIGH,"DirtExpert",true);
            x=discover(w);tool(p,Items.IRON_SHOVEL);tool(q,Items.IRON_SHOVEL);tool(low,Items.IRON_SHOVEL);
        });
        if(replay){
            seq.thenExecute(()->balances(mod)).thenWaitUntil(()->h.assertTrue(own>=0&&other>=0&&small>=0,"Reopened balances")).thenExecute(()->{
                ck("original owner, second actor and unranked actor recover separately",own==201130&&other==201040&&small==40);
                s.getPlayerList().getOps().add(new ServerOpListEntry(q.getGameProfile(),2,false));
                ck("different authorized actor physically digs regenerated original stock site",harvest(w,q,x.get(0))&&items(x.get(0),Items.DIRT)==1);
                ck("original actor physically digs their second previously credited site",harvest(w,p,x.get(1))&&items(x.get(1),Items.DIRT)==1);
                own=other=small=-1;balances(mod);
            }).thenWaitUntil(()->h.assertTrue(own>=0&&other>=0&&small>=0,"Replayed observations settled")).thenExecute(()->{
                ck("reopened position conflict and same-owner replay cannot pay again",own==201130&&other==201040&&small==40&&draws.get()==0&&items(x.get(0),Items.POTATO)==0&&items(x.get(1),Items.POTATO)==0);
                NeoForge.EVENT_BUS.unregister(listener);
            }).thenSucceed();return;
        }
        seq.thenExecute(()->{
            ck("Retro potato eligibility matches exact level-100 cumulative boundary",GatheringProfile.threshold(100)==201000&&Archaeology.plan(200999,()->0).stream().noneMatch(f->f.treasure().id().equals("potato"))&&Archaeology.plan(201000,()->0).stream().anyMatch(f->f.treasure().id().equals("potato"))&&Archaeology.dirt().stream().anyMatch(t->t.id().equals("potato")&&t.level()==100&&t.chance10000()==300&&t.xp()==50));
            ck("all twelve chosen Dirt treasures have stock item identities",Archaeology.dirt().size()==12&&Archaeology.dirt().stream().allMatch(t->net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(net.minecraft.resources.ResourceLocation.withDefaultNamespace(t.id())).isPresent()));
            var shovel=p.getMainHandItem();ck("natural Dirt removed by actual Survival iron shovel with one wear and one dirt",harvest(w,p,x.get(0))&&items(x.get(0),Items.DIRT)==1&&shovel.getDamageValue()==1);
        }).thenWaitUntil(()->h.assertTrue(items(x.get(0),Items.POTATO)==1,"Waiting for actual post-commit potato")).thenExecute(()->{
            ck("native rank-one orb spawned with the single approved potato",orbs(x.get(0))==1);
            balances(mod);
        }).thenWaitUntil(()->h.assertTrue(own>=0&&other>=0&&small>=0,"Initial receipt snapshot")).thenExecute(()->{
            ck("base XP crossing threshold and accepted treasure XP commit independently",own==201050&&other==201000&&small==0);
            draws.set(0);rejectTreasure=x.get(1);ck("natural second dig retains one vanilla base drop",harvest(w,p,x.get(1))&&items(x.get(1),Items.DIRT)==1);
        }).thenWaitUntil(()->h.assertTrue(refused==1,"Optional native treasure was never offered")).thenExecute(()->{
            ck("rejected potato produces no registered item and no orb",items(x.get(1),Items.POTATO)==0&&orbs(x.get(1))==0);
            draws.set(0);var aba=x.get(2);ck("third canonical Dirt accepted before any subsequent mutation",harvest(w,p,aba));
            w.setBlockAndUpdate(aba,Blocks.STONE.defaultBlockState());w.setBlockAndUpdate(aba,Blocks.AIR.defaultBlockState());
            var y=x.get(3);tool(q,Items.WOODEN_AXE);ck("wrong-tool player still harvests vanilla Dirt",harvest(w,q,y)&&items(y,Items.DIRT)==1);
            var z=x.get(4);tool(q,Items.IRON_SHOVEL);w.setBlockAndUpdate(z,Blocks.AIR.defaultBlockState());w.setBlockAndUpdate(z,Blocks.DIRT.defaultBlockState());
            ck("replaced identical Dirt is tainted and remains physically harvestable",!((TimberChunk)w.getChunkAt(z)).skillwork$clean(z.asLong())&&harvest(w,q,z));
            q.setGameMode(GameType.CREATIVE);var c=x.get(5);ck("Creative dig has no native base drop",harvest(w,q,c)&&items(c,Items.DIRT)==0);q.setGameMode(GameType.SURVIVAL);
            var a=x.get(6);Consumer<BlockEvent.BreakEvent> veto=e->{if(e.getPos().equals(a))e.setCanceled(true);};NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST,veto);
            try{ck("cancellation leaves original Dirt untouched",!harvest(w,q,a)&&w.getBlockState(a).is(Blocks.DIRT)&&items(a,Items.DIRT)==0);}finally{NeoForge.EVENT_BUS.unregister(veto);}
            rejectBase=x.get(7);ck("refused native Dirt leaves no registered base item",harvest(w,q,rejectBase)&&items(rejectBase,Items.DIRT)==0&&refused==2);
            var last=tool(q,Items.IRON_SHOVEL);last.setDamageValue(last.getMaxDamage()-1);
            ck("last-durability denial preserves ordinary shovel break",harvest(w,q,x.get(8))&&q.getMainHandItem().isEmpty());
            tool(q,Items.IRON_SHOVEL);ck("permissionless ranked actor still earns normal Dirt base",!q.hasPermissions(2)&&harvest(w,q,x.get(9)));
            ck("authorized low-rank actor can dig but cannot gain a treasure",low.hasPermissions(2)&&harvest(w,low,x.get(10)));
            var pig=new net.minecraft.world.entity.animal.Pig(EntityType.PIG,w);pig.moveTo(q.position());w.addFreshEntity(pig);float hp=pig.getHealth();q.attack(pig);ck("real native animal hit does not trigger an Excavation reward path",pig.getHealth()<hp);
            own=other=small=-1;balances(mod);
        }).thenWaitUntil(()->h.assertTrue(own>=0&&other>=0&&small>=0,"All pending base receipts settled")).thenExecute(()->{
            ck("late stone-to-air replacement refuses treasure after legitimate base",items(x.get(2),Items.POTATO)==0&&orbs(x.get(2))==0&&own==201130);
            ck("wrong tool, placed, Creative, veto, rejected loot, final-use and combat produce no XP",other==201040&&items(x.get(9),Items.POTATO)==0&&orbs(x.get(9))==0);
            ck("unranked actor saved exactly 40 ordinary XP, no physical bonus",small==40&&items(x.get(10),Items.POTATO)==0&&orbs(x.get(10))==0);
            all=true;tool(high,Items.IRON_SHOVEL);ck("rank-1000 actor also performs an ordinary generated Dirt harvest",harvest(w,high,x.get(11))&&items(x.get(11),Items.DIRT)==1);
        }).thenWaitUntil(()->h.assertTrue(items(x.get(11),Items.NAME_TAG)==1,"Awaiting last accepted treasure")).thenExecute(()->{
            for(var t:Archaeology.dirt()){
                var type=net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(net.minecraft.resources.ResourceLocation.withDefaultNamespace(t.id())).orElseThrow();
                ck("one actual default "+t.id()+" treasure after a real eligible dig",items(x.get(11),type)==1);
            }
            ck("twelve rank-eight orb offers register as 96 real vanilla XP",orbs(x.get(11))==96);
            if(!mod.requestCommittedXp(high,XpStore.Skill.EXCAVATION,a->max=a))throw new AssertionError();
        }).thenWaitUntil(()->h.assertTrue(max>=0,"Waiting for twelve individual receipts")).thenExecute(()->{
            ck("all accepted native treasures have matching committed Excavation XP",max==GatheringProfile.threshold(1000)+40+Archaeology.dirt().stream().mapToInt(Archaeology.Treasure::xp).sum());
            NeoForge.EVENT_BUS.unregister(listener);
        }).thenSucceed();
    }
}
