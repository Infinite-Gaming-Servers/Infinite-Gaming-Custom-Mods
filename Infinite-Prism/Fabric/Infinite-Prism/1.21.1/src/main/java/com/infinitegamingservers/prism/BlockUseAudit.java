package com.infinitegamingservers.prism;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;

/** Stock oak-only player transition observation, never modifies vanilla states. */
public final class BlockUseAudit {
    private static final ThreadLocal<Action> current=new ThreadLocal<>();
    private static BlockUseAudit live;
    private final MinecraftServer server;
    private final MariaBlockUseWriter writer;
    private BlockUseAudit(MinecraftServer server,MariaBlockUseWriter writer){this.server=server;this.writer=writer;}
    static void start(MinecraftServer s){
        var w=MariaBlockUseWriter.configured();if(w!=null)live=new BlockUseAudit(s,w);
    }
    static void stop(MinecraftServer s){
        if(live!=null&&live.server==s){var a=live;live=null;a.writer.close();}
    }
    public static Action beforePacket(ServerGamePacketListenerImpl listener,ServerPlayer player,Level supplied,
            InteractionHand hand,BlockHitResult hit){
        var a=live;
        if(a==null||current.get()!=null||hand!=InteractionHand.MAIN_HAND||!(supplied instanceof ServerLevel level))return null;
        try{
            var at=hit.getBlockPos().immutable();
            if(!a.ready(listener,player,level,at))return null;
            var state=level.getBlockState(at);
            if(!state.is(Blocks.OAK_DOOR)&&!state.is(Blocks.OAK_TRAPDOOR))return null;
            var use=new Action(a,listener,player,level,at);
            current.set(use);return use;
        }catch(RuntimeException doubtful){return null;}
    }
    public static Toggle beforeToggle(Object block,BlockState state,Level supplied,BlockPos hit,Player player){
        var a=current.get();
        if(a==null||a.pending!=null||player!=a.player||supplied!=a.level||!a.hit.equals(hit))return null;
        try{
            if(!a.audit.ready(a.listener,a.player,a.level,hit)||state!=a.level.getBlockState(hit))return null;
            if(block==Blocks.OAK_TRAPDOOR&&state.is(Blocks.OAK_TRAPDOOR)){
                if(state.getValue(TrapDoorBlock.POWERED)||state.getValue(TrapDoorBlock.WATERLOGGED)||a.level.hasNeighborSignal(hit))return null;
                var t=new Toggle(a,hit,null,state.setValue(TrapDoorBlock.OPEN,!state.getValue(TrapDoorBlock.OPEN)),null,
                    MariaBlockUseWriter.Kind.OAK_TRAPDOOR,MariaBlockUseWriter.Part.SINGLE,!state.getValue(TrapDoorBlock.OPEN));
                a.pending=t;return t;
            }
            if(block!=Blocks.OAK_DOOR||!state.is(Blocks.OAK_DOOR))return null;
            boolean upperHit=state.getValue(DoorBlock.HALF)==DoubleBlockHalf.UPPER;
            var low=upperHit?hit.below():hit;var high=low.above();
            if(!unpowered(a.level,low,high))return null;
            var bottom=a.level.getBlockState(low);var top=a.level.getBlockState(high);
            if(!bottom.is(Blocks.OAK_DOOR)||!top.is(Blocks.OAK_DOOR)
                ||bottom.getValue(DoorBlock.HALF)!=DoubleBlockHalf.LOWER||top.getValue(DoorBlock.HALF)!=DoubleBlockHalf.UPPER
                ||bottom!=top.setValue(DoorBlock.HALF,DoubleBlockHalf.LOWER)||bottom.getValue(DoorBlock.POWERED))return null;
            boolean opened=!bottom.getValue(DoorBlock.OPEN);
            var t=new Toggle(a,low,high,bottom.setValue(DoorBlock.OPEN,opened),top.setValue(DoorBlock.OPEN,opened),
                MariaBlockUseWriter.Kind.OAK_DOOR,upperHit?MariaBlockUseWriter.Part.UPPER:MariaBlockUseWriter.Part.LOWER,opened);
            a.pending=t;return t;
        }catch(RuntimeException doubtful){return null;}
    }
    public static void afterToggle(Toggle t,InteractionResult result){
        if(t==null||current.get()!=t.a||t.a.pending!=t||result==null||!result.consumesAction())return;
        try{if(observed(t))t.confirmed=true;}catch(RuntimeException doubtful){t.a.audit.writer.recordGap();}
    }
    public static void afterPacket(Action a,boolean ok){
        if(a==null||a!=current.get())return;
        current.remove();
        var t=a.pending;
        if(!ok||t==null||!t.confirmed||a.audit!=live)return;
        try{
            if(!a.audit.ready(a.listener,a.player,a.level,a.hit)||!observed(t))return;
            a.audit.writer.observe(new MariaBlockUseWriter.Event(System.currentTimeMillis(),a.player.getUUID(),
                a.level.dimension().location().toString(),t.low.getX(),t.low.getY(),t.low.getZ(),t.kind,t.part,t.opened));
        }catch(RuntimeException doubtful){a.audit.writer.recordGap();}
    }
    private static boolean observed(Toggle t){
        var level=t.a.level;
        return unpowered(level,t.low,t.high)&&level.getBlockState(t.low)==t.expectedLow
            &&(t.high==null||level.getBlockState(t.high)==t.expectedHigh);
    }
    private static boolean unpowered(ServerLevel l,BlockPos lo,BlockPos hi){
        return l.isInWorldBounds(lo)&&l.hasChunkAt(lo)&&!l.hasNeighborSignal(lo)
            &&(hi==null||l.isInWorldBounds(hi)&&l.hasChunkAt(hi)&&!l.hasNeighborSignal(hi));
    }
    private boolean ready(ServerGamePacketListenerImpl listener,ServerPlayer p,ServerLevel l,BlockPos at){
        return server.isSameThread()&&p.getClass()==ServerPlayer.class&&p.getServer()==server&&p.serverLevel()==l
            &&p.connection==listener&&listener.isAcceptingMessages()&&server.getPlayerList().getPlayer(p.getUUID())==p
            &&!p.isSpectator()&&l.isInWorldBounds(at)&&l.hasChunkAt(at)&&p.canInteractWithBlock(at,0.0D);
    }
    public static final class Action{
        private final BlockUseAudit audit;private final ServerGamePacketListenerImpl listener;private final ServerPlayer player;
        private final ServerLevel level;private final BlockPos hit;private Toggle pending;
        private Action(BlockUseAudit a,ServerGamePacketListenerImpl l,ServerPlayer p,ServerLevel level,BlockPos hit){
            this.audit=a;this.listener=l;this.player=p;this.level=level;this.hit=hit;
        }
    }
    public static final class Toggle{
        private final Action a;private final BlockPos low,high;private final BlockState expectedLow,expectedHigh;
        private final MariaBlockUseWriter.Kind kind;private final MariaBlockUseWriter.Part part;private final boolean opened;
        private boolean confirmed;
        private Toggle(Action a,BlockPos low,BlockPos high,BlockState expectedLow,BlockState expectedHigh,
                       MariaBlockUseWriter.Kind kind,MariaBlockUseWriter.Part part,boolean opened){
            this.a=a;this.low=low;this.high=high;this.expectedLow=expectedLow;this.expectedHigh=expectedHigh;
            this.kind=kind;this.part=part;this.opened=opened;
        }
    }
}
