package dev.igs.recovery.forge120;

import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;

/** Detached stock connection constructor only: no listeners, player data, auth, world or socket. */
public final class NativeAbsence {
    private static void pass(String x,boolean ok){if(!ok)throw new AssertionError(x);System.out.println("PASS N "+x);}
    public static void main(String[] args){
        var channel=new Connection(PacketFlow.SERVERBOUND);
        pass("real stock detached Connection has no socket, receive listener or crypto state",
            !channel.isConnected()&&channel.getRemoteAddress()==null&&channel.getPacketListener()==null&&!channel.isEncrypted());
        pass("real stock detached native channel cannot enter the candidate's active auth predicate",
            !Forge120VoteClaims.verifiedChannel(channel,null));
        pass("missing stock canonical server, roster, player and listen handler cannot enter the native claim predicate",
            !Forge120VoteClaims.live(null,null,null));
        pass("missing transport and missing handler cannot enter the candidate's verified channel predicate",
            !Forge120VoteClaims.verifiedChannel(null,null));
    }
}
