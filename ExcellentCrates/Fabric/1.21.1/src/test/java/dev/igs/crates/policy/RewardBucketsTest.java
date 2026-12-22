package dev.igs.crates.policy;
import java.util.*;
public final class RewardBucketsTest {
    private record Row(String id,String tier,double weight) {}
    private static void check(String name,boolean ok) { if(!ok) throw new AssertionError(name); System.out.println("PASS "+name); }
    private static boolean refused(Runnable work) {try {work.run(); return false;} catch(IllegalArgumentException good){return true;} }
    public static void main(String[] unused) {
        var a=new Row("first","rare",2);var b=new Row("second","rare",2);var c=new Row("third","common",5);
        var table=new RewardBuckets<>(List.of(b,a),Row::id,Row::weight);
        check("equal shares",table.share("first")==.5 && table.share("second")==.5);
        check("zero endpoint",table.select(0).equals(a));
        check("inclusive boundary",table.select(.5).equals(a));
        check("next representable draw",table.select(Math.nextUp(.5)).equals(b));
        check("greatest allowed draw",table.select(Math.nextDown(1.0)).equals(b));
        var weights=Map.of("common",1.0,"rare",1.0);
        check("rarity counted once",RewardBuckets.configured(List.of(a,b,c),Row::id,Row::tier,Row::weight,weights).equals(List.of(.25,.25,.5)));
        check("odds stay with reward identity on reorder",RewardBuckets.configured(List.of(c,b,a),Row::id,Row::tier,Row::weight,weights).equals(List.of(.5,.25,.25)));
        check("missing rarity refused",refused(()->RewardBuckets.configured(List.of(c,b),Row::id,Row::tier,Row::weight,Map.of("rare",1.0))));
        check("duplicate reward ID refused",refused(()->new RewardBuckets<>(List.of(a,a),Row::id,Row::weight)));
        check("nonfinite weight refused",refused(()->new RewardBuckets<>(List.of(a),Row::id,v->Double.NaN)));
        check("nonpositive weight refused",refused(()->new RewardBuckets<>(List.of(a),Row::id,v->0)));
        check("invalid draw refused",refused(()->table.select(1.0)) && refused(()->table.select(-.01)) && refused(()->table.select(Double.NaN)));
        check("empty table refused",refused(()->new RewardBuckets<Row>(List.of(),Row::id,Row::weight)));
        check("out of range table refused",refused(()->new RewardBuckets<>(Collections.nCopies(217,b),Row::id,Row::weight)));
    }
}
