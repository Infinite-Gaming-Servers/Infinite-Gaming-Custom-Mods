package com.infinitegamingservers.prism;

import java.util.OptionalInt;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.BlockHitResult;

/** Read-only metadata observer for a proven stock main-hand block-use/menu transition. No slot or inventory APIs. */
public final class InventoryOpenAudit {
    private static final ThreadLocal<Action> current=new ThreadLocal<>();
    private static InventoryOpenAudit live;
    private final MinecraftServer server;
    private final MariaInventoryWriter writer;
    private InventoryOpenAudit(MinecraftServer server,MariaInventoryWriter writer){this.server=server;this.writer=writer;}
    static void start(MinecraftServer server){
        var writer=MariaInventoryWriter.configured();
        if(writer!=null)live=new InventoryOpenAudit(server,writer);
    }
    static void stop(MinecraftServer server){
        if(live!=null&&live.server==server){var a=live;live=null;a.writer.close();}
    }
    public static Action beforePacket(ServerGamePacketListenerImpl listener,ServerPlayer player,Level supplied,
                                     InteractionHand hand,BlockHitResult hit){
        var a=live;
        if(a==null||current.get()!=null||hand!=InteractionHand.MAIN_HAND||!(supplied instanceof ServerLevel l))return null;
        try{
            var at=hit.getBlockPos().immutable();
            if(!a.ready(listener,player,l,at))return null;
            var action=new Action(a,listener,player,l,at);
            // Capture only after the exact native game-mode call site is reached.
            current.set(action);
            return action;
        }catch(RuntimeException notObserved){return null;}
    }
    public static Open beforeMenu(Object block,Player actor,MenuProvider provider){
        var a=current.get();
        if(a==null||a.result!=null||actor!=a.player)return null;
        try{
            if(!a.audit.ready(a.listener,a.player,a.level,a.at))return null;
            var kind=kind(a,block,provider);
            if(kind==null)return null;
            return new Open(a,block,provider,kind,a.player.containerMenu);
        }catch(RuntimeException notObserved){return null;}
    }
    public static void afterMenu(Open open,OptionalInt result){
        if(open==null||result==null||result.isEmpty())return;
        var a=open.a;
        if(a!=current.get()||a.result!=null)return;
        try{
            var menu=a.player.containerMenu;
            if(menu==open.before||!currentMenu(a,menu,result.getAsInt())||kind(a,open.block,open.provider)!=open.kind)return;
            a.result=new Completed(open,menu,result.getAsInt());
        }catch(RuntimeException notObserved){a.audit.writer.recordGap();}
    }
    public static void afterPacket(Action a,boolean completedNormally){
        if(a==null||a!=current.get())return;
        current.remove();
        var done=a.result;
        if(!completedNormally||done==null||a.audit!=live)return;
        try{
            if(!a.audit.ready(a.listener,a.player,a.level,a.at)||!currentMenu(a,done.menu,done.id)
                ||kind(a,done.open.block,done.open.provider)!=done.open.kind)return;
            a.audit.writer.observe(new MariaInventoryWriter.Event(System.currentTimeMillis(),a.player.getUUID(),
                a.level.dimension().location().toString(),a.at.getX(),a.at.getY(),a.at.getZ(),done.open.kind));
        }catch(RuntimeException notObserved){a.audit.writer.recordGap();}
    }
    private boolean ready(ServerGamePacketListenerImpl listener,ServerPlayer p,ServerLevel level,BlockPos at){
        return server.isSameThread()&&p.getClass()==ServerPlayer.class&&p.getServer()==server&&p.serverLevel()==level
            &&p.connection==listener&&listener.isAcceptingMessages()&&server.getPlayerList().getPlayer(p.getUUID())==p
            &&!p.isSpectator()&&level.isInWorldBounds(at)&&level.hasChunkAt(at)&&p.canInteractWithBlock(at,0.0D);
    }
    private static boolean currentMenu(Action a,AbstractContainerMenu menu,int id){
        // A reference/id/type of the actual native screen, not any slots, container data, name or contents.
        return a.player.containerMenu==menu&&a.player.inventoryMenu!=menu&&menu.getClass()==ChestMenu.class
            &&menu.containerId==id&&menu.getType()==MenuType.GENERIC_9x3;
    }
    private static MariaInventoryWriter.Kind kind(Action a,Object block,MenuProvider provider){
        var state=a.level.getBlockState(a.at);
        var entity=a.level.getBlockEntity(a.at);
        if(entity==null||entity!=provider||entity.getLevel()!=a.level||!entity.getBlockPos().equals(a.at))return null;
        if(block==Blocks.BARREL&&state.is(Blocks.BARREL)&&entity.getClass()==BarrelBlockEntity.class)return MariaInventoryWriter.Kind.BARREL;
        if(block==Blocks.CHEST&&state.is(Blocks.CHEST)&&state.getValue(ChestBlock.TYPE)==ChestType.SINGLE
            &&entity.getClass()==ChestBlockEntity.class)return MariaInventoryWriter.Kind.CHEST_SINGLE;
        return null;
    }
    public static final class Action {
        private final InventoryOpenAudit audit;private final ServerGamePacketListenerImpl listener;
        private final ServerPlayer player;private final ServerLevel level;private final BlockPos at;
        private Completed result;
        private Action(InventoryOpenAudit audit,ServerGamePacketListenerImpl listener,ServerPlayer p,ServerLevel level,BlockPos at){
            this.audit=audit;this.listener=listener;this.player=p;this.level=level;this.at=at;
        }
    }
    public static final class Open {
        private final Action a;private final Object block;private final MenuProvider provider;
        private final MariaInventoryWriter.Kind kind;private final AbstractContainerMenu before;
        private Open(Action a,Object block,MenuProvider provider,MariaInventoryWriter.Kind k,AbstractContainerMenu before){
            this.a=a;this.block=block;this.provider=provider;this.kind=k;this.before=before;
        }
    }
    private record Completed(Open open,AbstractContainerMenu menu,int id){}
}
