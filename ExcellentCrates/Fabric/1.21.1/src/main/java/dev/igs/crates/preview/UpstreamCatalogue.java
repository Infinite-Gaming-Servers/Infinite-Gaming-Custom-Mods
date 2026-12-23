package dev.igs.crates.preview;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;
import java.util.function.Consumer;
import org.snakeyaml.engine.v2.api.Load;
import org.snakeyaml.engine.v2.api.LoadSettings;
import org.snakeyaml.engine.v2.exceptions.YamlEngineException;
import net.minecraft.*;
import dev.igs.crates.policy.ConfiguredWeights;

/** Reads a strict representable subset of copied ExcellentCrates 6.6.1 files. No upstream files are modified. */
final class UpstreamCatalogue {
    private static final int YAML_BOUND=96*1024, SOURCE_DATA=4556;
    private static final Pattern ID=Pattern.compile("[a-z][a-z0-9_-]{0,31}");
    private static final Pattern TEXT=Pattern.compile("[A-Za-z0-9][A-Za-z0-9 .,'()+_!-]{0,63}");
    private static final Set<String> MATERIALS=Set.of("minecraft:gold_ingot","minecraft:iron_ingot","minecraft:diamond","minecraft:emerald",
        "minecraft:paper","minecraft:tripwire_hook","minecraft:barrel","minecraft:chest");
    private static final Pattern STOCK=Pattern.compile("\\{ *(?:id *: *\"(minecraft:[a-z0-9_]+)\"(?: *, *count *: *([1-9][0-9]?))?|count *: *([1-9][0-9]?) *, *id *: *\"(minecraft:[a-z0-9_]+)\") *}");
    record Picture(String item,int count) {
        class_1799 nativeStack(class_7225.class_7874 registry) {
            var n=new class_2487();n.method_10582("id",item);n.method_10569("count",count);
            var value=class_1799.method_57360(registry,n).orElseThrow(()->deny("NATIVE_ITEM"));
            require(!value.method_7960()&&value.method_7947()==count&&value.method_7914()>=count&&item.equals(class_7923.field_41178.method_10221(value.method_7909()).toString()),"NATIVE_ITEM");
            return value;
        }
    }
    record Key(String id,String name,boolean physical){
        Key(String id,String name){this(id,name,false);}
    }
    record Gate(Key key,int amount){}
    record Price(String name,Optional<Picture> icon,List<Gate> entries){
        Price{entries=List.copyOf(entries);}
    }
    record ItemFee(String currency,Picture unit,int amount){}
    record Reward(String id,String tier,double weight,List<Picture> items,Picture icon,boolean custom,boolean originalQuoteShape){
        Reward{items=List.copyOf(items);}
        boolean details(){return items.size()>1||custom;}
    }
    record Odds(Reward reward,double chance){}
    record Milestone(int threshold,Reward reward){}
    record ConfiguredMilestones(boolean repeats,List<Milestone> endpoints){
        ConfiguredMilestones{endpoints=List.copyOf(endpoints);}
        static ConfiguredMilestones none(){return new ConfiguredMilestones(false,List.of());}
        boolean visible(){return !endpoints.isEmpty();}
        int finalThreshold(){return visible()?endpoints.getLast().threshold():0;}
    }
    record Crate(String id,String name,Optional<Gate> gate,int cooldownSeconds,int openingLimit,List<Odds> odds,
                 ConfiguredMilestones milestones, Map<String,Double> rarityWeights, Optional<ItemFee> itemFee, List<Price> prices){
        Crate{odds=List.copyOf(odds);Objects.requireNonNull(milestones);rarityWeights=Map.copyOf(rarityWeights);prices=List.copyOf(prices);}
    }
    private final SortedMap<String,Crate> crates;
    private UpstreamCatalogue(Map<String,Crate> c){crates=Collections.unmodifiableSortedMap(new TreeMap<>(c));}
    static UpstreamCatalogue empty(){return new UpstreamCatalogue(Map.of());}
    Set<String> ids(){return crates.keySet();}
    Optional<Crate> crate(String id){return Optional.ofNullable(crates.get(id));}
    static IllegalArgumentException deny(String category){return new IllegalArgumentException("Unsupported ExcellentCrates input: "+category);}
    private static void require(boolean b,String category){if(!b)throw deny(category);}
    private static final LoadSettings YAML=LoadSettings.builder().setCodePointLimit(YAML_BOUND)
        .setAllowDuplicateKeys(false).setAllowRecursiveKeys(false).setMaxAliasesForCollections(0).build();
    static UpstreamCatalogue read(Path path,class_7225.class_7874 r)throws IOException {
        var input = copy(path);
        return parse(input.configuration(), input.keys(), input.crates(),r);
    }

