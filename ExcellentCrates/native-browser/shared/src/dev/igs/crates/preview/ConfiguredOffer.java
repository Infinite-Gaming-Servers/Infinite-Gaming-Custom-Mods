package dev.igs.crates.preview;

import java.io.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

/** Native read-only economics for the fixed-window, one-virtual-key planner. Not admission or a key. */
public final class ConfiguredOffer {
    public record Option(String id,String rarity,double rarityWeight,double weight,String item,int quantity,double configuredChance){}
    public static final class Basis {
        private final String crate,key,digest;
        private final int cap,period;
        private final List<Option> options;
        private Basis(String crate,String key,int cap,int period,List<Option> options,String digest){
            this.crate=crate;this.key=key;this.cap=cap;this.period=period;this.options=List.copyOf(options);this.digest=digest;
        }
        public String crate(){return crate;} public String key(){return key;}
        public int cap(){return cap;} public int period(){return period;}
        public List<Option> options(){return options;} public String digest(){return digest;}
    }
    private static final Set<String> ITEMS=Set.of("minecraft:gold_ingot","minecraft:diamond","minecraft:emerald");
    private ConfiguredOffer(){}
    static Optional<Basis> from(UpstreamCatalogue.Crate c){
        if(c.prices().size()!=1||c.prices().get(0).entries().size()!=1||c.milestones().visible()
           ||c.openingLimit()<1||c.openingLimit()>99_999||c.cooldownSeconds()<1||c.cooldownSeconds()>2_592_000
           ||c.odds().isEmpty()||c.odds().size()>128)return Optional.empty();
        var gate=c.prices().get(0).entries().get(0);
        if(gate.key().physical()||gate.amount()!=1)return Optional.empty();
        var options=new ArrayList<Option>();
        for(var row:c.odds()){
            var r=row.reward();
            // Do not lower a legitimate multi-item/alternate-display GUI projection into a different payable quote.
            if(!r.originalQuoteShape()||r.contents().size()!=1||!r.contents().get(0).equals(r.preview()))return Optional.empty();
            var stack=r.contents().get(0);
            if(!ITEMS.contains(stack.item()))return Optional.empty();
            options.add(new Option(r.id(),r.tier(),c.rarityWeights().get(r.tier()),r.weight(),stack.item(),stack.count(),row.chance()));
        }
        if(options.stream().map(Option::rarity).distinct().count()>32)return Optional.empty();
        options.sort(Comparator.comparing(Option::id));
        // Identical v1 business identity to the pinned Fabric source (not a secret or authorization token).
        try{
            var bytes=new ByteArrayOutputStream();
            try(var out=new DataOutputStream(bytes)){
                out.writeUTF("igs:excellentcrates:one-virtual-key:fixed-offer:v1");
                out.writeUTF(c.id());out.writeUTF(gate.key().id());out.writeInt(c.openingLimit());out.writeInt(c.cooldownSeconds());out.writeInt(options.size());
                for(var o:options){
                    out.writeUTF(o.id());out.writeUTF(o.rarity());out.writeDouble(o.rarityWeight());out.writeDouble(o.weight());
                    out.writeUTF(o.item());out.writeInt(o.quantity());
                }
            }
            var digest=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray()));
            return Optional.of(new Basis(c.id(),gate.key().id(),c.openingLimit(),c.cooldownSeconds(),options,digest));
        }catch(IOException|NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
}
