package dev.igs.crates.preview;
import java.util.*;
/** Exercises the real Fabric catalogue projection; no native UI, world or player is created here. */
public final class FabricOddsComparison {
    public static void main(String[] args){
        CatalogueOddsContract.run((settings,source)->{
            var row=UpstreamCatalogue.parse(settings,Map.of(),Map.of("sample",source),p->{}).crate("sample").orElseThrow();
            return row.odds().stream().map(o->new CatalogueOddsContract.Visible(o.reward().id(),o.chance(),
                    "Configured odds: "+String.format(Locale.ROOT,"%.6f%%",100*o.chance()))).toList();
        });
    }
}
