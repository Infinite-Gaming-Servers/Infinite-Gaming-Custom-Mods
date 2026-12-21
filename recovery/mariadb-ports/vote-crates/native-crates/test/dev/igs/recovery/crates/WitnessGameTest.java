package dev.igs.recovery.crates;

import java.io.ByteArrayInputStream;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;
import java.util.concurrent.FutureTask;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.class_1799;
import net.minecraft.class_1802;
import net.minecraft.class_2487;
import net.minecraft.class_2505;
import net.minecraft.class_2507;
import net.minecraft.class_4516;
import net.minecraft.class_5218;
import net.minecraft.class_6302;
import net.minecraft.class_9279;
import net.minecraft.class_9334;

public final class WitnessGameTest implements FabricGameTest {
    private static final String EPOCH="fixture-epoch-000001";
    private int checks;
    @SuppressWarnings("removal")
    @class_6302(method_35936=FabricGameTest.EMPTY_STRUCTURE,method_35932=100)
    public void actualNativePrimaryWitness(class_4516 test) throws Exception {
        var server=test.method_35943().method_8503();
        var p=test.method_51891();
        UUID owner=p.method_5667(), attempt=UUID.randomUUID();
        var intent=new CanonicalAwardWitness.Intent(owner,attempt,EPOCH,"minecraft:gold_ingot",2,0);
        var read=new CanonicalAwardWitness();
        Path primary=server.method_27050(class_5218.field_24182).resolve(owner+".dat");
        check("disposable fixture starts without a primary",!Files.exists(primary) && ambiguous(read.observe(server,intent)));
        server.method_3760().method_14617();
        check("real blank native save is not an award",Files.isRegularFile(primary) && ambiguous(read.observe(server,intent)));
        p.method_31548().method_5447(0,marked(owner,attempt,2));
        check("unsaved native inventory award is not an observation",ambiguous(read.observe(server,intent)));
        server.method_3760().method_14617();
        var valid=read.observe(server,intent);
        check("native same generation has exact marker and amount",valid.outcome()==CanonicalAwardWitness.Outcome.VERIFIED);
        byte[] canonical=Files.readAllBytes(primary);
        check("attestation digest is of the exact canonical file bytes", HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(canonical)).equals(valid.exactFileSha256()));
        check("wrong amount denied",ambiguous(read.observe(server,new CanonicalAwardWitness.Intent(owner,attempt,EPOCH,"minecraft:gold_ingot",3,0))));
        check("different epoch denied",ambiguous(read.observe(server,new CanonicalAwardWitness.Intent(owner,attempt,"fixture-epoch-000002","minecraft:gold_ingot",2,0))));
        check("wrong expected slot denied",ambiguous(read.observe(server,new CanonicalAwardWitness.Intent(owner,attempt,EPOCH,"minecraft:gold_ingot",2,1))));
        check("other pending receipt denied",ambiguous(read.observe(server,new CanonicalAwardWitness.Intent(owner,UUID.randomUUID(),EPOCH,"minecraft:gold_ingot",2,0))));
        p.method_31548().method_5447(1,marked(owner,attempt,2));
        server.method_3760().method_14617();
        check("two marker copies in one save denied",ambiguous(read.observe(server,intent)));
        p.method_31548().method_5447(1,class_1799.field_8037);
        var task=new FutureTask<>(() -> read.observe(server,intent));
        Thread.ofPlatform().start(task);
        check("off-thread file authorization denied",ambiguous(task.get()));
        // These filesystem disturbances are confined to this test player's disposable directory.
        Path backup=primary.resolveSibling(owner+".dat_old");
        Files.write(backup,canonical);
        Files.delete(primary);
        check("valid .dat_old is never accepted",ambiguous(read.observe(server,intent)));
        Files.createSymbolicLink(primary,backup.getFileName());
        check("symbolic native primary is not an authoritative file",ambiguous(read.observe(server,intent)));
        Files.delete(primary);
        Files.write(primary,new byte[]{1,2,3});
        check("corrupt primary does not fall back to valid old bytes",ambiguous(read.observe(server,intent)));
        var foreign=class_2507.method_10629(new ByteArrayInputStream(canonical),class_2505.method_53899(4194304));
        foreign.method_25927("UUID",UUID.randomUUID());
        class_2507.method_30614(foreign,primary);
        check("wrong embedded player UUID denied",ambiguous(read.observe(server,intent)));
        p.method_31548().method_5447(0,class_1799.field_8037);
        server.method_3760().method_14617();
        check("later authoritative clean generation supersedes matching old snapshot",ambiguous(read.observe(server,intent)));
        check("no EULA acceptance",Files.readString(Path.of("eula.txt")).contains("eula=false"));
        test.method_36036();
    }

    private static class_1799 marked(UUID owner,UUID attempt,int amount) {
        var tag=new class_2487();
        var marker=new class_2487();
        marker.method_10582("attempt",attempt.toString());
        marker.method_10582("owner",owner.toString());
        marker.method_10582("epoch",EPOCH);
        tag.method_10566(CanonicalAwardWitness.MARKER,marker);
        var item=new class_1799(class_1802.field_8695,amount);
        item.method_57379(class_9334.field_49628,class_9279.method_57456(tag));
        return item;
    }
    private static boolean ambiguous(CanonicalAwardWitness.Observation witness) {
        return witness.outcome()==CanonicalAwardWitness.Outcome.AMBIGUOUS && witness.exactFileSha256()==null;
    }
    private void check(String name,boolean ok) {
        if (!ok) throw new AssertionError(name);
        System.out.println("PASS W"+(++checks)+" "+name);
    }
}
