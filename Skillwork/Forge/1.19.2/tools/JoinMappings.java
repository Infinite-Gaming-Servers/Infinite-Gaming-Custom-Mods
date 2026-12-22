// SPDX-License-Identifier: GPL-3.0-only
import java.nio.file.Path;
import net.minecraftforge.srgutils.IMappingFile;

/** Compose the official Mojang-to-obfuscated and obfuscated-to-SRG mapping files locally. */
public final class JoinMappings {
    public static void main(String[] args)throws Exception {
        if(args.length!=3)throw new IllegalArgumentException("official server map, merged Forge map, cache directory");
        var official=IMappingFile.load(Path.of(args[0]).toFile());
        var forge=IMappingFile.load(Path.of(args[1]).toFile());
        var both=official.chain(forge);var dir=Path.of(args[2]);
        both.write(dir.resolve("to-srg.tsrg"),IMappingFile.Format.TSRG2,false);
        both.write(dir.resolve("to-named.tsrg"),IMappingFile.Format.TSRG2,true);
    }
}
