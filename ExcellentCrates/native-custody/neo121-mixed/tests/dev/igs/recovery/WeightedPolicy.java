package dev.igs.recovery;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.time.*;
import java.util.function.ToDoubleFunction;

/** Bounded two-stage catalog; fixed/permanent opening cap and per-owner DAILY reward expiry. */
final class WeightedPolicy {
    private static final Set<String> ITEMS=Set.of("minecraft:gold_ingot","minecraft:emerald","minecraft:diamond");
    static final Window EMPTY=new Window(0,0);
    record Window(long until,int streak){
        Window{
            if(until< -1||streak<0||streak>100000||until==0&&streak!=0)throw new IllegalArgumentException("Invalid fixed window");
        }
        Window at(long ms){return until>0&&ms>until?EMPTY:this;}
    }
    record Fixed(int amount,int seconds){
        Fixed{
            if(amount<1||amount>99999||seconds==0||seconds< -1||seconds>2592000)throw new IllegalArgumentException("Unsupported opening period");
        }
        Window finish(Window original,long ms){
            // Pinned AbstractOpening: increase first, then isOnCooldown may reset expired streak; if inactive create future timestamp.

            if(seconds== -1){
                if(original.until()>0)throw new IllegalArgumentException("Changed opening period family");
                return new Window(-1,Math.addExact(original.streak(),1));
            }
            if(original.until()== -1)throw new IllegalArgumentException("Changed opening period family");
            if(original.until()==0)return new Window(Math.addExact(ms,seconds*1000L),1);
            if(ms>original.until())return new Window(Math.addExact(ms,seconds*1000L),0);
            return new Window(original.until(),Math.addExact(original.streak(),1));
        }
    }

    record Daily(String zone){
        Daily{
            if(zone==null||!(zone.equals("-")||zone.length()<=64&&ZoneId.getAvailableZoneIds().contains(zone)))
                throw new IllegalArgumentException("Unrecognized configured IANA timezone");
        }
        boolean active(){return !zone.equals("-");}
        long next(long completion){
            if(!active())return 0;
            if(completion<=0)throw new IllegalArgumentException("Invalid recorded daily time");
            var where=ZoneId.of(zone);
            // Exactly the pinned LimitValues -> TimeUtil conversion, not a fixed 24-hour duration.
            var day=Instant.ofEpochMilli(completion).atZone(where).toLocalDate().plusDays(1);
            return LocalDateTime.of(day,LocalTime.MIDNIGHT).atZone(where).toInstant().toEpochMilli();
        }
        boolean held(long due,long time){return active()&&due>0&&time<=due;}
    }
    record Pin(String digest,String tier,String name,String item,int quantity,long chosen,Fixed kind,Window before,Daily daily,long previousDue){
        Pin{
            if(digest==null||!digest.matches("[a-f0-9]{64}")||!token(tier)||!token(name)||!ITEMS.contains(item)
                ||quantity<1||quantity>64||chosen<1||kind==null||before==null||!before.equals(before.at(chosen))
                ||before.streak()>=kind.amount()||kind.seconds()== -1&&before.until()>0||kind.seconds()>0&&before.until()== -1
                ||daily==null||previousDue<0||!daily.active()&&previousDue!=0||daily.held(previousDue,chosen))throw new IllegalArgumentException("Malformed planned weighted pick");
        }
        String wire(){return String.join("|",digest,tier,name,item,""+quantity,""+chosen,""+kind.amount(),""+kind.seconds(),""+before.until(),""+before.streak(),daily.zone(),""+previousDue);}
        static Pin parse(String row){
            var x=row.split("\\|",-1);
            if(x.length!=12)throw new IllegalArgumentException("Malformed stored pin");
            var p=new Pin(x[0],x[1],x[2],x[3],Integer.parseInt(x[4]),Long.parseLong(x[5]),new Fixed(Integer.parseInt(x[6]),Integer.parseInt(x[7])),
                new Window(Long.parseLong(x[8]),Integer.parseInt(x[9])),new Daily(x[10]),Long.parseLong(x[11]));
            if(!p.wire().equals(row))throw new IllegalArgumentException("Noncanonical pin");
            return p;
        }
    }
    record Tier(String name,double weight){}
    record Reward(String tier,String name,String item,int quantity,double weight,Set<String> needs,Set<String> avoids,Daily daily){
        boolean eligible(Set<String> permissions){
            return weight>0&&(needs.isEmpty()||needs.stream().anyMatch(permissions::contains))&&avoids.stream().noneMatch(permissions::contains);
        }
    }
    record Catalog(String digest,Fixed fixed,Map<String,Tier> tiers,List<Reward> rewards){
        Catalog{tiers=Map.copyOf(tiers);rewards=List.copyOf(rewards);}
    }
    @FunctionalInterface interface Draw{double next();}
    static boolean token(String x){return x!=null&&x.matches("[a-z][a-z0-9_-]{0,31}");}
    static Set<String> roles(String s){
        if("-".equals(s))return Set.of();
        if(s==null||s.length()>256)throw new IllegalArgumentException("Bad permission review");
        var all=new TreeSet<String>();
        for(var x:s.split(",",-1))if(!token(x)||!all.add(x))throw new IllegalArgumentException("Bad permission review");
        return Collections.unmodifiableSet(all);
    }
    private static double weight(String x){
        if(!x.matches("(0|[1-9][0-9]{0,5})(\\.[0-9]{1,6})?"))throw new IllegalArgumentException("Unreviewed floating weight");
        return Double.parseDouble(x);
    }
    private static int number(String x){
        if(!x.matches("(0|[1-9][0-9]{0,6})"))throw new IllegalArgumentException("Bad bounded integer");return Integer.parseInt(x);
    }
    static Catalog read(Path p)throws IOException{
        try(var i=Files.newInputStream(p)){return parse(i.readNBytes(32769));}
    }
    static Catalog parse(byte[] b){
        if(b.length<1||b.length>32768)throw new IllegalArgumentException("Unbounded catalog");
        var text=new String(b,StandardCharsets.US_ASCII);
        if(!text.matches("[\\nA-Za-z0-9_.,|:/-]+"))throw new IllegalArgumentException("Unreviewed catalog syntax");
        var lines=text.stripTrailing().split("\\n",-1);
        var f=lines[0].split("\\|",-1);
        
        if(f.length!=4||!f[0].equals("v2"))throw new IllegalArgumentException("Unsupported timing catalog version");
        int duration=switch(f[1]){
            case "FIXED"->number(f[3]);
            case "PERMANENT"->{
                if(!f[3].matches("-[1-9][0-9]{0,6}")||number(f[3].substring(1))>2592000)
                    throw new IllegalArgumentException("Unrecognized negative opening limit");
                yield -1;
            }
            default->throw new IllegalArgumentException("Unsupported crate-level timing mode");
        };
        var fixed=new Fixed(number(f[2]),duration);var tiers=new HashMap<String,Tier>();var rewards=new ArrayList<Reward>();var names=new HashSet<String>();
        for(int i=1;i<lines.length;i++){
            String[] x=lines[i].split("\\|",-1);
            if(x[0].equals("rarity")&&x.length==3&&token(x[1])){
                double w=weight(x[2]);
                if(w<=0||tiers.putIfAbsent(x[1],new Tier(x[1],w))!=null)throw new IllegalArgumentException("Unsafe or duplicate rarity");
            }else if(x[0].equals("reward")&&x.length==11&&token(x[1])&&token(x[2])&&x[3].equals("PLAIN_ITEM")&&ITEMS.contains(x[4])){
                int q=number(x[5]);if(q<1||q>64||!names.add(x[2]))throw new IllegalArgumentException("Unbounded or duplicate reward");
                
                var clock=new Daily(x[10]);
                if(!x[9].equals(clock.active()?"DAILY":"NONE"))throw new IllegalArgumentException("Unsupported reward timing");
                rewards.add(new Reward(x[1],x[2],x[4],q,weight(x[6]),roles(x[7]),roles(x[8]),clock));
            }else throw new IllegalArgumentException("Unsupported content, timing or limit policy");
        }
        if(tiers.isEmpty()||tiers.size()>32||rewards.isEmpty()||rewards.size()>128||rewards.stream().anyMatch(r->!tiers.containsKey(r.tier())))
            throw new IllegalArgumentException("Invalid rarity/reward set");
        return new Catalog(MixedCustodyProof.sha(b),fixed,tiers,rewards);
    }
    
