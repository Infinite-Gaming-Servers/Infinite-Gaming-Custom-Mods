package dev.igs.crates.preview;

import java.io.*;
import java.nio.file.Path;
import java.security.*;
import java.util.*;
import net.minecraft.class_7225;

/**
 * Read-only projection of the same validated catalogue that feeds the native menu.
 * Exposes only the intersection with the fixed-window one-virtual-key plain-item
 * planner. An offer is never permission to consume a key, mutate a save or deliver.
 */
public final class ConfiguredOffer {
    public record Option(String id,String rarity,double rarityWeight,double weight,String item,int quantity,double configuredChance){}
    public static final class QuoteBasis {
        private final String crate,key,digest; private final int cap,period; private final List<Option> options;
        private QuoteBasis(String crate,String key,int cap,int period,List<Option> options,String digest){
            this.crate=crate;this.key=key;this.cap=cap;this.period=period;this.options=List.copyOf(options);this.digest=digest;
        }
        public String crate(){return crate;} public String key(){return key;} public int cap(){return cap;}
        public int period(){return period;} public List<Option> options(){return options;} public String digest(){return digest;}
    }
    private ConfiguredOffer(){}
    public static Optional<QuoteBasis> read(Path copiedDirectory,String crateId,
                                           class_7225.class_7874 registry) throws IOException {
        Objects.requireNonNull(registry);
        var cat=UpstreamCatalogue.read(copiedDirectory,registry);
        return cat.crate(crateId).flatMap(ConfiguredOffer::from);
    }
    static Optional<QuoteBasis> from(UpstreamCatalogue.Crate c){
        var gate=c.gate().orElse(null);
        if(gate==null||gate.amount()!=1||c.cooldownSeconds()<1||c.cooldownSeconds()>2_592_000
                ||c.openingLimit()<1||c.openingLimit()>99_999||c.milestones().visible()||c.odds().size()>128) return Optional.empty();
        var options=new ArrayList<Option>();
        for(var row:c.odds()){
            var r=row.reward(); var v=r.stack();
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
                d.writeUTF("igs:excellentcrates:one-virtual-key:fixed-offer:v1");
                d.writeUTF(c.id());d.writeUTF(gate.key().id());d.writeInt(c.openingLimit());d.writeInt(c.cooldownSeconds());
                d.writeInt(options.size());
                for(var o:options){
                    d.writeUTF(o.id());d.writeUTF(o.rarity());d.writeDouble(o.rarityWeight());d.writeDouble(o.weight());
                    d.writeUTF(o.item());d.writeInt(o.quantity());
                }
            }
            String digest=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b.toByteArray()));
            return Optional.of(new QuoteBasis(c.id(),gate.key().id(),c.openingLimit(),c.cooldownSeconds(),options,digest));
        } catch(IOException|NoSuchAlgorithmException impossible){throw new IllegalStateException(impossible);}
    }
}
