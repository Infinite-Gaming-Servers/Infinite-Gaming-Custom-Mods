package dev.igs.crates.preview;

import java.util.*;
import java.util.function.BiFunction;

/** Shared release-contract vectors. Each target supplies its real catalogue reader and native lore. */
final class CatalogueOddsContract {
    private CatalogueOddsContract(){}
    record Visible(String id,double probability,String lore){}
    record Input(String id,String tier,String weight){}
    private static void ck(String id,String detail,boolean ok){
        if(!ok)throw new AssertionError(id+" "+detail);
        System.out.println("PASS N "+id+" "+detail);
    }
    static String conf(String... pairs){
        var b=new StringBuilder("Rewards:\n  Rarities:\n");
        for(int i=0;i<pairs.length;i+=2)b.append("    ").append(pairs[i]).append(": {Name: Tier, Weight: ").append(pairs[i+1]).append("}\n");
        return b.toString();
    }
    static String crate(List<Input> rows){
        var b=new StringBuilder("Name: Reward odds\nPreview: {Enabled: true, Id: default}\nRewards:\n  List:\n");
        for(var row:rows){
            b.append("    ").append(row.id()).append(":\n      Type: ITEM\n      Rarity: ").append(row.tier())
                .append("\n      Weight: ").append(row.weight())
                .append("\n      ItemsData:\n        '0': {Provider: vanilla, Data: {DataVersion: 4556, Value: '{id:\"minecraft:gold_ingot\"}'}}\n");
        }
        return b.toString();
    }
    private static Input r(String id,String tier,String amount){return new Input(id,tier,amount);}
    private static Visible at(List<Visible> rows,String id){return rows.stream().filter(x->x.id().equals(id)).findFirst().orElseThrow();}
    private static boolean bits(Visible v,double x){return Double.doubleToLongBits(v.probability())==Double.doubleToLongBits(x);}
    private static boolean displayed(Visible v,String odds){return v.lore().equals("Configured odds: "+odds+"%");}
    private static Map<String,Double> map(List<Visible> values){
        var odds=new TreeMap<String,Double>();for(var v:values)odds.put(v.id(),v.probability());return odds;
    }
    static void run(BiFunction<String,String,List<Visible>> read){
        var inputs=List.of(r("grain","low","1"),r("other","low","781249"),r("main","high","1"));
        var down=read.apply(conf("low","3","high","253"),crate(inputs));
        ck("OC01","first boundary uses the same binary probability and native six-place label as Fabric",
            bits(at(down,"grain"),0x1.01b2b29a4692cp-26)&&displayed(at(down,"grain"),"0.000002"));
        var up=read.apply(conf("low","1","high","9999"),crate(List.of(r("grain","low","3"),r("other","low","19997"),r("main","high","1"))));
        ck("OC02","opposite binary rounding direction stays aligned with the published Fabric label",
            bits(at(up,"grain"),0x1.01b2b29a4692bp-26)&&displayed(at(up,"grain"),"0.000001"));
        var uneven=List.of(r("solo","low","9"),r("left","high","3"),r("right","high","3"));
        var equal=read.apply(conf("low","2","high","2"),crate(uneven));
        ck("OC03","equal tier weights are not tripled by row count",bits(at(equal,"solo"),.5)&&displayed(at(equal,"solo"),"50.000000"));
        ck("OC04","distinct equal-weight siblings keep separate identical quarter shares",bits(at(equal,"left"),.25)&&bits(at(equal,"right"),.25)&&displayed(at(equal,"left"),"25.000000"));
        var reversed=read.apply(conf("high","2","low","2"),crate(List.of(uneven.get(2),uneven.get(1),uneven.get(0))));
        ck("OC05","changing YAML row and tier order preserves keyed bits but keeps the presented row order",map(reversed).equals(map(equal))&&reversed.stream().map(Visible::id).toList().equals(List.of("right","left","solo")));
        var unused=read.apply(conf("low","2","absent","999999","high","2"),crate(uneven));
        ck("OC06","unused high-weight rarity contributes no display denominator",map(unused).equals(map(equal))&&displayed(at(unused,"solo"),"50.000000"));
        var single=read.apply(conf("low","0.000001","absent","1000000"),crate(List.of(r("one","low","0.000001"))));
        ck("OC07","one minimally weighted reward in one used rarity displays 100 percent",bits(single.get(0),1d)&&displayed(single.get(0),"100.000000"));
        var scale=read.apply(conf("high","7.5","low","7.5"),crate(List.of(r("solo","low","0.000007"),r("left","high","1.25"),r("right","high","1.25"))));
        ck("OC08","scaling rarity and within-tier weights independently leaves the view unchanged",map(scale).equals(map(equal)));
        var asym=read.apply(conf("low","1","high","3"),crate(List.of(r("one","low","1"),r("three","high","1"),r("nine","high","3"))));
        ck("OC09","two-stage unequal conditional odds survive real catalogue parsing",bits(at(asym,"three"),.1875)&&bits(at(asym,"nine"),.5625)&&displayed(at(asym,"nine"),"56.250000"));
        var small=new ArrayList<Input>();small.add(r("large","low","1000000"));
        for(int i=0;i<40;i++)small.add(r("dust"+i,"low","0.000001"));
        var ordered=read.apply(conf("low","1"),crate(small));
        Collections.reverse(small);var back=read.apply(conf("low","1"),crate(small));
        ck("OC10","forty small siblings cannot change accumulated weights by preceding or following a large sibling",map(ordered).equals(map(back))&&bits(at(ordered,"large"),1_000_000d/(1_000_000d+0.000040d)));
        ck("OC11","a lower-than-display-precision nonzero share is not removed or rounded in the catalogue",at(ordered,"dust1").probability()>0&&at(ordered,"dust1").probability()<1e-8&&displayed(at(ordered,"dust1"),"0.000000")&&ordered.size()==41);
        var duplicateTier=read.apply(conf("low","3","high","1"),crate(List.of(r("a","low","1"),r("b","high","10"),r("c","low","2"),r("d","low","3"))));
        ck("OC12","non-contiguous rarity rows retain native slot order and a single rarity share",duplicateTier.stream().map(Visible::id).toList().equals(List.of("a","b","c","d"))&&bits(at(duplicateTier,"b"),.25)&&bits(at(duplicateTier,"c"),.25)&&bits(at(duplicateTier,"d"),.375));
    }
}
