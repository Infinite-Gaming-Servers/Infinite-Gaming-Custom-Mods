package dev.igs.crates.preview;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;
/** Uses the same bounded native reader and registry checks as the public browse menu. This method only reads the supplied copy. */
public final class NativeOfferSource {
    private NativeOfferSource(){}
    public static Optional<ConfiguredOffer.Basis> read(Path copiedDirectory,String crateId,net.minecraft.core.HolderLookup.Provider registry)throws IOException{
        if(crateId==null||!crateId.matches("[a-z][a-z0-9_-]{0,31}"))return Optional.empty();
        return UpstreamCatalogue.read(copiedDirectory,registry).crate(crateId).flatMap(ConfiguredOffer::from);
    }
}
