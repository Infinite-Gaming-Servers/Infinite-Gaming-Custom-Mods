package dev.igs.crates.admission;

import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import dev.igs.crates.LaunchGuard;
import dev.igs.crates.policy.ProtectedSaveVerification;
import net.neoforged.fml.loading.VersionInfo;
import org.apache.maven.artifact.versioning.DefaultArtifactVersion;
import org.apache.maven.artifact.versioning.VersionRange;
import static dev.igs.crates.admission.StartGate.Obstacle.*;

public final class NeoAdmissionProof {
    private static void ck(String label,boolean yes){if(!yes)throw new AssertionError(label);System.out.println("PASS G "+label);}
    private static boolean maven(String spec,String a)throws Exception{
        return VersionRange.createFromVersionSpec(spec).containsVersion(new DefaultArtifactVersion(a));
    }
    public static void run(Path testRoot,Path officialArgs)throws Exception{
        var raw=Files.readAllLines(officialArgs);
        java.util.function.Function<String,String> value=key->{for(String line:raw)if(line.startsWith(key+" "))return line.substring(key.length()+1).trim();throw new AssertionError("Official option missing");};
        var actual=new VersionInfo(value.apply("--fml.neoForgeVersion"),value.apply("--fml.fmlVersion"),value.apply("--fml.mcVersion"),value.apply("--fml.neoFormVersion"));
        ck("actual official NeoForge stock launcher declares exact NeoForge 21.1.250, FML 4.0.44, 1.21.1 and NeoForm",actual.equals(new VersionInfo("21.1.250","4.0.44","1.21.1","20240808.144430")));
        ck("actual VersionInfo type and exact canonical target independently qualify Java21-only structural metadata",LaunchGuard.exact(actual,Runtime.version().feature()));
        ck("missing version data and older Java fail independently of declared metadata",!LaunchGuard.exact(null,21)&&!LaunchGuard.exact(actual,17));
        ck("official Maven singleton rejects neighboring Forge releases even before canonical guard",
            maven("[21.1.250]","21.1.250")&&!maven("[21.1.250]","21.1.251-rc1")&&!maven("[4.0.44]","4.0.45-rc1")&&!maven("[1.21.1]","1.21.2-rc1"));
        ck("noncanonical alias accepted by general Maven resolver never qualifies exact runtime guard",
            maven("[21.1.250]","21.1.250-ga")&&!LaunchGuard.exact(new VersionInfo("21.1.250-ga","4.0.44","1.21.1","20240808.144430"),21));
        ck("version pin cannot transfer to guessed Minecraft, another FML or next NeoForm revision",
            !LaunchGuard.exact(new VersionInfo("21.1.250","4.0.44","1.21.2","20240808.144430"),21)
            &&!LaunchGuard.exact(new VersionInfo("21.1.250","4.0.45","1.21.1","20240808.144430"),21)
            &&!LaunchGuard.exact(new VersionInfo("21.1.250","4.0.44","1.21.1","20240808.144431"),21));
        var absent=StartSettings.read(testRoot.resolve("igs-crates.start"));
        var selected=testRoot.resolve("explicit.start");
        var text="schema=1\nopening=on\nmodes=FREE_VIRTUAL,ITEM_COST,ISSUED_KEY\n";
        Files.writeString(selected,text,StandardCharsets.UTF_8);
        var requested=StartSettings.read(selected);
        var derived=NeoStartup.observe(null,null);
        ck("real worldless NeoForge process has no current dedicated actor or canonical stock owner",!derived.currentRegistry()&&!derived.dedicatedOnline()&&!derived.saveDirectory()
            &&!NeoStartup.currentDisplayViewer(null,null));
        ck("missing config holds by default while explicitly requesting all three modes preserves immutable copied settings",
            StartGate.hold(absent,derived).contains(DEFAULT_DISABLED)&&requested.modes().size()==3&&Files.readString(selected).equals(text));
        var syntheticShapeOnly=new StartGate.Observed(true,true,true,true,true);
        var causes=StartGate.hold(requested,syntheticShapeOnly,ProtectedSaveVerification.unavailable());
        ck("even complete structural shape and all explicit modes hold every missing source/external writer and native dependency",causes.containsAll(
            Set.of(SOURCE_PROOF_UNVERIFIED,EXTERNAL_WRITER_LIMITS_UNVERIFIED,NO_PROTECTED_SAVE_PROVIDER,
            NO_AUTHENTICATED_LOGIN_PROVENANCE,NO_FENCED_CANONICAL_STOCK_WRITE_AND_RELOAD,NO_INDEPENDENT_MARIADB_LIVE_AUTHORITY)));
        ck("connection-required stock NeoForge save and non-durable save event are explicit independent blockers",
            causes.containsAll(Set.of(NEOFORGE_STOCK_SAVE_REQUIRES_CONNECTION,NEOFORGE_SAVING_EVENT_NOT_DURABLE)));
        var w=Files.createDirectory(testRoot.resolve("view-world"));var d=Files.createDirectory(w.resolve("playerdata"));
        ck("canonical metadata check recognizes only same-world stock playerdata directory without reading stock player bytes",
            NeoStartup.directory(w,d)&&!NeoStartup.directory(w,w));
        Files.delete(d);Files.createSymbolicLink(d,testRoot);
        ck("wrong stock folder/symlink cannot be mistaken for verified canonical protection",!NeoStartup.directory(w,d));
        var safe=ProtectedSaveVerification.unavailable().toString();
        ck("closed diagnostic vocabulary never discloses temporary config path or invented credentials; route remains hard disabled",
            safe.equals("{SOURCE=MISSING, NATIVE_SAVE=MISSING, PAIRED_AUTHORITY=MISSING, SESSION=MISSING, WRITERS=MISSING, ROUTE=HARD_DISABLED}")
            &&!safe.contains(testRoot.toString()));
    }
}
