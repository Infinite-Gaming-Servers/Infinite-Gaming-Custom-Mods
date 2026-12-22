import java.io.File;
import java.nio.file.Path;
import net.minecraftforge.srgutils.IMappingFile;

public class BuildOfficialMaps {
    public static void main(String[] args)throws Exception{
        if(args.length!=4)throw new IllegalArgumentException("official ProGuard map, official DC merged map, named-to-runtime, runtime-to-named");
        IMappingFile namedToObf=IMappingFile.load(new File(args[0]));
        IMappingFile obfToSrg=IMappingFile.load(new File(args[1]));
        IMappingFile namedToSrg=namedToObf.chain(obfToSrg);
        namedToSrg.write(Path.of(args[2]),IMappingFile.Format.TSRG2,false);
        namedToSrg.write(Path.of(args[3]),IMappingFile.Format.TSRG2,true);
    }
}
