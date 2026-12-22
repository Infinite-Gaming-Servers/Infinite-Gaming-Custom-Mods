package dev.igs.crates.preview;
import java.util.*;
import java.nio.file.Path;
import java.io.IOException;
public final class ItemCurrencySource {
    private ItemCurrencySource(){}
    public static Optional<ItemOffer.QuoteBasis> read(Path staged,String crate,net.minecraft.core.HolderLookup.Provider registry)throws IOException{
        return CurrencyCatalogue.read(staged,crate,p->p.nativeStack(Objects.requireNonNull(registry)),(config,id,body)->UpstreamCatalogue.parse(config,Map.of(),Map.of(id,body),registry).crate(id).orElseThrow());
    }
}