    record Copy(String configuration, Map<String,String> keys, Map<String,String> crates) {}

    static Copy copy(Path path) throws IOException {
        Path dir=path.toAbsolutePath().normalize();
        if(!Files.isDirectory(dir,LinkOption.NOFOLLOW_LINKS)||!dir.toRealPath().equals(dir))throw new IOException("No isolated ExcellentCrates copy");
        Map<String,String> keys=files(dir.resolve("keys")),crates=files(dir.resolve("crates"));
        return new Copy(readText(dir.resolve("config.yml")), Map.copyOf(keys), Map.copyOf(crates));
    }
    /** Explicit two-source route. Missing currency definitions never become virtual keys or free prices. */
    static Crate readItemCurrency(Path path,String crateId,class_7225.class_7874 r)throws IOException{
        Path dir=path.toAbsolutePath().normalize();
        if(!Files.isDirectory(dir,LinkOption.NOFOLLOW_LINKS)||!dir.toRealPath().equals(dir))throw new IOException("No isolated copy");
        var id=id(crateId);Consumer<Picture> verify=x->x.nativeStack(r);
        var raw=fields(doc(readText(dir.resolve("currencies.yml"))),"Items","Currencies");
        var items=body(raw.get("Items"));var registry=new HashMap<String,Picture>();
        var external=body(raw.getOrDefault("Currencies",Map.of()));
        for(var e:items.entrySet()){
            var name=id(e.getKey());require(!external.keySet().stream().anyMatch(x->x.equalsIgnoreCase(name)),"CURRENCY_COLLISION");
            var v=body(e.getValue(),"Tag","Settings");
            // Settings affect presentation only. Reject unknown presentation fields.
            if(v.containsKey("Settings"))body(v.get("Settings"),"Name","Format","Icon");
            var item=picture(Map.of("Provider","vanilla","Data",v.get("Tag")),verify);
            require(item.count()==1,"CURRENCY_UNIT");registry.put(name,item);
        }
        var copies=files(dir.resolve("crates"));require(copies.containsKey(id),"UNKNOWN_CRATE");
        var single=parse(readText(dir.resolve("config.yml")),Map.of(),Map.of(id,copies.get(id)),verify,registry).crate(id).orElseThrow();
        require(single.itemFee().isPresent(),"NO_ITEM_CURRENCY");
        return single;
    }
    private static String readText(Path p)throws IOException {
        if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)||!p.toRealPath().equals(p))throw new IOException("Unsupported ExcellentCrates copy path");
        try(var in=Files.newInputStream(p,StandardOpenOption.READ,LinkOption.NOFOLLOW_LINKS)){
            byte[] bytes=in.readNBytes(YAML_BOUND+1);
            if(bytes.length>YAML_BOUND)throw new IOException("ExcellentCrates file too large");
            return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
        }
    }
    private static Map<String,String> files(Path p)throws IOException {
        if(!Files.isDirectory(p,LinkOption.NOFOLLOW_LINKS)||!p.toRealPath().equals(p))throw new IOException("Missing isolated ExcellentCrates copy folder");
        var out=new TreeMap<String,String>();
        try(var list=Files.newDirectoryStream(p)){
            int count=0;
            for(var f:list){
                if(++count>64)throw new IOException("Too many ExcellentCrates copy files");
                String name=f.getFileName().toString();
                if(!name.endsWith(".yml"))throw new IOException("Unexpected ExcellentCrates copy file");
                out.put(id(name.substring(0,name.length()-4)),readText(f));
            }
        }
        return out;
    }
    static UpstreamCatalogue parse(String configuration,Map<String,String> sourceKeys,Map<String,String> sourceCrates,class_7225.class_7874 r){
        return parse(configuration,sourceKeys,sourceCrates,picture->picture.nativeStack(r));
    }
    static String reviewKeyId(String source) {
        return costKey(doc(source).get("CostOptions"),unused->{})
            .filter(key->key.amount()==1).orElseThrow(()->deny("EXACT_ONE_VIRTUAL_KEY")).id();
    }
    static UpstreamCatalogue parse(String configuration,Map<String,String> sourceKeys,Map<String,String> sourceCrates,Consumer<Picture> verify){
        return parse(configuration,sourceKeys,sourceCrates,verify,null);
    }
    private static UpstreamCatalogue parse(String configuration,Map<String,String> sourceKeys,Map<String,String> sourceCrates,Consumer<Picture> verify,Map<String,Picture> currencies){
        require(sourceKeys.size()<=64&&sourceCrates.size()<=64,"CATALOGUE_BOUNDS");
        var settings=fields(doc(configuration),"Rewards","Milestones");
        // Authoring copies must opt into threshold visibility explicitly; no guessed plugin default.
        var milestoneSetting=settings.containsKey("Milestones")?
            Optional.of(bool(body(settings.get("Milestones"),"Enabled").get("Enabled"))):Optional.<Boolean>empty();
        var rarities=body(body(settings.get("Rewards"),"Rarities").get("Rarities"));
        require(!rarities.isEmpty()&&rarities.size()<=48,"RARITY_BOUNDS");
        var tier=new HashMap<String,Double>();
        rarities.forEach((k,o)->{
            var x=body(o,"Name","Weight","Default");
            literal(x.get("Name"));
            if(x.containsKey("Default"))bool(x.get("Default"));
            tier.put(id(k),weight(x.get("Weight")));
        });
        var keys=new HashMap<String,Key>();
        sourceKeys.forEach((k,v)->{
            var m=fields(doc(v),"Name","Virtual","ItemData","ItemStackable");
            boolean physical=!bool(m.get("Virtual"));
            if(physical) require(m.containsKey("ItemData"),"PHYSICAL_KEY");
            if(m.containsKey("ItemData")){
                var carrier=picture(m.get("ItemData"),verify);
                if(physical) require(carrier.count()==1,"PHYSICAL_KEY");
            }
            if(m.containsKey("ItemStackable"))bool(m.get("ItemStackable"));
            keys.put(id(k),new Key(k,literal(m.get("Name")),physical));
        });
        var catalogue=new TreeMap<String,Crate>();
        sourceCrates.forEach((k,y)->catalogue.put(id(k),crate(k,doc(y),tier,keys,verify,milestoneSetting,currencies)));
        return new UpstreamCatalogue(catalogue);
    }
    private static Crate crate(String id,Map<String,Object> y,Map<String,Double> tier,Map<String,Key> all,Consumer<Picture> verify,Optional<Boolean> milestoneSetting,Map<String,Picture> currencies){
        var m=fields(y,"Name","Description","ItemProvider","ItemStackable","Permission_Required","Preview","Animation",
            "OpeningCooldown","OpeningLimits","CostOptions","Block","Post-Open","Rewards","Milestones");
        if(m.containsKey("Description")) list(m.get("Description"),8).forEach(UpstreamCatalogue::literal);
        if(m.containsKey("ItemProvider")) picture(m.get("ItemProvider"),verify);
        if(m.containsKey("ItemStackable"))bool(m.get("ItemStackable"));
        if(m.containsKey("Permission_Required"))require(!bool(m.get("Permission_Required")),"PERMISSION_PROVIDER");
        var prev=body(m.get("Preview"),"Enabled","Id");
        require(bool(prev.get("Enabled"))&&"default".equals(prev.get("Id")),"PREVIEW_MODE");
        if(m.containsKey("Animation"))disabled(m.get("Animation"),"ANIMATION","Id");
        if(m.containsKey("Block")){
            var block=body(m.get("Block"),"Positions","Pushback","Hologram","Effect");
            if(block.containsKey("Positions"))list(block.get("Positions"),0);
            if(block.containsKey("Pushback"))disabled(block.get("Pushback"),"BLOCK_PUSHBACK");
            if(block.containsKey("Hologram"))disabled(block.get("Hologram"),"BLOCK_HOLOGRAM","Template","Y_Offset");
            if(block.containsKey("Effect"))disabled(block.get("Effect"),"BLOCK_EFFECT","Model","Particle");
        }
        if(m.containsKey("Post-Open"))require(list(body(m.get("Post-Open"),"Commands").get("Commands"),0).isEmpty(),"COMMAND");
        int cooldown=0, cap=0;
        if(m.containsKey("OpeningCooldown")){
            var c=body(m.get("OpeningCooldown"),"Enabled","Value");
            int value=num(c.get("Value"),0,31_536_000,"COOLDOWN");
            if(bool(c.get("Enabled"))){require(value>0,"COOLDOWN");cooldown=value;}
        }
        if(m.containsKey("OpeningLimits"))cap=num(body(m.get("OpeningLimits"),"Amount").get("Amount"),0,1_000_000,"OPEN_LIMIT");
        var costData=body(m.getOrDefault("CostOptions",Map.of()));
        List<Price> prices=currencies==null?prices(costData,all,verify):List.of();
        // Keep the existing held-quote subset even when disabled alternatives are present.
        Optional<Gate> gate=prices.size()==1&&costData.size()==1&&prices.getFirst().entries().size()==1
            ?Optional.of(prices.getFirst().entries().getFirst()):Optional.empty();
        Optional<ItemFee> itemFee=currencies==null?Optional.empty():Optional.of(currencyFee(costData,currencies,verify));
        var rows=body(body(m.get("Rewards"),"List").get("List"));
        require(!rows.isEmpty()&&rows.size()<=216,"REWARD_BOUNDS");
        var rs=new ArrayList<Reward>();
        rows.forEach((k,v)->rs.add(reward(id(k),v,tier,verify)));
        // The exact source chooses from distinct current rarity weights first, then reward weight within rarity.
        // This bounded view refuses any per-reward dynamic eligibility instead of showing false player-specific odds.
        var base=dev.igs.crates.policy.RewardBuckets.configured(rs,Reward::id,Reward::tier,Reward::weight,tier);
        var odds=new ArrayList<Odds>();
        for(int i=0;i<rs.size();i++)odds.add(new Odds(rs.get(i),base.get(i)));
        return new Crate(id,literal(m.get("Name")),gate,cooldown,cap,odds,
            configured(m.getOrDefault("Milestones",Map.of()),milestoneSetting,rs),tier,itemFee,prices);
    }
    private static ConfiguredMilestones configured(Object value,Optional<Boolean> setting,List<Reward> all){
        // Pinned upstream does not read per-crate milestones when its global setting is explicitly false.
        if(setting.equals(Optional.of(false)))return ConfiguredMilestones.none();
        var spec=body(value,"Repeatable","List");
        var list=body(spec.getOrDefault("List",Map.of()));
        boolean repeat=bool(spec.getOrDefault("Repeatable",false));
        if(list.isEmpty())return ConfiguredMilestones.none();
        require(setting.equals(Optional.of(true)),"MILESTONES_EXPECT_EXPLICIT_ENABLE");
        require(list.size()<=144,"MILESTONE_BOUNDS");
        var fromReward=new HashMap<String,Reward>();
        all.forEach(reward->fromReward.put(reward.id(),reward));
        var thresholds=new TreeMap<Integer,Milestone>();
        for(var e:list.entrySet()){
            require(e.getKey().matches("[a-z0-9][a-z0-9_-]{0,31}"),"MILESTONE_ROW");
            var row=body(e.getValue(),"Openings","Reward_Id");
            int threshold=num(row.get("Openings"),1,1_000_000,"MILESTONE_THRESHOLD");
            var picture=fromReward.get(id(row.get("Reward_Id")));
            require(picture!=null,"MILESTONE_UNRESOLVED_REWARD");
            require(thresholds.putIfAbsent(threshold,new Milestone(threshold,picture))==null,"MILESTONE_DUPLICATE_THRESHOLD");
        }
        return new ConfiguredMilestones(repeat,new ArrayList<>(thresholds.values()));
    }
    private record PricedKey(String id,int amount){}
    private static List<Price> prices(Map<String,Object> options,Map<String,Key> keys,Consumer<Picture> verify){
        require(options.size()<=9,"COST_OPTIONS_BOUNDS");
        var prices=new ArrayList<Price>();
        for(var option:options.entrySet()){
            id(option.getKey());
            var fields=body(option.getValue(),"Enabled","Name","Icon","Entries");
            boolean enabled=bool(fields.get("Enabled"));
            String name=literal(fields.get("Name"));
            var icon=fields.containsKey("Icon")?Optional.of(picture(fields.get("Icon"),verify)):Optional.<Picture>empty();
            var entries=body(fields.get("Entries"));
            require(!entries.isEmpty()&&entries.size()<=4,"COST_ENTRIES_BOUNDS");
            var costs=new ArrayList<Gate>();
            var seen=new HashSet<String>();
            for(var row:entries.values()){
                var price=pricedKey(row);
                Key key=keys.get(price.id());
                require(key!=null,"UNRESOLVED_KEY");
                require(seen.add(key.id()),"DUPLICATE_PRICE_KEY");
                costs.add(new Gate(key,price.amount()));
            }
            if(enabled){
                for(int i=0;i<costs.size();i++) if(costs.get(i).key().physical())
                    require(i==0 && costs.get(i).amount()==1,"PHYSICAL_KEY");
            }
            if(enabled)prices.add(new Price(name,icon,costs));
        }
        require(options.isEmpty()||!prices.isEmpty(),"NO_ENABLED_PRICE");
        return List.copyOf(prices);
    }
    private static Optional<PricedKey> costKey(Object o,Consumer<Picture> verify){
        return costRow(o,verify).map(UpstreamCatalogue::pricedKey);
    }
    private static PricedKey pricedKey(Object row){
        var tokens=body(row,"Type","Key","Amount");
        require("key".equals(tokens.get("Type")),"CURRENCY_OR_ITEM_COST");
        return new PricedKey(id(tokens.get("Key")),num(tokens.get("Amount"),1,64,"KEY_AMOUNT"));
    }
    private static ItemFee currencyFee(Object o,Map<String,Picture> currencies,Consumer<Picture> verify){
        var row=costRow(o,verify).orElseThrow(()->deny("NO_ITEM_CURRENCY"));
        var x=body(row,"Type","Currency","Amount");require("currency".equals(x.get("Type")),"NOT_CURRENCY");
        var currency=id(x.get("Currency"));require(currency.startsWith("igs_"),"ITEM_CURRENCY_NAMESPACE");var unit=currencies.get(currency);require(unit!=null,"UNKNOWN_ITEM_CURRENCY");
        require(x.get("Amount") instanceof Number,"CURRENCY_AMOUNT");double n=((Number)x.get("Amount")).doubleValue();
        require(n>=1&&n<=64&&n==Math.rint(n),"CURRENCY_AMOUNT");
        return new ItemFee(currency,unit,(int)n);
    }
    private static Optional<Object> costRow(Object o,Consumer<Picture> verify){
        var opts=body(o);
        if(opts.isEmpty())return Optional.empty();
        require(opts.size()==1,"ALTERNATE_COST");
        var outer=opts.entrySet().iterator().next();id(outer.getKey());
        var v=body(outer.getValue(),"Enabled","Name","Icon","Entries");
        require(bool(v.get("Enabled")),"DISABLED_COST");
        literal(v.get("Name"));
        if(v.containsKey("Icon"))picture(v.get("Icon"),verify);
        var entries=body(v.get("Entries"));
        require(entries.size()==1,"COMPOUND_COST");
        var row=entries.entrySet().iterator().next();
        return Optional.of(row.getValue());
    }
    private static Reward reward(String key,Object value,Map<String,Double> tiers,Consumer<Picture> verify){
        var tokens=body(value,"Type","Rarity","Weight","Broadcast","ItemsData","PreviewData","Custom_Preview","Placeholder_Apply",
          "Required_Permissions","Ignored_For_Permissions","Limits");
        require("ITEM".equalsIgnoreCase(string(tokens.get("Type"))),"REWARD_TYPE");
        if(tokens.containsKey("Broadcast"))require(!bool(tokens.get("Broadcast")),"BROADCAST");
        if(tokens.containsKey("Placeholder_Apply"))require(!bool(tokens.get("Placeholder_Apply")),"PLACEHOLDERS");
        boolean custom=tokens.containsKey("Custom_Preview")&&bool(tokens.get("Custom_Preview"));
        if(tokens.containsKey("Required_Permissions"))list(tokens.get("Required_Permissions"),0);
        if(tokens.containsKey("Ignored_For_Permissions"))list(tokens.get("Ignored_For_Permissions"),0);
        if(tokens.containsKey("Limits"))disabled(tokens.get("Limits"),"REWARD_LIMITS","CooldownType","GlobalAmount","PlayerAmount","GlobalCooldown","PlayerCooldown");
        String tier=id(tokens.get("Rarity"));
        require(tiers.containsKey(tier),"UNRESOLVED_RARITY");
        var data=body(tokens.get("ItemsData"));
        require(!data.isEmpty()&&data.size()<=27,"ITEM_BUNDLE");
        // The upstream writer numbers keys 0..n-1, but its reader appends entries in Bukkit section encounter order.
        // Check completeness independently. Looking up each item by index would silently change its default icon and grid.
        for(int i=0;i<data.size();i++)require(data.containsKey(Integer.toString(i)),"ITEM_ORDER");
        var items=new ArrayList<Picture>(data.size());
        for(var valueInOrder:data.values())items.add(picture(valueInOrder,verify,true));
        Picture declared=tokens.containsKey("PreviewData")?picture(tokens.get("PreviewData"),verify,true):null;
        require(!custom||declared!=null,"MISSING_CUSTOM_PREVIEW");
        var first=items.getFirst();var icon=custom?declared:first;
        // Enabling display support never broadens source shapes admitted for pricing and stock writes.
        boolean original=items.size()==1&&!custom&&(declared==null||declared.equals(first))&&MATERIALS.contains(first.item());
        return new Reward(key,tier,weight(tokens.get("Weight")),items,icon,custom,original);
    }
    private static void disabled(Object o,String reason,String... allowed){
        var a=new ArrayList<>(Arrays.asList(allowed));a.add("Enabled");
        var x=body(o,a.toArray(String[]::new));
        require(!bool(x.get("Enabled")),reason);
    }
    private static Picture picture(Object o,Consumer<Picture> verify){return picture(o,verify,false);}
    private static Picture picture(Object o,Consumer<Picture> verify,boolean display){
        var envelope=body(o,"Provider","Data");
        require("vanilla".equalsIgnoreCase(string(envelope.get("Provider"))),"ITEM_PROVIDER");
        var data=body(envelope.get("Data"),"Value","DataVersion");
        require(num(data.get("DataVersion"),0,10000,"ITEM_DATA_VERSION")==SOURCE_DATA,"ITEM_DATA_VERSION");
        String snbt=string(data.get("Value"));
        require(snbt.length()<=128,"ITEM_META");
        var match=STOCK.matcher(snbt);
        require(match.matches(),"ITEM_META");
        String key=match.group(1)==null?match.group(4):match.group(1), count=match.group(2)==null?match.group(3):match.group(2);
        require(display||MATERIALS.contains(key),"ITEM_REGISTRY");
        int amount=count==null?1:Integer.parseInt(count);
        require(amount>=1&&amount<=64,"ITEM_COUNT");
        var item=new Picture(key,amount);verify.accept(item);
        return item;
    }
    private static Map<String,Object> doc(String s){
        require(s!=null&&s.getBytes(StandardCharsets.UTF_8).length<=YAML_BOUND,"YAML_BOUNDS");
        try{return body(new Load(YAML).loadFromString(s));}catch(YamlEngineException x){throw deny("YAML_SHAPE");}
    }
    private static Map<String,Object> body(Object o,String... keys){return fields(body(o),keys);}
    private static Map<String,Object> body(Object o){
        require(o instanceof Map<?,?>,"MAPPING");
        var values=(Map<?,?>)o;
        require(values.size()<=256,"MAPPING_BOUNDS");
        var m=new LinkedHashMap<String,Object>();
        values.forEach((k,v)->{
            // Bukkit serializes indexed sections canonically as quoted strings; allow an exact nonnegative numeric key for YAML interoperability.
            String sk=k instanceof Integer i&&i>=0?i.toString():string(k);
            require(sk.length()<=64&&!m.containsKey(sk),"DUPLICATE_INDEX");m.put(sk,v);
        });
        return m;
    }
    private static Map<String,Object> fields(Map<String,Object> values,String... keys){
        require(Set.of(keys).containsAll(values.keySet()),"UNREPRESENTED_FIELD");return values;
    }
    private static List<?> list(Object o,int max){require(o instanceof List<?> a&&a.size()<=max,"UNSUPPORTED_LIST");return (List<?>)o;}
    private static boolean bool(Object o){require(o instanceof Boolean,"BOOLEAN");return (Boolean)o;}
    private static String string(Object o){require(o instanceof String,"TEXT");return (String)o;}
    private static String literal(Object o){String t=string(o);require(TEXT.matcher(t).matches()&&t.equals(t.strip()),"LITERAL_TEXT");return t;}
    private static String id(Object o){String t=string(o);require(ID.matcher(t).matches(),"ID");return t;}
    private static int num(Object o,int low,int high,String code){require(o instanceof Integer n&&n>=low&&n<=high,code);return (Integer)o;}
    private static double weight(Object o){
        require(o instanceof Number,"WEIGHT");double v=((Number)o).doubleValue();
        require(Double.isFinite(v)&&v>=1e-6&&v<=1e6,"WEIGHT");return v;
    }
}
