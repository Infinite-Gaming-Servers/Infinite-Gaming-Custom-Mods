package dev.igs.crates.policy;

import java.util.*;
import java.util.function.*;

/** Base configured odds for read-only display; there is no random draw in the server module. */
public final class ConfiguredWeights {
    private ConfiguredWeights(){}
    public static <T,K> List<K> distinctRarities(List<T> rows,Function<T,K> rarity){
        return rows.stream().map(rarity).distinct().toList();
    }
    public static <T,K> List<Double> baseOdds(List<T> rows,Function<T,K> rarity,ToDoubleFunction<T> weight,Map<K,Double> rarityWeights){
        if(rows.isEmpty()||rows.size()>216)throw new IllegalArgumentException("Unsupported configured odds size");
        var used=new LinkedHashMap<K,Double>();var group=new HashMap<K,Double>();
        for(var k:distinctRarities(rows,rarity)){
            var w=rarityWeights.get(k);if(w==null||!Double.isFinite(w)||w<=0)throw new IllegalArgumentException("Missing positive rarity weight");
            used.put(k,w);
        }
        for(var item:rows){
            double w=weight.applyAsDouble(item);
            if(!Double.isFinite(w)||w<=0)throw new IllegalArgumentException("Missing positive configured reward weight");
            group.merge(rarity.apply(item),w,Double::sum);
        }
        double all=used.values().stream().mapToDouble(Double::doubleValue).sum();
        if(!Double.isFinite(all)||group.values().stream().anyMatch(x->!Double.isFinite(x)))throw new IllegalArgumentException("Unbounded odds");
        return rows.stream().map(item->{
            var k=rarity.apply(item);
            return used.get(k)/all*weight.applyAsDouble(item)/group.get(k);
        }).toList();
    }
}