    static Optional<Pin> pick(Catalog c,Set<String> permissions,Window prior,long now,Map<String,Long> reviewedDaily,Draw d) {
        prior=prior.at(now);if(prior.streak()>=c.fixed().amount())return Optional.empty();
        var eligible=c.rewards().stream().filter(x->x.eligible(permissions)&&reviewedDaily.containsKey(x.name())
            &&!x.daily().held(reviewedDaily.get(x.name()),now)).toList();
        var tiers=eligible.stream().map(Reward::tier).distinct().map(c.tiers()::get).toList();
        if(tiers.isEmpty())return Optional.empty();
        // Equal weights are refused here: upstream's stable sort would leave HashMap tie order unspecified across runtimes.
        requireDistinct(tiers,Tier::weight);
        for(var t:tiers)requireDistinct(eligible.stream().filter(x->x.tier().equals(t.name())).toList(),Reward::weight);
        var tier=one(tiers,Tier::weight,d);
        var r=one(eligible.stream().filter(x->x.tier().equals(tier.name())).toList(),Reward::weight,d);
        return Optional.of(new Pin(c.digest(),tier.name(),r.name(),r.item(),r.quantity(),now,c.fixed(),prior,r.daily(),reviewedDaily.get(r.name())));
    }
    private static <T> void requireDistinct(List<T> list,ToDoubleFunction<T> weight){
        if(list.stream().mapToDouble(weight).distinct().count()!=list.size())throw new IllegalArgumentException("Ambiguous equal eligible weight order");
    }
    private static <T> T one(List<T> list,ToDoubleFunction<T> w,Draw d){
        var sorted=new ArrayList<>(list);sorted.sort(Comparator.comparingDouble(w));
        double sum=sorted.stream().mapToDouble(w).sum(), random=d.next();
        if(!Double.isFinite(random)||random<0||random>=1||sum<=0||!Double.isFinite(sum))throw new IllegalArgumentException("Wrong bounded draw");
        double left=random*sum;int i=0;
        for(;i<sorted.size()-1;i++){left-=w.applyAsDouble(sorted.get(i));if(left<=0.0)break;}
        return sorted.get(i);
    }
    private WeightedPolicy(){}
}
