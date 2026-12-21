package dev.igs.recovery.crates;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.class_2487;
import net.minecraft.class_2505;
import net.minecraft.class_2507;
import net.minecraft.class_5218;
import net.minecraft.server.MinecraftServer;

/** Positive evidence from one native player-file generation. Never grants, replays, or finalizes a claim. */
public final class CanonicalAwardWitness {
    private static final int MAX_COMPRESSED=1048576;
    private static final long MAX_DECODED=4194304;
    static final String MARKER="igs_open_attempt";
    public record Intent(UUID owner,UUID attempt,String epoch,String item,int count,int slot) {
        public Intent {
            Objects.requireNonNull(owner);
            Objects.requireNonNull(attempt);
            if(epoch==null || !epoch.matches("[A-Za-z0-9_-]{16,96}")
                || item==null || !item.matches("[a-z0-9_.-]{1,64}:[a-z0-9_./-]{1,128}")
                || count<1 || count>64 || slot<0 || slot>35) throw new IllegalArgumentException("Invalid witness scope");
        }
    }
    public enum Outcome { VERIFIED, AMBIGUOUS }
    public record Observation(Outcome outcome,String exactFileSha256) {
        static Observation absent() { return new Observation(Outcome.AMBIGUOUS,null); }
    }

    public Observation observe(MinecraftServer server,Intent intent) {
        Objects.requireNonNull(server);
        Objects.requireNonNull(intent);
        // Minecraft 1.21.1 Fabric intermediary: executor thread and native player-data world path.
        if (!server.method_18854()) return Observation.absent();
        return inspect(server.method_27050(class_5218.field_24182),intent);
    }

    private Observation inspect(Path directory,Intent wanted) {
        try {
            Path dir=directory.toAbsolutePath().normalize();
            if(!dir.toRealPath().equals(dir)) return Observation.absent();
            Path file=dir.resolve(wanted.owner()+".dat");
            BasicFileAttributes first=Files.readAttributes(file,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);
            if(!first.isRegularFile() || first.fileKey()==null || first.size()<1 || first.size()>MAX_COMPRESSED) {
                return Observation.absent();
            }
            byte[] exact;
            try(var stream=Files.newInputStream(file,StandardOpenOption.READ,LinkOption.NOFOLLOW_LINKS)) {
                exact=stream.readNBytes(MAX_COMPRESSED+1);
            }
            BasicFileAttributes last=Files.readAttributes(file,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);
            if(!last.isRegularFile() || !first.fileKey().equals(last.fileKey()) || first.size()!=last.size()
                    || exact.length!=first.size() || !first.lastModifiedTime().equals(last.lastModifiedTime())) {
                return Observation.absent();
            }
            // NbtIo.readCompressed with Mojang's existing bounded NBT decoder—no fallback to .dat_old.
            class_2487 player=class_2507.method_10629(new ByteArrayInputStream(exact),class_2505.method_53899(MAX_DECODED));
            if(!player.method_25928("UUID") || !wanted.owner().equals(player.method_25926("UUID"))) return Observation.absent();
            var inventory=player.method_10554("Inventory",10);
            if(inventory.size()>41) return Observation.absent();
            var seen=new HashSet<Integer>();
            int hits=0;
            for (int n=0;n<inventory.size();n++) {
                var stack=inventory.method_10602(n);
                if(!stack.method_10573("Slot",1)) return Observation.absent();
                int slot=Byte.toUnsignedInt(stack.method_10571("Slot"));
                if(!seen.add(slot)) return Observation.absent();
                var custom=stack.method_10562("components").method_10562("minecraft:custom_data");
                if(!custom.method_10545(MARKER)) continue;
                var marker=custom.method_10562(MARKER);
                if(!wanted.attempt().toString().equals(marker.method_10558("attempt"))) continue;
                if(++hits>1 || slot!=wanted.slot() || !wanted.epoch().equals(marker.method_10558("epoch"))
                    || !wanted.owner().toString().equals(marker.method_10558("owner"))
                    || !wanted.item().equals(stack.method_10558("id"))
                    || !stack.method_10573("count",3) || stack.method_10550("count")!=wanted.count()) return Observation.absent();
            }
            if(hits!=1) return Observation.absent();
            return new Observation(Outcome.VERIFIED,HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(exact)));
        } catch(IOException | RuntimeException | NoSuchAlgorithmException e) {
            // Missing, unreadable, damaged, stale, or unexpectedly shaped saves are all ambiguous.
            return Observation.absent();
        }
    }
}
