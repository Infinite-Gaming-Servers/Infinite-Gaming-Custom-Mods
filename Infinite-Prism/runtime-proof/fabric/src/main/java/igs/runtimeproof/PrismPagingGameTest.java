package igs.runtimeproof;

import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import io.netty.channel.embedded.EmbeddedChannel;
import java.nio.file.*;
import java.security.MessageDigest;
import java.time.*;
import java.util.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;

public final class PrismPagingGameTest {
    private static final UUID ALICE = UUID.fromString("10101010-abcd-1234-abcd-101010101010");
    private static final UUID BOB = UUID.fromString("20202020-abcd-1234-abcd-202020202020");

    @GameTest(template="fabric-gametest-api-v1:empty", timeoutTicks=1000)
    public void sessionScopedPaging(GameTestHelper helper) throws Exception {
        var server=helper.getLevel().getServer();
        var level=helper.getLevel();
        var pos=helper.absolutePos(new BlockPos(2,2,2));
        var origin=FabricLoader.getInstance().getModContainer("infinite_prism").orElseThrow().getOrigin().getPaths();
        check("one installed Prism loader archive", origin.size()==1 && Files.isRegularFile(origin.getFirst()));
        String actual=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(origin.getFirst())));
        check("new installed paging artifact matches CI SHA", actual.equals(System.getProperty("prism.expectedJarSha256")));
        var dispatcher=server.getCommands().getDispatcher();
        check("native Prism page command registered",dispatcher.getRoot().getChild("prism").getChild("page")!=null);

        var alice=join(server,level,ALICE,"PrismAlice");
        var bob=join(server,level,BOB,"PrismBob");
        check("same exact synthetic players admitted by vanilla PlayerList",
            server.getPlayerList().getPlayer(ALICE)==alice.player() && server.getPlayerList().getPlayer(BOB)==bob.player());
        check("synthetic actor has native lookup-level permission",
            alice.player().createCommandSourceStack().hasPermission(3) && !alice.player().createCommandSourceStack().hasPermission(4));
        alice.player().setPos(pos.getX()+0.5,pos.getY()+0.5,pos.getZ()+0.5);
        bob.player().setPos(pos.getX()+0.5,pos.getY()+0.5,pos.getZ()+0.5);
        String query="prism lookup where p:"+ALICE+" a:break r:5 since:1m";
        var data=server.getWorldPath(LevelResource.ROOT).resolve("infinite-prism/journal");
        Files.createDirectories(data);
        long at=System.currentTimeMillis();
        String world=level.dimension().location().toString();
        var journal=data.resolve(Instant.ofEpochMilli(at).atZone(ZoneOffset.UTC).toLocalDate()+".jsonl");
        var rows=new StringBuilder();
        for(int i=1;i<=156;i++) rows.append(row(at,world,pos,String.format(Locale.ROOT,"PRISMROW%03d",i))).append('\n');
        Files.writeString(journal,rows.toString(),StandardOpenOption.CREATE_NEW);
        check("player query accepted by actual Brigadier dispatcher",execute(dispatcher,alice,query)==1);
        helper.succeedWhen(()->{
            helper.assertTrue(alice.player().saw("Prism page 1/10"),"waiting for real asynchronous lookup");
            try {
                check("exact 150-row retention and truncation notice",alice.player().saw("150 retained") && alice.player().saw("more matches omitted"));
                check("first page returns exactly 15 rows",alice.player().rows().size()==15);
                check("first page ordered newest first",alice.player().rows().getFirst().contains("PRISMROW156") && alice.player().rows().getLast().contains("PRISMROW142"));

                Files.writeString(journal,row(at,world,pos,"PRISMROW_APPEND")+"\n",StandardOpenOption.APPEND);
                alice.player().lines.clear();
                execute(dispatcher,alice,"prism page 2");
                check("native page two replies only to owner",alice.player().saw("Prism page 2/10") && !bob.player().saw("Prism page 2/10"));
                check("page two excludes post-query appended audit",!alice.player().saw("PRISMROW_APPEND"));
                check("page two retains original list ordering",alice.player().rows().size()==15 && alice.player().rows().getFirst().contains("PRISMROW141") && alice.player().rows().getLast().contains("PRISMROW127"));
                check("page zero denied at native argument boundary",!parse(dispatcher,alice,"prism page 0"));
                check("page eleven denied at native argument boundary",!parse(dispatcher,alice,"prism page 11"));

                bob.player().lines.clear();
                execute(dispatcher,bob,"prism page 2");
                check("separate authorized player cannot read Alice snapshot",bob.player().saw("page is unavailable") && bob.player().rows().isEmpty());

                var ops=server.getPlayerList().getOps();
                ops.remove(alice.player().getGameProfile());
                check("actual current op revocation denies the page",!parse(dispatcher,alice,"prism page 2"));
                ops.add(new ServerOpListEntry(alice.player().getGameProfile(),3,false));
                kick(server,alice);
                var replacement=join(server,level,ALICE,"PrismAlice");
                check("rejoin fixture has same UUID and different native player object",replacement.player()!=alice.player() && replacement.player().getUUID().equals(ALICE) && server.getPlayerList().getPlayer(ALICE)==replacement.player());
                replacement.player().lines.clear();
                execute(dispatcher,replacement,"prism page 2");
                check("same UUID new session cannot recover page",replacement.player().saw("page is unavailable") && replacement.player().rows().isEmpty());
                kick(server,replacement);
                kick(server,bob);
                System.out.println("PRISM_PAGING_FIXTURE_DONE 18");
            } catch (Exception broken) {
                throw new AssertionError(broken);
            }
        });
    }

    private static int execute(CommandDispatcher<CommandSourceStack> router, Joined who, String input) throws Exception {
        return router.execute(input,who.player().createCommandSourceStack());
    }
    private static boolean parse(CommandDispatcher<CommandSourceStack> router, Joined who, String input) {
        var parse=router.parse(input,who.player().createCommandSourceStack());
        return !parse.getReader().canRead() && parse.getExceptions().isEmpty() && parse.getContext().getCommand()!=null;
    }
    private static Joined join(MinecraftServer server, ServerLevel level, UUID id, String name) {
        var profile=new GameProfile(id,name);
        var cookie=CommonListenerCookie.createInitial(profile,false);
        var connection=new Connection(PacketFlow.SERVERBOUND);
        var channel=new EmbeddedChannel(connection);
        var player=new ObservedPlayer(server,level,profile,cookie.clientInformation());
        server.getPlayerList().getOps().add(new ServerOpListEntry(profile,3,false));
        server.getPlayerList().placeNewPlayer(connection,player,cookie);
        player.setGameMode(GameType.SURVIVAL);
        return new Joined(player,channel);
    }
    private static void kick(MinecraftServer server,Joined who) {
        server.getPlayerList().remove(who.player());
        who.channel().finishAndReleaseAll();
    }
    private static void check(String name,boolean ok) {
        if(!ok) throw new AssertionError(name);
        System.out.println("PRISM_PAGING_PASS "+name);
    }
    private static String row(long at,String world,BlockPos pos,String marker) {
        var row=new JsonObject();
        row.addProperty("time",at);row.addProperty("player","PrismAlice");row.addProperty("uuid",ALICE.toString());
        row.addProperty("kind","BREAK");row.addProperty("dimension",world);
        row.addProperty("x",pos.getX());row.addProperty("y",pos.getY());row.addProperty("z",pos.getZ());
        row.addProperty("before",marker);row.addProperty("after","air");row.addProperty("claims","fixture");
        return row.toString();
    }
    private record Joined(ObservedPlayer player, EmbeddedChannel channel) {}
    private static final class ObservedPlayer extends ServerPlayer {
        final List<String> lines=new ArrayList<>();
        ObservedPlayer(MinecraftServer server,ServerLevel level,GameProfile profile,ClientInformation info) {super(server,level,profile,info);}
        @Override public void sendSystemMessage(Component line) { if(lines!=null) lines.add(line.getString()); }
        boolean saw(String text){return lines.stream().anyMatch(x->x.contains(text));}
        List<String> rows(){return lines.stream().filter(x->x.contains("PRISMROW")).toList();}
    }
}
