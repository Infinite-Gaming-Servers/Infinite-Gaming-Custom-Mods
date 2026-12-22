package com.infinitegamingservers.prism;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** Records only exact stock source transitions in the current Survival player's vanilla bucket packet. */
public final class BucketAudit {
    private static final ThreadLocal<Action> current=new ThreadLocal<>();
    private static BucketAudit live;
    private final MinecraftServer server;
    private final MariaBucketWriter writer;
    private BucketAudit(MinecraftServer s,MariaBucketWriter w){server=s;writer=w;}
    static void start(MinecraftServer s){var w=MariaBucketWriter.configured();if(w!=null)live=new BucketAudit(s,w);}
    static void stop(MinecraftServer s){if(live!=null&&live.server==s){var a=live;live=null;a.writer.close();}}
    public static Action beforePacket(ServerGamePacketListenerImpl l,ServerPlayer p,Level given,
                                     InteractionHand hand,ItemStack held) {
        var a=live;
        if(a==null||current.get()!=null||hand!=InteractionHand.MAIN_HAND||!(given instanceof ServerLevel level))return null;
        try{
            if(!a.ready(l,p,level)||held.getCount()!=1||p.getItemInHand(hand)!=held)return null;
            Item item=held.getItem();
            if(item!=Items.BUCKET&&item!=Items.WATER_BUCKET&&item!=Items.LAVA_BUCKET)return null;
            var action=new Action(a,l,p,level,item);
            current.set(action);return action;
        }catch(RuntimeException uncertain){return null;}
    }
    public static Attempt beforeFill(BucketItem host,BucketPickup pickup,Player p,LevelAccessor level,BlockPos at,BlockState state){
        var a=current.get();
        if(a==null||a.attempt!=null||host!=Items.BUCKET||a.initial!=host||p!=a.player||level!=a.level)return null;
        try{
            if(!located(a,at)||a.level.getBlockState(at)!=state||pickup!=state.getBlock())return null;
            var fluid=state==stock(MariaBucketWriter.Fluid.WATER)?MariaBucketWriter.Fluid.WATER:
                state==stock(MariaBucketWriter.Fluid.LAVA)?MariaBucketWriter.Fluid.LAVA:null;
            if(fluid==null||!state.getFluidState().isSource())return null;
            var proof=new Attempt(a,at.immutable(),fluid,MariaBucketWriter.Kind.FILL);
            a.attempt=proof;return proof;
        }catch(RuntimeException uncertain){return null;}
    }
    public static Attempt beforeEmpty(BucketItem host,Player p,Level level,BlockPos at,BlockHitResult hit){
        var a=current.get();
        if(a==null||a.attempt!=null||host!=a.initial||p!=a.player||level!=a.level||hit==null||hit.getType()!=HitResult.Type.BLOCK)return null;
        try{
            var fluid=host==Items.WATER_BUCKET?MariaBucketWriter.Fluid.WATER:
                host==Items.LAVA_BUCKET?MariaBucketWriter.Fluid.LAVA:null;
            if(fluid==null||!hit.getBlockPos().relative(hit.getDirection()).equals(at)
                ||!located(a,at)||!located(a,hit.getBlockPos())||a.level.getBlockState(at)!=Blocks.AIR.defaultBlockState()
                ||!a.level.getFluidState(at).isEmpty())return null;
            var proof=new Attempt(a,at.immutable(),fluid,MariaBucketWriter.Kind.EMPTY);
            a.attempt=proof;return proof;
        }catch(RuntimeException uncertain){return null;}
    }
    public static void afterFill(Attempt t,ItemStack result){
        if(t!=null&&result!=null&&result.getCount()==1&&result.is(bucket(t.fluid)))after(t,true);
    }
    public static void afterEmpty(Attempt t,boolean nativePositive){after(t,nativePositive);}
    private static void after(Attempt t,boolean ok){
        if(t==null||!ok||current.get()!=t.a)return;
        try{t.proven=realized(t);}catch(RuntimeException doubtful){t.a.audit.writer.recordGap();}
    }
    public static void afterPacket(Action a,boolean accepted){
        if(a==null||current.get()!=a)return;
        current.remove();
        var t=a.attempt;
        if(!accepted||t==null||!t.proven||a.audit!=live)return;
        try{
            var now=a.player.getItemInHand(InteractionHand.MAIN_HAND);
            if(!located(a,t.at)||!realized(t)||now.getCount()!=1
                ||!now.is(t.kind==MariaBucketWriter.Kind.FILL?bucket(t.fluid):Items.BUCKET))return;
            a.audit.writer.observe(new MariaBucketWriter.Event(System.currentTimeMillis(),a.player.getUUID(),
                a.level.dimension().location().toString(),t.at.getX(),t.at.getY(),t.at.getZ(),t.fluid,t.kind));
        }catch(RuntimeException uncertain){a.audit.writer.recordGap();}
    }
    private static boolean realized(Attempt t){
        var level=t.a.level;
        if(t.kind==MariaBucketWriter.Kind.FILL)
            return level.getBlockState(t.at)==Blocks.AIR.defaultBlockState()&&level.getFluidState(t.at).isEmpty();
        return level.getBlockState(t.at)==stock(t.fluid)&&level.getFluidState(t.at).isSource();
    }
    private static BlockState stock(MariaBucketWriter.Fluid f){return (f==MariaBucketWriter.Fluid.WATER?Blocks.WATER:Blocks.LAVA).defaultBlockState();}
    private static Item bucket(MariaBucketWriter.Fluid f){return f==MariaBucketWriter.Fluid.WATER?Items.WATER_BUCKET:Items.LAVA_BUCKET;}
    private static boolean located(Action a,BlockPos pos){
        return a.audit.ready(a.listener,a.player,a.level)&&a.level.isInWorldBounds(pos)&&a.level.hasChunkAt(pos)
            &&a.player.canInteractWithBlock(pos,0.0D);
    }
    private boolean ready(ServerGamePacketListenerImpl l,ServerPlayer p,ServerLevel level){
        return server.isSameThread()&&p.getClass()==ServerPlayer.class&&p.getServer()==server&&p.serverLevel()==level
            &&p.connection==l&&l.isAcceptingMessages()&&server.getPlayerList().getPlayer(p.getUUID())==p
            &&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL;
    }
    public static final class Action {
        private final BucketAudit audit;private final ServerGamePacketListenerImpl listener;private final ServerPlayer player;
        private final ServerLevel level;private final Item initial;private Attempt attempt;
        private Action(BucketAudit audit,ServerGamePacketListenerImpl listener,ServerPlayer player,ServerLevel level,Item initial){
            this.audit=audit;this.listener=listener;this.player=player;this.level=level;this.initial=initial;
        }
    }
    public static final class Attempt{
        private final Action a;private final BlockPos at;private final MariaBucketWriter.Fluid fluid;
        private final MariaBucketWriter.Kind kind;private boolean proven;
        private Attempt(Action a,BlockPos at,MariaBucketWriter.Fluid fluid,MariaBucketWriter.Kind kind){
            this.a=a;this.at=at;this.fluid=fluid;this.kind=kind;
        }
    }
}
