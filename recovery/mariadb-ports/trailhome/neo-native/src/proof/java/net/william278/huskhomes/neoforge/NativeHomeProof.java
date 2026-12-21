// SPDX-License-Identifier: Apache-2.0
package net.william278.huskhomes.neoforge;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.william278.huskhomes.database.Database;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

@GameTestHolder("trailhome")
@PrefixGameTestTemplate(false)
public final class NativeHomeProof {
    private static final UUID PLAYER=UUID.fromString("d3068e18-4457-4fc3-8afa-f08b1356f36d");
    private record Peer(EmbeddedChannel channel,ServerPlayer player){}
    private static void check(GameTestHelper h,String name,boolean actual) {
        h.assertTrue(actual,name);LoggerFactory.getLogger(NativeHomeProof.class).info("TRAILHOME_NATIVE_PASS {}",name);
    }
    private static Peer createPlayer(GameTestHelper h){
        var server=h.getLevel().getServer();
        var profile=new GameProfile(PLAYER,"TrailFixture");
        var cookie=CommonListenerCookie.createInitial(profile,false);
        var connection=new Connection(PacketFlow.SERVERBOUND);
        var channel=new EmbeddedChannel(connection);
        var player=new ServerPlayer(server,h.getLevel(),profile,cookie.clientInformation());
        server.getPlayerList().placeNewPlayer(connection,player,cookie);
        player.setGameMode(GameType.SURVIVAL);
        return new Peer(channel,player);
    }
    private static int execute(Peer p,String line){
        try {
            return p.player.getServer().getCommands().getDispatcher().execute(line,p.player.createCommandSourceStack());
        } catch(Exception e){ throw new AssertionError("Command failed: "+line,e); }
    }
    private static List<String> messages(Peer p){
        var out=new java.util.ArrayList<String>();Object packet;
        while((packet=p.channel.readOutbound())!=null)if(packet instanceof ClientboundSystemChatPacket msg)out.add(msg.content().getString());
        return out;
    }

