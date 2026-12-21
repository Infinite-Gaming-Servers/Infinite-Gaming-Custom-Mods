package igs.runtimeproof;

import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.nio.file.*;
import java.security.MessageDigest;
import java.time.*;
import java.util.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class PrismWandGameTest {
    @GameTest(template="fabric-gametest-api-v1:empty", timeoutTicks=1000)
    public void rightClickWand(GameTestHelper h) throws Exception {
        var level=h.getLevel();
        var server=level.getServer();
        var at=h.absolutePos(new BlockPos(2,2,2));
        var up=at.above();
        var away=at.offset(20_000,0,20_000);
        var origin=FabricLoader.getInstance().getModContainer("infinite_prism").orElseThrow().getOrigin().getPaths();
        check("single loaded production archive",origin.size()==1&&Files.isRegularFile(origin.getFirst()));
        var hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(origin.getFirst())));
        check("loaded wand artifact digest equals pinned CI bytes",hash.equals(System.getProperty("prism.expectedJarSha256")));

        var profile=new GameProfile(UUID.fromString("10101010-abcd-1234-abcd-101010101011"),"PrismWandFixture");
        var cookie=CommonListenerCookie.createInitial(profile,false);
        var connection=new Connection(PacketFlow.SERVERBOUND);
        var channel=new EmbeddedChannel(connection);
        var player=new Observer(server,level,profile,cookie.clientInformation());
        server.getPlayerList().getOps().add(new ServerOpListEntry(profile,3,false));
        server.getPlayerList().placeNewPlayer(connection,player,cookie);
        player.setGameMode(GameType.SURVIVAL);
        player.setPos(at.getX()+0.5,at.getY(),at.getZ()+1.5);
        check("real admitted synthetic player",server.getPlayerList().getPlayer(profile.getId())==player);
        check("fixture player has lookup privilege",player.createCommandSourceStack().hasPermission(3));
        level.setBlockAndUpdate(at,Blocks.NOTE_BLOCK.defaultBlockState());
        var before=level.getBlockState(at);
        var stick=new ItemStack(Items.STICK);
        use(level,player,stick,InteractionHand.MAIN_HAND,at);
        check("default-off stick uses note block normally",note(level,at)==before.getValue(NoteBlock.NOTE)+1);
        int offBefore=note(level,at);
        var offBaseline=use(level,player,stick,InteractionHand.OFF_HAND,at);
        int offDelta=note(level,at)-offBefore;
        var state=level.getBlockState(at);

        var path=server.getWorldPath(LevelResource.ROOT).resolve("infinite-prism/journal");
        Files.createDirectories(path);
        long t=System.currentTimeMillis();
        var journal=path.resolve(Instant.ofEpochMilli(t).atZone(ZoneOffset.UTC).toLocalDate()+".jsonl");
        Files.writeString(journal,row(t,level,at,"WAND_CLICKED_ROW")+"\n"+row(t,level,up,"WAND_ADJACENT_ROW")+"\n"
            +row(t,level,at.east(),"WAND_OTHER_ROW")+"\n",StandardOpenOption.CREATE_NEW);
        player.lines.clear();
        check("actual command arms clicked mode",cmd(server,player,"prism wand clicked") && player.saw("clicked block"));
        var namedClick=use(level,player,stick,InteractionHand.MAIN_HAND,at);
        check("native useItemOn consumes opted-in stick without modifying block",namedClick==InteractionResult.CONSUME && level.getBlockState(at)==state);
        check("clicked inspection does not spend stick",stick.getCount()==1);

        h.startSequence()
            .thenWaitUntil(()->h.assertTrue(player.saw("recent matching changes"),"waiting for clicked result"))
            .thenExecute(()->{
                check("clicked mode returns exact clicked row",player.saw("WAND_CLICKED_ROW"));
                check("clicked mode excludes adjacent and other rows",!player.saw("WAND_ADJACENT_ROW")&&!player.saw("WAND_OTHER_ROW"));
                player.lines.clear();
                check("actual command arms adjacent mode",cmd(server,player,"prism wand adjacent") && player.saw("beyond the clicked face"));
                var result=use(level,player,stick,InteractionHand.MAIN_HAND,at);
                check("adjacent mode leaves clicked and adjacent states untouched",result==InteractionResult.CONSUME &&
                    level.getBlockState(at)==state && level.getBlockState(up).isAir());
            })
            .thenWaitUntil(()->h.assertTrue(player.saw("recent matching changes"),"waiting for adjacent result"))
            .thenExecute(()->{
                check("adjacent mode returns exact face-adjacent row",player.saw("WAND_ADJACENT_ROW"));
                check("adjacent mode excludes clicked and other rows",!player.saw("WAND_CLICKED_ROW")&&!player.saw("WAND_OTHER_ROW"));
                player.lines.clear();
                check("far fixture begins unloaded",!level.hasChunkAt(away));
                var tooFar=use(level,player,stick,InteractionHand.MAIN_HAND,away);
                check("out-of-range unloaded attempt is read-only refused",tooFar==InteractionResult.CONSUME && player.saw("in-range loaded block") && !level.hasChunkAt(away));
                int n=note(level,at);
                use(level,player,new ItemStack(Items.BLAZE_ROD),InteractionHand.MAIN_HAND,at);
                check("different item still uses block while armed",note(level,at)==n+1);
                n=note(level,at);
                var offArmed=use(level,player,stick,InteractionHand.OFF_HAND,at);
                check("off-hand behavior matches unarmed vanilla baseline",offArmed==offBaseline && note(level,at)-n==offDelta);
                player.lines.clear();
                check("off command clears opt-in",cmd(server,player,"prism wand off") && player.saw("wand off"));
                n=note(level,at);
                use(level,player,stick,InteractionHand.MAIN_HAND,at);
                check("ordinary block use restored after off",note(level,at)==n+1);
                check("fixture can arm again",cmd(server,player,"prism wand clicked"));
                server.getPlayerList().getOps().remove(profile);
                n=note(level,at);
                player.lines.clear();
                var refused=use(level,player,stick,InteractionHand.MAIN_HAND,at);
                check("native permission revocation refuses pending wand intent without edit",refused==InteractionResult.CONSUME &&
                    player.saw("no longer active") && note(level,at)==n);
                use(level,player,stick,InteractionHand.MAIN_HAND,at);
                check("revoked wand stays off on following ordinary click",note(level,at)==n+1);
                server.getPlayerList().remove(player);
                channel.finishAndReleaseAll();
                System.out.println("PRISM_WAND_FIXTURE_DONE 23");
            }).thenSucceed();
    }

    private static boolean cmd(MinecraftServer server,Observer player,String command) {
        try { return server.getCommands().getDispatcher().execute(command,player.createCommandSourceStack())==1; }
        catch(Exception e) { throw new AssertionError(e); }
    }
    private static InteractionResult use(ServerLevel level,Observer player,ItemStack stack,InteractionHand hand,BlockPos pos) {
        player.setItemInHand(hand,stack);
        return player.gameMode.useItemOn(player,level,stack,hand,
            new BlockHitResult(Vec3.atCenterOf(pos).add(0,0.5,0),Direction.UP,pos,false));
    }
    private static int note(ServerLevel level,BlockPos at){return level.getBlockState(at).getValue(NoteBlock.NOTE);}
    private static void check(String n,boolean ok) {
        if(!ok) throw new AssertionError(n);
        System.out.println("PRISM_WAND_PASS "+n);
    }
    private static String row(long t,ServerLevel level,BlockPos p,String marker) {
        var r=new JsonObject(); r.addProperty("time",t);r.addProperty("player","fixture");
        r.addProperty("uuid","10101010-abcd-1234-abcd-101010101012");r.addProperty("kind","BREAK");
        r.addProperty("dimension",level.dimension().location().toString());
        r.addProperty("x",p.getX());r.addProperty("y",p.getY());r.addProperty("z",p.getZ());
        r.addProperty("before",marker);r.addProperty("after","air");r.addProperty("claims","fixture");
        return r.toString();
    }
    private static final class Observer extends ServerPlayer {
        final List<String> lines=new ArrayList<>();
        Observer(MinecraftServer server,ServerLevel level,GameProfile profile,ClientInformation info){super(server,level,profile,info);}
        @Override public void sendSystemMessage(Component line) { if(lines!=null) lines.add(line.getString()); }
        boolean saw(String text){return lines.stream().anyMatch(x->x.contains(text));}
    }
}
