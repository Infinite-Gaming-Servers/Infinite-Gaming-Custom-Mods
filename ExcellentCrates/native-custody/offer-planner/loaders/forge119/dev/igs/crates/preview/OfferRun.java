package dev.igs.crates.preview;
import java.nio.file.Path;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import dev.igs.recovery.OfferMatrix;
public final class OfferRun {
    public static void main(String[] args)throws Exception{
        
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
        OfferMatrix.Reader reader=NativeOfferSource::read;
        OfferMatrix.run(reader,args[0],Path.of(args[1]));
    }
}
