package com.infinitegamingservers.prism;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;

/** Metadata only, exact stock sign command packet and native committed side. */
public final class SignAudit {
    private static SignAudit live;
    private final MinecraftServer server;
    private final MariaSignWriter writer;
    private SignAudit(MinecraftServer server,MariaSignWriter writer){this.server=server;this.writer=writer;}

    static void start(MinecraftServer server) {
        var writer=MariaSignWriter.configured();
        if(writer!=null) live=new SignAudit(server,writer);
    }

    static void stop(MinecraftServer server) {
        if(live!=null && live.server==server) {
            var old=live;
            live=null;
            old.writer.close();
        }
    }

    public static Token before(ServerGamePacketListenerImpl listener,SignBlockEntity sign,Player actor,boolean front) {
        var audit=live;
        if(audit==null||!(actor instanceof ServerPlayer p))return null;
        try {
            var level=p.serverLevel();
            var at=sign.getBlockPos();
            if (!eligible(audit,listener,p,level,sign,at)
                || !p.getUUID().equals(sign.getPlayerWhoMayEdit()))return null;
            return new Token(audit,listener,p,level,sign,at.immutable(),front,sign.getText(front),sign.getText(!front));
        } catch(RuntimeException ignored){return null;}
    }

    // No native changes. Read SignText component references transiently only for structural equality.
    // They are never copied, displayed, hashed, logged, queued or persisted by the observer.
    public static void after(Token t) {
        if(t==null||t.audit!=live)return;
        try {
            if(!eligible(t.audit,t.listener,t.player,t.level,t.sign,t.pos)||t.sign.getPlayerWhoMayEdit()!=null
                || t.opposite!=t.sign.getText(!t.front))return;
            SignText now=t.sign.getText(t.front);
            if(now==t.before)return;
            boolean changed=false;
            for(int row=0;row<4;row++){
                if(!t.before.getMessage(row,false).equals(now.getMessage(row,false))
                    ||!t.before.getMessage(row,true).equals(now.getMessage(row,true)))changed=true;
            }
            if(!changed)return;
            t.audit.writer.observe(new MariaSignWriter.Event(System.currentTimeMillis(),t.player.getUUID(),
                t.level.dimension().location().toString(),t.pos.getX(),t.pos.getY(),t.pos.getZ(),t.front));
        }catch(RuntimeException ignored){t.audit.writer.recordGap();}
    }

    private static boolean eligible(SignAudit a,ServerGamePacketListenerImpl listener,ServerPlayer p,
           ServerLevel level,SignBlockEntity sign,BlockPos at) {
        if (!a.server.isSameThread()||p.getServer()!=a.server|| p.serverLevel()!=level||p.connection!=listener
            ||!listener.isAcceptingMessages()||a.server.getPlayerList().getPlayer(p.getUUID())!=p
            ||p.isSpectator()||sign.getClass()!=SignBlockEntity.class||sign.isWaxed()||sign.getLevel()!=level
            ||!level.isInWorldBounds(at)||!level.hasChunkAt(at)||!p.canInteractWithBlock(at,0.0D)
            ||level.getBlockEntity(at)!=sign)return false;
        var type=level.getBlockState(at);
        return type.is(Blocks.OAK_SIGN)||type.is(Blocks.OAK_WALL_SIGN);
    }

    public static final class Token {
        private final SignAudit audit;
        private final ServerGamePacketListenerImpl listener;
        private final ServerPlayer player;
        private final ServerLevel level;
        private final SignBlockEntity sign;
        private final BlockPos pos;
        private final boolean front;
        private final SignText before;
        private final SignText opposite;
        private Token(SignAudit audit,ServerGamePacketListenerImpl listener,ServerPlayer player,ServerLevel level,
                SignBlockEntity sign,BlockPos pos,boolean front,SignText before,SignText opposite) {
            this.audit=audit;this.listener=listener;this.player=player;this.level=level;this.sign=sign;
            this.pos=pos;this.front=front;this.before=before;this.opposite=opposite;
        }
    }
}
