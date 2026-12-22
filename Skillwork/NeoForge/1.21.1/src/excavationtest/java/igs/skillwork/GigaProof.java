// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

public final class GigaProof {
    private static final AtomicInteger ix=new AtomicInteger();private static volatile boolean favorable;
    static int draw(){return favorable&&ix.getAndIncrement()%4<2?0:9999;}
    private static String env(String k){return Objects.requireNonNull(System.getenv("SK_FIXTURE_"+k));}
    static int n;
    static void ck(String msg,boolean v){if(!v)throw new AssertionError(msg);System.out.println("PASS NEO-GIGA "+(++n)+" "+msg);}
    private final List<Entity> seen=new ArrayList<>();
    private int count(BlockPos x,Item kind){return seen.stream().filter(e->e instanceof ItemEntity i&&i.getItem().is(kind)&&e.blockPosition().equals(x)&&e.isAddedToLevel()).mapToInt(e->((ItemEntity)e).getItem().getCount()).sum();}
    private int orbs(BlockPos x){return seen.stream().filter(e->e instanceof ExperienceOrb&&e.blockPosition().equals(x)&&e.isAddedToLevel()).mapToInt(e->((ExperienceOrb)e).getValue()).sum();}
    private static java.sql.Connection holdWorld(){
        try{
            var props=new java.util.Properties();props.setProperty("user",env("USER"));props.setProperty("password",env("PASSWORD"));props.setProperty("sslMode","verify-full");props.setProperty("serverSslCert",env("CA"));props.setProperty("socketTimeout","3000");
            var driver=(java.sql.Driver)Class.forName("org.mariadb.jdbc.Driver").getDeclaredConstructor().newInstance();
            var con=driver.connect("jdbc:mariadb://127.0.0.1:"+Integer.parseInt(env("PORT"))+"/"+env("SCHEMA"),props);
            con.setAutoCommit(false);try(var lock=con.prepareStatement("SELECT revision FROM skillwork_world WHERE world=UNHEX(REPLACE(?,'-','')) FOR UPDATE")){lock.setString(1,env("WORLD"));try(var r=lock.executeQuery()){if(!r.next())throw new AssertionError("No disposable world row");}}return con;
        }catch(Exception e){throw new AssertionError("Disposable world lock unavailable",e);}
    }
    private int changedWear;private ServerPlayer p,q,low;private List<BlockPos>x;private volatile long a=-1,b=-1,c=-1;private ItemStack t;private int wear;
    private static void near(ServerPlayer p,BlockPos x){p.moveTo(x.getX()+.5,x.getY()+1.05,x.getZ()+.5,0,90);p.setOnGround(true);}
    private static boolean start(ServerPlayer p,BlockPos x){near(p,x);p.gameMode.handleBlockBreakAction(x,Action.START_DESTROY_BLOCK,Direction.UP,320,7);return p.serverLevel().getBlockState(x).isAir();}
    private static void abort(ServerPlayer p,BlockPos x){p.gameMode.handleBlockBreakAction(x,Action.ABORT_DESTROY_BLOCK,Direction.UP,320,8);}
    private static boolean raise(ServerPlayer p){return p.gameMode.useItem(p,p.serverLevel(),p.getMainHandItem(),InteractionHand.MAIN_HAND)==InteractionResult.PASS;}
    private void balances(SkillworkNeo mod){a=b=c=-1;
       if(!mod.requestCommittedXp(p,XpStore.Skill.EXCAVATION,x->a=x)||!mod.requestCommittedXp(q,XpStore.Skill.EXCAVATION,x->b=x)||!mod.requestCommittedXp(low,XpStore.Skill.EXCAVATION,x->c=x))throw new AssertionError();}
    void run(GameTestHelper h){
        if(!env("SCHEMA").startsWith("skillwork_fixture_")||!GigaDrill.ENABLED)throw new AssertionError("Disposable scoped ledger only");
        boolean reopen="1".equals(System.getenv("SK_FIXTURE_REOPEN"));var w=h.getLevel();var s=w.getServer();var mod=SkillworkNeo.loaded();
        w.getGameRules().getRule(GameRules.RULE_DOBLOCKDROPS).set(true,s);
        Consumer<EntityJoinLevelEvent> added=e->{if(e.getEntity() instanceof ItemEntity||e.getEntity() instanceof ExperienceOrb)seen.add(e.getEntity());};NeoForge.EVENT_BUS.addListener(added);
        mod.begin(s,"127.0.0.1",Integer.parseInt(env("PORT")),env("SCHEMA"),Path.of(env("CA")),env("USER"),env("PASSWORD"),UUID.fromString(env("WORLD")));
        var seq=h.startSequence().thenWaitUntil(()->h.assertTrue(mod.gigaReady(s),"Exact Giga schema / writer not ready")).thenExecute(()->{
            p=ArchaeologyProof.actor(w,new UUID(0,61),"GigaOwner",true);q=ArchaeologyProof.actor(w,new UUID(0,62),"GigaNovice",true);low=ArchaeologyProof.actor(w,new UUID(0,63),"GigaOther",false);
            for(var user:List.of(p,q,low))ArchaeologyProof.tool(user,Items.IRON_SHOVEL);
            x=ArchaeologyProof.discover(w);balances(mod);
        }).thenWaitUntil(()->h.assertTrue(a>=0&&b>=0&&c>=0,"Ledger snapshot not received"));
        if(reopen){
            seq.thenExecute(()->{
                ck("durable pre-crash Giga owner, novice and denied-owner balances reopen",a==201510&&b==201160&&c==201040);
                t=p.getMainHandItem();ck("no active speed survives a new process and local player session",!start(p,x.get(11)));abort(p,x.get(11));
                ck("previously boosted generated location is ordinarily harvestable after restore",raise(p)&&ArchaeologyProof.harvest(w,p,x.get(0))&&count(x.get(0),Items.DIRT)==1);
                ck("new valid raise and native dig on fresh position during persisted cooldown stay physically normal",raise(p)&&ArchaeologyProof.harvest(w,p,x.get(11))&&count(x.get(11),Items.DIRT)==1);
                balances(mod);
            }).thenWaitUntil(()->h.assertTrue(a>=0,"Cooldown read")).thenExecute(()->{
                ck("replayed site adds zero and a fresh cooldown site adds exactly 40 with no hidden wear",a==201550&&t.getDamageValue()==2&&count(x.get(0),Items.POTATO)==0&&count(x.get(11),Items.POTATO)==0);
                NeoForge.EVENT_BUS.unregister(added);
            }).thenSucceed();return;
        }
        seq.thenExecute(()->{
            ck("pinned duration brackets use Retro levels, not standard-mode levels",GigaDrill.seconds(50)==3&&GigaDrill.seconds(100)==4&&GigaDrill.seconds(1000)==22&&GigaDrill.seconds(2000)==22);
            ck("default unlock 50, configured test unlock 100, and invalid threshold fails closed",GigaDrill.minimum(null)==50&&GigaDrill.MIN_LEVEL==100&&GigaDrill.minimum("49")==Integer.MAX_VALUE&&GigaDrill.minimum("not-a-level")==Integer.MAX_VALUE);
            Consumer<PlayerInteractEvent.RightClickItem> veto=e->{if(e.getEntity()==p){e.setCancellationResult(InteractionResult.PASS);e.setCanceled(true);}};
            NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST,veto);
            try{ck("real NeoForge right-click veto may return PASS but does not prepare",raise(p));}finally{NeoForge.EVENT_BUS.unregister(veto);}
            t=p.getMainHandItem();ck("following canceled raise yields one normal harvested Dirt",ArchaeologyProof.harvest(w,p,x.get(2))&&count(x.get(2),Items.DIRT)==1&&t.getDamageValue()==1);
            ck("rank-99 user can raise and physically cross the configured eligibility threshold",raise(q)&&ArchaeologyProof.harvest(w,q,x.get(3)));
            ck("player without ability permission performs an ordinary vanilla dig",!low.hasPermissions(2)&&raise(low)&&ArchaeologyProof.harvest(w,low,x.get(4)));
            balances(mod);
        }).thenWaitUntil(()->h.assertTrue(a>=0&&b>=0&&c>=0,"Basic denials")).thenExecute(()->{
            ck("veto, rank before award, and permission denial each pay only 40 with one wear",a==201040&&b==201000&&c==201040&&p.getMainHandItem().getDamageValue()==1&&q.getMainHandItem().getDamageValue()==1&&low.getMainHandItem().getDamageValue()==1);
            ck("genuine uncanceled right-click returns unchanged plain shovel",raise(p)&&p.getMainHandItem()==t);
        }).thenIdle(81).thenExecute(()->{
            ck("preparation expires before a later legitimate native dig",ArchaeologyProof.harvest(w,p,x.get(5))&&count(x.get(5),Items.DIRT)==1);
            ck("another original plain shovel can be raised",raise(p));t=ArchaeologyProof.tool(p,Items.IRON_SHOVEL);
            ck("same-kind replacement stack cannot continue another object's preparation",ArchaeologyProof.harvest(w,p,x.get(6))&&t.getDamageValue()==1);
            var placed=x.get(7);w.setBlockAndUpdate(placed,Blocks.AIR.defaultBlockState());w.setBlockAndUpdate(placed,Blocks.DIRT.defaultBlockState());
            ck("identical replacement is not a fresh Giga target",!((TimberChunk)w.getChunkAt(placed)).skillwork$clean(placed.asLong()));
            balances(mod);
        }).thenWaitUntil(()->h.assertTrue(a>=0,"Expired and swapped read")).thenExecute(()->{
            ck("expired raise and exchanged shovel both receive only base XP",a==201120&&t.getDamageValue()==1);
            favorable=true;ix.set(0);wear=t.getDamageValue();ck("legitimate raise and fresh Dirt retain one vanilla drop and exactly one immediate wear",raise(p)&&ArchaeologyProof.harvest(w,p,x.get(0))&&count(x.get(0),Items.DIRT)==1&&t.getDamageValue()==wear+1);
        }).thenWaitUntil(()->h.assertTrue(count(x.get(0),Items.POTATO)==3,"Waiting for SQL grant and three native treasure rolls")).thenExecute(()->{
            ck("committed activation gives exactly one extra shovel wear and three rank-one native orbs",t.getDamageValue()==wear+2&&orbs(x.get(0))==3&&count(x.get(0),Items.DIRT)==1);
            favorable=false;
            ck("actual START on placed Dirt does not receive fresh-Dirt speed",!start(p,x.get(7)));abort(p,x.get(7));
            ck("actual START on fresh stock Dirt performs the scoped boosted break",start(p,x.get(1))&&count(x.get(1),Items.DIRT)==1);
        }).thenWaitUntil(()->h.assertTrue(t.getDamageValue()==wear+4,"Waiting for second logged boosted wear")).thenExecute(()->{
            var pig=new net.minecraft.world.entity.animal.Pig(EntityType.PIG,w);pig.moveTo(p.position());w.addFreshEntity(pig);float hp=pig.getHealth();p.attack(pig);ck("real shovel hit on an animal remains vanilla",pig.getHealth()<hp);
            balances(mod);
        }).thenWaitUntil(()->h.assertTrue(a>=0&&b>=0&&c>=0,"Wait for all three independent owner replies")).thenExecute(()->{
            ck("two accepted boosted Dirt positions, three potato receipts, and zero combat XP (owners "+a+","+b+","+c+")",a==201510&&b==201000&&c==201040&&count(x.get(1),Items.POTATO)==0);
            var near=ArchaeologyProof.tool(q,Items.IRON_SHOVEL);near.setDamageValue(near.getMaxDamage()-3);
            ck("near-final stock shovel can dig without two extra physical effects",raise(q)&&ArchaeologyProof.harvest(w,q,x.get(9))&&near.getDamageValue()==near.getMaxDamage()-2);
            balances(mod);
        }).thenWaitUntil(()->h.assertTrue(b>=0,"Near-final-tool receipt")).thenExecute(()->{
            ck("level-qualified but nearly exhausted shovel receives ordinary 40 only",b==201040);
            t=ArchaeologyProof.tool(q,Items.IRON_SHOVEL);favorable=true;ix.set(0);
            try(var held=holdWorld()){
                ck("new eligible shovel physically digs once while MariaDB world row is locked",raise(q)&&ArchaeologyProof.harvest(w,q,x.get(8))&&count(x.get(8),Items.DIRT)==1&&t.getDamageValue()==1);
                var pig=new net.minecraft.world.entity.animal.Pig(EntityType.PIG,w);pig.moveTo(q.position());w.addFreshEntity(pig);float health=pig.getHealth();q.attack(pig);changedWear=t.getDamageValue();
                ck("legitimate combat changes the same shovel before acknowledgment",pig.getHealth()<health&&changedWear>1&&q.getMainHandItem()==t);
                held.rollback();
            }catch(java.sql.SQLException e){throw new AssertionError("Disposable release failed",e);}
            balances(mod);
        }).thenWaitUntil(()->h.assertTrue(b>=0,"Late wear change fence")).thenExecute(()->{
            ck("accepted original dig commits 120 but changed wear cancels every optional effect",b==201160&&t.getDamageValue()==changedWear&&count(x.get(8),Items.POTATO)==0&&orbs(x.get(8))==0);
            NeoForge.EVENT_BUS.unregister(added);
        }).thenSucceed();
    }
}