    @GameTest(template="empty",timeoutTicks=1800)
    public static void nativeHomeOverMariaDb(GameTestHelper h){
        if(!"1".equals(System.getenv("TRAILHOME_NEO_FIXTURE"))) throw new IllegalStateException("Only a private fixture is allowed");
        var host=TrailhomeNeo.instance();
        var server=h.getLevel().getServer();
        check(h,"official NeoForge server lifecycle enabled the mod",host.isReady()&&host.getServer()==server);
        check(h,"MariaDB database loaded without local fallback",host.getSettings().getDatabase().getType()==Database.Type.MARIADB&&host.getDatabase().isLoaded());
        check(h,"real NeoForge RegisterCommandsEvent installed namespaced sethome",
            server.getCommands().getDispatcher().getRoot().getChild("huskhomes:sethome")!=null);
        var origin=h.absolutePos(new BlockPos(1,2,1));
        var p=createPlayer(h);
        p.player.setNoGravity(true);
        if ("1".equals(System.getenv("TRAILHOME_NEO_RESTART"))) {
            var cached = new AtomicReference<net.william278.huskhomes.position.Home>();
            host.runAsync(()->cached.set(host.getDatabase().getHomes(host.getOnlineUser(PLAYER)).stream()
                .filter(c->c.getName().equals("refuge")).findFirst().orElse(null)));
            h.startSequence().thenWaitUntil(()->h.assertTrue(cached.get()!=null,"waiting for old MariaDB row"))
                .thenExecute(()->{
                    var record=cached.get();
                    check(h,"fresh NeoForge process reloads migrated schema and same owner home",record.getName().equals("refuge"));
                    check(h,"saved native orientation survives restart",record.getYaw()==0&&record.getPitch()==0);
                    p.player.moveTo(record.getX()+2,record.getY(),record.getZ(),0,0);
                    execute(p,"huskhomes:home refuge");
                }).thenWaitUntil(()->{
                    var record=cached.get();
                    h.assertTrue(p.player.getX()==record.getX()&&p.player.getY()==record.getY()&&p.player.getZ()==record.getZ(),
                        "waiting for persisted-home teleport in fresh JVM");
                }).thenExecute(()->check(h,"real native teleport uses persisted coordinates in fresh JVM",true)).thenSucceed();
            return;
        }
        p.player.moveTo(origin.getX()+.5,origin.getY(),origin.getZ()+.5,0,0);
        try {
            int result=server.getCommands().getDispatcher().execute("huskhomes:setwarp forbidden",p.player.createCommandSourceStack());
            h.assertTrue(result==0,"survival player could run operator warp command");
        } catch(com.mojang.brigadier.exceptions.CommandSyntaxException expected) {
            check(h,"survival player cannot invoke operator warp command",true);
        }
        check(h,"native player login registered exact actor identity",host.getOnlineUser(PLAYER) instanceof NeoPlayer neo&&neo.player()==p.player);
        AtomicReference<Boolean> userFound=new AtomicReference<>();
        host.runAsync(()->userFound.set(host.getDatabase().getUser(PLAYER).isPresent()));
        var home=new AtomicReference<net.william278.huskhomes.position.Home>();
        var polling=new java.util.concurrent.atomic.AtomicBoolean();
        var listSeen=new AtomicReference<Boolean>(false);
        var q=h.startSequence().thenWaitUntil(()->h.assertTrue(Boolean.TRUE.equals(userFound.get()),"waiting for native join SQL"))
            .thenExecute(()->{
                check(h,"native login created owner row in MariaDB",true);
                check(h,"actual survival player invokes sethome",execute(p,"huskhomes:sethome refuge")==1);
            }).thenWaitUntil(()->{
                if(home.get()==null && polling.compareAndSet(false,true)) host.runAsync(()->{
                    try {
                        home.set(host.getDatabase().getHomes(host.getOnlineUser(PLAYER)).stream()
                            .filter(c->c.getName().equals("refuge")).findFirst().orElse(null));
                    } finally {polling.set(false);}
                });
                h.assertTrue(home.get()!=null,"waiting for owned saved home; packets "+messages(p));
            })
            .thenExecute(()->{
                check(h,"exact stored home coordinates match real player",
                    home.get().getX()==origin.getX()+.5&&home.get().getY()==origin.getY()&&home.get().getZ()==origin.getZ()+.5);
                messages(p);
                check(h,"owner runs upstream home listing",execute(p,"huskhomes:homelist")==1);
            }).thenWaitUntil(()->{
                for(var text:messages(p)) if(text.contains("refuge"))listSeen.set(true);
                h.assertTrue(listSeen.get(),"waiting for real native listing packet");
            }).thenExecute(()->{
                check(h,"server emitted owner home in a native Adventure-converted chat packet",true);
                p.player.moveTo(origin.getX()+3.5,origin.getY(),origin.getZ()+.5,0,0);
                check(h,"native player runs original home teleport command",execute(p,"huskhomes:home refuge")==1);
            }).thenWaitUntil(()->h.assertTrue(p.player.getX()==origin.getX()+.5&&p.player.getY()==origin.getY()&&p.player.getZ()==origin.getZ()+.5,"waiting for exact native teleport"))
            .thenExecute(()->check(h,"server-thread teleport reaches exact MariaDB-backed home",true))
            .thenWaitUntil(()->{
                Object packet;
                while((packet=p.channel.readOutbound())!=null) if(packet instanceof ClientboundSoundPacket snd
                    && snd.getSource()==net.minecraft.sounds.SoundSource.PLAYERS) {
                    check(h,"Adventure player-source sound becomes a native PLAYERS packet",true);
                    return;
                }
                h.fail("Waiting for native teleport sound");
            });
        q.thenSucceed();
    }
}
