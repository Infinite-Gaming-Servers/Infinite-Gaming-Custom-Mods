package dev.igs.crates.admission;

import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import dev.igs.crates.LaunchGuard;
import dev.igs.crates.policy.ProtectedSaveVerification;
import net.minecraftforge.fml.loading.VersionInfo;
import org.apache.maven.artifact.versioning.DefaultArtifactVersion;
import org.apache.maven.artifact.versioning.VersionRange;
import static dev.igs.crates.admission.StartGate.Obstacle.*;

public final class ForgeAdmissionProof {
    private static void ck(String label,boolean yes){if(!yes)throw new AssertionError(label);System.out.println("PASS G "+label);}
    private static boolean maven(String spec,String a)throws Exception{
        return VersionRange.createFromVersionSpec(spec).containsVersion(new DefaultArtifactVersion(a));
    }
    public static void run(Path testRoot,Path officialArgs)throws Exception{
        var raw=Files.readAllLines(officialArgs);
        java.util.function.Function<String,String> value=key->{for(String line:raw)if(line.startsWith(key+" "))return line.substring(key.length()+1).trim();throw new AssertionError("Official option missing");};
        var actual=new VersionInfo(value.apply("--fml.forgeVersion"),value.apply("--fml.mcVersion"),
             value.apply("--fml.mcpVersion"),value.apply("--fml.forgeGroup"));
        ck("actual official stock launcher declares Forge 47.4.23, Minecraft 1.20.1, MCP and Forge group",
            actual.equals(new VersionInfo("47.4.23","1.20.1","20230612.114412","net.minecraftforge")));
        ck("actual VersionInfo type and structural metadata qualify exact dedicated Java17 target",
            LaunchGuard.exact(actual,Runtime.version().feature()));
        ck("missing runtime evidence and different Java refuse independently of mod metadata",!LaunchGuard.exact(null,17)&&!LaunchGuard.exact(actual,21));
        ck("official Maven singleton rejects neighboring Forge and Minecraft prereleases even before canonical guard",
            maven("[47.4.23]","47.4.23")&&!maven("[47.4.23]","47.4.24-rc1")&&!maven("[1.20.1]","1.20.2-rc1"));
        ck("noncanonical alias accepted by general Maven resolver never qualifies exact native guard",
            maven("[47.4.23]","47.4.23-ga")&&!LaunchGuard.exact(new VersionInfo("47.4.23-ga","1.20.1","20230612.114412","net.minecraftforge"),17));
        ck("source cannot transfer to guessed Minecraft, a different Forge group or wrong MCP build",
            !LaunchGuard.exact(new VersionInfo("47.4.23","1.20.2","20230612.114412","net.minecraftforge"),17)
            &&!LaunchGuard.exact(new VersionInfo("47.4.23","1.20.1","20230612.114412","example.other"),17)
            &&!LaunchGuard.exact(new VersionInfo("47.4.23","1.20.1","20230612.114413","net.minecraftforge"),17));
        boolean legacyDenied=false;
        try{LaunchGuard.require(actual,17,true);}catch(IllegalStateException blocked){legacyDenied=true;}
        ck("known obsolete preview presence triggers the same sole-owner constructor guard",legacyDenied);
        var absent=StartSettings.read(testRoot.resolve("igs-crates.start"));
        var selected=testRoot.resolve("explicit.start");
        var text="schema=1\nopening=on\nmodes=FREE_VIRTUAL,ITEM_COST,ISSUED_KEY\n";
        Files.writeString(selected,text,StandardCharsets.UTF_8);
        var requested=StartSettings.read(selected);
        var derived=ForgeStartup.observe(null,null);
        ck("real worldless Forge process has no current dedicated actor or canonical stock owner",!derived.currentRegistry()&&!derived.dedicatedOnline()&&!derived.saveDirectory()
            &&!ForgeStartup.currentDisplayViewer(null,null));
        ck("missing config holds by default while explicitly requesting all three modes preserves immutable copied settings",
            StartGate.hold(absent,derived).contains(DEFAULT_DISABLED)&&requested.modes().size()==3&&Files.readString(selected).equals(text));
        var syntheticShapeOnly=new StartGate.Observed(true,true,true,true,true);
        var causes=StartGate.hold(requested,syntheticShapeOnly,ProtectedSaveVerification.unavailable());
        ck("even complete structural shape and all explicit modes hold every missing source/external writer and native dependency",causes.containsAll(
            Set.of(SOURCE_PROOF_UNVERIFIED,EXTERNAL_WRITER_LIMITS_UNVERIFIED,NO_PROTECTED_SAVE_PROVIDER,
            NO_AUTHENTICATED_LOGIN_PROVENANCE,NO_FENCED_CANONICAL_STOCK_WRITE_AND_RELOAD,NO_INDEPENDENT_MARIADB_LIVE_AUTHORITY)));
        ck("connection-required stock save, non-durable save event and backup without stock reload authority are explicit Forge blockers",
            causes.containsAll(Set.of(FORGE_STOCK_SAVE_REQUIRES_CONNECTION,FORGE_SAVING_EVENT_NOT_DURABLE,FORGE_BACKUP_NOT_STOCK_RELOAD_AUTHORITY)));
        var w=Files.createDirectory(testRoot.resolve("view-world"));var d=Files.createDirectory(w.resolve("playerdata"));
        ck("canonical metadata check recognizes only same-world stock playerdata directory without reading stock player bytes",
            ForgeStartup.directory(w,d)&&!ForgeStartup.directory(w,w));
        Files.delete(d);Files.createSymbolicLink(d,testRoot);
        ck("wrong stock folder/symlink cannot be mistaken for verified canonical protection",!ForgeStartup.directory(w,d));
        var safe=ProtectedSaveVerification.unavailable().toString();
        ck("closed diagnostic vocabulary never discloses temporary config path or invented credentials; route remains hard disabled",
            safe.equals("{SOURCE=MISSING, NATIVE_SAVE=MISSING, PAIRED_AUTHORITY=MISSING, SESSION=MISSING, WRITERS=MISSING, ROUTE=HARD_DISABLED}")
            &&!safe.contains(testRoot.toString()));
    }
}
