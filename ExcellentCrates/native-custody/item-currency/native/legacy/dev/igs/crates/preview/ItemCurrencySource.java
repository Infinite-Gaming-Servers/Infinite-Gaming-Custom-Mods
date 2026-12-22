package dev.igs.crates.preview;
import java.util.*;
import java.nio.file.Path;
import java.io.IOException;
public final class ItemCurrencySource {
    private ItemCurrencySource(){}
    public static Optional<ItemOffer.QuoteBasis> read(Path staged,String crate)throws IOException{
        return CurrencyCatalogue.read(staged,crate,p->p.nativeStack(),(config,id,body)->UpstreamCatalogue.parse(config,Map.of(),Map.of(id,body)).crate(id).orElseThrow());
    }
}
