package dev.igs.recovery.fabric;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.class_4516;
import net.minecraft.class_6302;

public final class FabricClaimsGameTest implements FabricGameTest {
    private int count;
    @SuppressWarnings("removal")
    @class_6302(method_35936=FabricGameTest.EMPTY_STRUCTURE,method_35932=100)
    public void nativeContext(class_4516 test) throws Exception {
        var loader=FabricLoader.getInstance();
        var server=test.method_35943().method_8503();
        var game=loader.getModContainer("igs_vote_claims_recovery").orElseThrow();
        var dispatcher=server.method_3734().method_9235();
        check("loader game version exact",loader.getModContainer("minecraft").orElseThrow().getMetadata().getVersion().getFriendlyString().equals("1.21.1"));
        check("pinned Fabric API resolved",loader.getModContainer("fabric-api").orElseThrow().getMetadata().getVersion().getFriendlyString().equals("0.116.18+1.21.1"));
        check("verified native side is server",loader.getEnvironmentType()==net.fabricmc.api.EnvType.SERVER);
        check("exact vote claims mod metadata loaded",game.getMetadata().getVersion().getFriendlyString().equals("0.0.1-dev"));
        check("Fabric registered genuine dedicated entrypoint",loader.getEntrypoints("server",DedicatedServerModInitializer.class)
                  .stream().filter(FabricVoteClaims.class::isInstance).count()==1);
        check("native dispatcher has claimvotekey",dispatcher.getRoot().getChild("claimvotekey")!=null);
        check("native claimvotekey accepts no caller-supplied UUID",dispatcher.getRoot().getChild("claimvotekey").getChildren().isEmpty());
        check("no unqualified paid opening command",dispatcher.getRoot().getChild("crateopen")==null);
        try {
            dispatcher.execute("claimvotekey",server.method_3739());
            throw new AssertionError("Console was treated as a verified player");
        } catch (CommandSyntaxException expected) { check("native console cannot claim as a player",true); }
        server.method_3864(false);
        var mock=test.method_51891();
        check("offline native synthetic player refuses claim",dispatcher.execute("claimvotekey",mock.method_5671())==0);
        check("no lab config silently installed",!Files.exists(loader.getConfigDir().resolve("igs-vote-claims.properties")));
        check("EULA still deliberately false",Files.readString(Path.of("eula.txt")).contains("eula=false"));
        test.method_36036();
    }
    private void check(String name,boolean ok) {
        if (!ok) throw new AssertionError(name);
        System.out.println("PASS F"+(++count)+" "+name);
    }
}
