package dev.igs.crates.policy;

import java.util.*;
import java.util.function.*;

/** A reviewed, positive-weight table. No RNG, DB, or game-server dependencies.
 * Equal positive weights have equal width. The upstream HashMap's incidental
 * iteration order isn't portable: canonical identifiers break equal-weight ties.
 */
public final class RewardBuckets<T> {
    private record Entry<T>(String key, double weight, T value){}
    private final List<Entry<T>> sorted;
    private final Map<String,Double> shares;

    public RewardBuckets(Collection<T> choices, Function<T,String> key, ToDoubleFunction<T> weight) {
        if(choices.isEmpty() || choices.size()>216) throw new IllegalArgumentException("Unsupported table size");
        var seen=new HashSet<String>(); var entries=new ArrayList<Entry<T>>();
        for(T v:choices) {
            String id=key.apply(v); double w=weight.applyAsDouble(v);
            if(id==null || !id.matches("[a-z0-9][a-z0-9_-]{0,31}") || !seen.add(id) ||
                    !(w>0) || !Double.isFinite(w)) throw new IllegalArgumentException("Invalid reward bucket");
            entries.add(new Entry<>(id,w,v));
        }
        entries.sort(Comparator.<Entry<T>>comparingDouble(Entry::weight).thenComparing(Entry::key));
        sorted=List.copyOf(entries);
        total=sorted.stream().mapToDouble(Entry::weight).sum();
        if(!Double.isFinite(total)) throw new IllegalArgumentException("Unbounded odds");
        var relative=new HashMap<String,Double>(); for(var e:sorted) {
            double share=e.weight()/total;
            if(!(share>0)) throw new IllegalArgumentException("Unrepresentable odds");
            relative.put(e.key(),share);
        }
        shares=Map.copyOf(relative);
    }
    private final double total;
    public double share(String id) {
        var r=shares.get(id); if(r==null) throw new IllegalArgumentException("Unknown bucket");
        return r;
    }
    public T select(double draw) {
        if(draw<0 || draw>=1 || !Double.isFinite(draw)) throw new IllegalArgumentException("Invalid draw");
        double left=draw*total;
        for(int i=0;i<sorted.size()-1;i++) {var e=sorted.get(i);left-=e.weight();if(left<=0)return e.value();}
        return sorted.get(sorted.size()-1).value();
    }
    public static <T> List<Double> configured(List<T> rows, Function<T,String> id, Function<T,String> tier,
            ToDoubleFunction<T> weight, Map<String,Double> rarities) {
        if(rows.size()>216) throw new IllegalArgumentException("Unsupported display size");
        var grouped=new LinkedHashMap<String,List<T>>();
        var names=new HashSet<String>(); for(T row:rows) {
            if(!names.add(id.apply(row)))throw new IllegalArgumentException("Duplicate reward ID");
            grouped.computeIfAbsent(tier.apply(row),ignored->new ArrayList<>()).add(row);
        }
        var tiers=new RewardBuckets<>(grouped.keySet(),Function.identity(),k->rarities.getOrDefault(k,Double.NaN));
        var groups=new HashMap<String,RewardBuckets<T>>();
        grouped.forEach((k,v)->groups.put(k,new RewardBuckets<>(v,id,weight)));
        return rows.stream().map(row->{var k=tier.apply(row);return tiers.share(k)*groups.get(k).share(id.apply(row));}).toList();
    }
}
