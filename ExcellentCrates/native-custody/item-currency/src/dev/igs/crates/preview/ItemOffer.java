package dev.igs.crates.preview;

import java.io.*;
import java.nio.file.Path;
import java.security.*;
import java.util.*;
import java.util.function.DoubleSupplier;
import dev.igs.crates.policy.RewardBuckets;


/** Typed, held-only item-currency offer using native validated rewards. Not a payment. */
public final class ItemOffer {
    public record ItemPrice(String currency,String material,int amount){}
    public record Option(String id,String rarity,double rarityWeight,double weight,String item,int quantity,double configuredChance){}
    public static final class QuoteBasis {
        private final Map<String,Option> index;
        private final Map<String,RewardBuckets<Option>> rewards;
        private final RewardBuckets<String> tiers;
        private final ItemPrice price;
        private final String crate,key,digest; private final int cap,period; private final List<Option> options;
        private QuoteBasis(String crate,String key,int cap,int period,List<Option> options,String digest,ItemPrice price){
            this.price=price;
            this.crate=crate;this.key=key;this.cap=cap;this.period=period;this.options=List.copyOf(options);this.digest=digest;
            var lookup=new HashMap<String,Option>();var groups=new TreeMap<String,List<Option>>();var weights=new HashMap<String,Double>();
            for(var o:options){lookup.put(o.id(),o);weights.put(o.rarity(),o.rarityWeight());groups.computeIfAbsent(o.rarity(),k->new ArrayList<>()).add(o);}
            index=Map.copyOf(lookup);tiers=new RewardBuckets<>(groups.keySet(),k->k,weights::get);
            var tables=new HashMap<String,RewardBuckets<Option>>();groups.forEach((k,v)->tables.put(k,new RewardBuckets<>(v,Option::id,Option::weight)));
            rewards=Map.copyOf(tables);
        }
        public Optional<ItemPrice> itemPrice(){return Optional.ofNullable(price);}
        public String crate(){return crate;} public String key(){return key;} public int cap(){return cap;}
        /** Looking at a slot cannot roll or persist an outcome. */
        public Optional<Option> describe(String id){return Optional.ofNullable(index.get(id));}
        /** For trusted server-side planning after authority checks; never wired to a menu click. */
        ServerRoll roll(DoubleSupplier draws){
            var tier=tiers.select(draws.getAsDouble());return new ServerRoll(this,rewards.get(tier).select(draws.getAsDouble()));
        }
        public int period(){return period;} public List<Option> options(){return options;} public String digest(){return digest;}
    }
    public static final class ServerRoll {
        private final QuoteBasis basis;private final Option selected;
        private ServerRoll(QuoteBasis b,Option s){basis=b;selected=s;}
        public QuoteBasis basis(){return basis;} public Option selected(){return selected;}
    }
    private ItemOffer(){}
    static Optional<QuoteBasis> from(UpstreamCatalogue.Crate c,ItemPrice fee){
        if(fee==null||!c.prices().isEmpty()||c.cooldownSeconds()<1||c.cooldownSeconds()>2_592_000||c.openingLimit()<1||c.openingLimit()>99_999||c.milestones().visible()||c.odds().size()>128)return Optional.empty();
        var options=new ArrayList<Option>();
        for(var row:c.odds()){
            var r=row.reward(); if(!r.originalQuoteShape()||r.contents().size()!=1||!r.contents().get(0).equals(r.preview()))return Optional.empty();var v=r.contents().get(0);
            if(!Set.of("minecraft:gold_ingot","minecraft:emerald","minecraft:diamond").contains(v.item())) return Optional.empty();
            options.add(new Option(r.id(),r.tier(),c.rarityWeights().get(r.tier()),r.weight(),v.item(),v.count(),row.chance()));
        }
        if(options.stream().map(Option::rarity).distinct().count()>32)return Optional.empty();
        options.sort(Comparator.comparing(Option::id));
        // Canonical typed terms, not concatenated YAML or a security/authority token.
        // Display names, YAML order, and unused rarities do not alter the economics.
        try {
            var b=new ByteArrayOutputStream();
            try(var d=new DataOutputStream(b)){
                d.writeUTF("igs:excellentcrates:nightcore-item-currency:fixed-offer:v1");
                d.writeUTF(c.id());
                d.writeUTF(fee.currency());d.writeUTF(fee.material());d.writeInt(fee.amount());
                d.writeInt(c.openingLimit());d.writeInt(c.cooldownSeconds());
                d.writeInt(options.size());
                for(var o:options){
                    d.writeUTF(o.id());d.writeUTF(o.rarity());d.writeDouble(o.rarityWeight());d.writeDouble(o.weight());
                    d.writeUTF(o.item());d.writeInt(o.quantity());
                }
            }
            String digest=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b.toByteArray()));
            return Optional.of(new QuoteBasis(c.id(),"",c.openingLimit(),c.cooldownSeconds(),options,digest,fee));
        } catch(IOException|NoSuchAlgorithmException impossible){throw new IllegalStateException(impossible);}
    }
}
