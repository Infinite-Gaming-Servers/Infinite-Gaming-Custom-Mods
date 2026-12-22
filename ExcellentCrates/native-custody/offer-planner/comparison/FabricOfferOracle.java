package dev.igs.crates.preview;
import java.util.*;
/** Independent cross-check against the pinned Fabric module's actual native catalogue projection. */
public final class FabricOfferOracle {
    private static final String CONFIG="Rewards:\n  Rarities: {alpha: {Name: Alpha, Weight: 5}, beta: {Name: Beta, Weight: 5}}\n";
    private static String crate(){
        var yaml=new StringBuilder("Name: Oracle\nPreview: {Enabled: true, Id: default}\nOpeningLimits: {Amount: 9}\nOpeningCooldown: {Enabled: true, Value: 45}\nCostOptions: {fee: {Enabled: true, Name: One, Entries: {first: {Type: key, Key: normal, Amount: 1}}}}\nRewards:\n  List:\n");
        for(String[] v:List.of(new String[]{"green","beta","emerald","1"},new String[]{"gold","alpha","gold_ingot","2"},new String[]{"gem","alpha","diamond","4"})){
            yaml.append("    ").append(v[0]).append(": {Type: ITEM, Weight: 3, Rarity: ").append(v[1]).append(", ItemsData: {'0': {Provider: vanilla, Data: {DataVersion: 4556, Value: '{count:").append(v[3]).append(",id:\"minecraft:").append(v[2]).append("\"}'}}}}\n");
        }
        return yaml.toString();
    }
    public static void main(String[] args){
        var c=UpstreamCatalogue.parse(CONFIG,Map.of("normal","Name: Key\nVirtual: true\n"),Map.of("gold",crate()),p->{}).crate("gold").orElseThrow();
        var v=ConfiguredOffer.from(c).orElseThrow();
        if(!v.digest().equals("e497c3de5b82e29d128f5f93676954a83ba2165033a1f25d6ad6cd2acfcc2a01")
            ||!v.options().stream().map(ConfiguredOffer.Option::configuredChance).toList().equals(List.of(.25,.25,.5)))throw new AssertionError("Economic terms differ from non-Fabric native result");
        System.out.println("MATCH "+v.digest()+" / "+v.key()+" / "+v.cap()+" / "+v.period());
    }
}
