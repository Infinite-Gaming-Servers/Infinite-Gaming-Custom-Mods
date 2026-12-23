package dev.igs.crates.preview;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;
import org.snakeyaml.engine.v2.api.Load;
import org.snakeyaml.engine.v2.api.LoadSettings;
import org.snakeyaml.engine.v2.exceptions.YamlEngineException;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import dev.igs.crates.policy.RewardBuckets;

/** Reads a strict representable subset of copied ExcellentCrates 6.6.1 files. No upstream files are modified. */
final class UpstreamCatalogue {
    private static final int YAML_BOUND=96*1024, SOURCE_DATA=4556;
    private static final Pattern ID=Pattern.compile("[a-z][a-z0-9_-]{0,31}");
    private static final Pattern TEXT=Pattern.compile("[A-Za-z0-9][A-Za-z0-9 .,'()+_!-]{0,63}");
    private static final Set<String> MATERIALS=Set.of("minecraft:gold_ingot","minecraft:iron_ingot","minecraft:diamond","minecraft:emerald",
        "minecraft:paper","minecraft:tripwire_hook","minecraft:barrel","minecraft:chest");
    private static final Pattern STOCK=Pattern.compile("\\{ *(?:id *: *\"(minecraft:[a-z][a-z0-9_]*)\"(?: *, *count *: *([1-9][0-9]?))?|count *: *([1-9][0-9]?) *, *id *: *\"(minecraft:[a-z][a-z0-9_]*)\") *}");
    record Picture(String item,int count) {
        ItemStack nativeStack(HolderLookup.Provider registry) {
            var n=new CompoundTag();n.putString("id",item);n.putInt("count",count);
            var value=ItemStack.parse(registry,n).orElseThrow(()->deny("NATIVE_ITEM"));
            require(!value.isEmpty()&&value.getCount()==count&&value.getMaxStackSize()>=count,"NATIVE_ITEM");
            return value;
        }
    }
    record Key(String id,String name,boolean physical){
        Key(String id,String name){this(id,name,false);}
    }
    record Gate(Key key,int amount){}
    record Price(String id,String name,Optional<Picture> icon,List<Gate> entries){
        Price{Objects.requireNonNull(icon);entries=List.copyOf(entries);}
    }
    record Reward(String id,String tier,double weight,List<Picture> contents,Picture preview,boolean custom,boolean originalQuoteShape){
        boolean details(){return custom||contents.size()>1;}
        Reward{contents=List.copyOf(contents);}
    }
    record Odds(Reward reward,double chance){}
    record Milestone(int threshold,Reward reward){
        List<Picture> contents(){return reward.contents();}
        Picture preview(){return reward.preview();}
    }
    record ConfiguredMilestones(boolean repeats,List<Milestone> endpoints){
        ConfiguredMilestones{endpoints=List.copyOf(endpoints);}
        static ConfiguredMilestones none(){return new ConfiguredMilestones(false,List.of());}
        boolean visible(){return !endpoints.isEmpty();}
        int finalThreshold(){return visible()?endpoints.getLast().threshold():0;}
    }
    record Crate(String id,String name,List<Price> prices,int cooldownSeconds,int openingLimit,List<Odds> odds,
                 ConfiguredMilestones milestones,Map<String,Double> rarityWeights){
        Crate{rarityWeights=Map.copyOf(rarityWeights);prices=List.copyOf(prices);odds=List.copyOf(odds);Objects.requireNonNull(milestones);}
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
    static UpstreamCatalogue read(Path path,HolderLookup.Provider r)throws IOException {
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
    static UpstreamCatalogue parse(String configuration,Map<String,String> sourceKeys,Map<String,String> sourceCrates,HolderLookup.Provider r){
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
                var carrier=picture(m.get("ItemData"),r);
                if(physical) require(carrier.count()==1,"PHYSICAL_KEY");
            }
            if(m.containsKey("ItemStackable"))bool(m.get("ItemStackable"));
            keys.put(id(k),new Key(k,literal(m.get("Name")),physical));
        });
        var catalogue=new TreeMap<String,Crate>();
        sourceCrates.forEach((k,y)->catalogue.put(id(k),crate(k,doc(y),tier,keys,r,milestoneSetting)));
        return new UpstreamCatalogue(catalogue);
    }
    private static Crate crate(String id,Map<String,Object> y,Map<String,Double> tier,Map<String,Key> all,HolderLookup.Provider r,Optional<Boolean> milestoneSetting){
        var m=fields(y,"Name","Description","ItemProvider","ItemStackable","Permission_Required","Preview","Animation",
            "OpeningCooldown","OpeningLimits","CostOptions","Block","Post-Open","Rewards","Milestones");
        if(m.containsKey("Description")) list(m.get("Description"),8).forEach(UpstreamCatalogue::literal);
        if(m.containsKey("ItemProvider")) picture(m.get("ItemProvider"),r);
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
        List<Price> prices=cost(m.getOrDefault("CostOptions",Map.of()),all,r);
        var rows=body(body(m.get("Rewards"),"List").get("List"));
        require(!rows.isEmpty()&&rows.size()<=216,"REWARD_BOUNDS");
        var rs=new ArrayList<Reward>();
        rows.forEach((k,v)->rs.add(reward(id(k),v,tier,r)));
        // The exact source chooses from distinct current rarity weights first, then reward weight within rarity.
        // This bounded view refuses any per-reward dynamic eligibility instead of showing false player-specific odds.
        var base=RewardBuckets.configured(rs,Reward::id,Reward::tier,Reward::weight,tier);
        var odds=new ArrayList<Odds>();
        for(int i=0;i<rs.size();i++)odds.add(new Odds(rs.get(i),base.get(i)));
        return new Crate(id,literal(m.get("Name")),prices,cooldown,cap,odds,
            configured(m.getOrDefault("Milestones",Map.of()),milestoneSetting,rs),tier);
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
            var reward=fromReward.get(id(row.get("Reward_Id")));
            require(reward!=null,"MILESTONE_UNRESOLVED_REWARD");
            require(thresholds.putIfAbsent(threshold,new Milestone(threshold,reward))==null,"MILESTONE_DUPLICATE_THRESHOLD");
        }
        return new ConfiguredMilestones(repeat,new ArrayList<>(thresholds.values()));
    }
    private static List<Price> cost(Object o,Map<String,Key> all,HolderLookup.Provider r){
        var opts=body(o);
        require(opts.size()<=9,"COST_OPTIONS_BOUNDS");
        var prices=new ArrayList<Price>();
        for(var outer:opts.entrySet()){
            var v=body(outer.getValue(),"Enabled","Name","Icon","Entries");
            boolean enabled=bool(v.get("Enabled"));
            String choice=id(outer.getKey()),name=literal(v.get("Name"));
            var icon=v.containsKey("Icon")?Optional.of(picture(v.get("Icon"),r)):Optional.<Picture>empty();
            var entries=body(v.get("Entries"));
            require(!entries.isEmpty()&&entries.size()<=4,"COST_ENTRIES_BOUNDS");
            var costs=new ArrayList<Gate>();
            var seen=new HashSet<String>();
            for(var entry:entries.entrySet()){
                // Upstream commonly emits numbered entry identifiers. They are not key IDs.
                require(entry.getKey().matches("(?:[a-z][a-z0-9_-]{0,31}|[0-9]{1,3})"),"COST_ENTRY_ID");
                var tokens=body(entry.getValue(),"Type","Key","Amount");
                require("key".equals(tokens.get("Type")),"CURRENCY_OR_ITEM_COST");
                Key key=all.get(id(tokens.get("Key")));
                require(key!=null,"UNRESOLVED_KEY");
                require(seen.add(key.id()),"DUPLICATE_PRICE_KEY");
                costs.add(new Gate(key,num(tokens.get("Amount"),1,64,"KEY_AMOUNT")));
            }
            if(enabled){
                for(int i=0;i<costs.size();i++) if(costs.get(i).key().physical())
                    require(i==0 && costs.get(i).amount()==1,"PHYSICAL_KEY");
            }
            if(enabled)prices.add(new Price(choice,name,icon,costs));
        }
        // Never label a configured but wholly unavailable set of prices free.
        require(opts.isEmpty()||!prices.isEmpty(),"NO_ENABLED_PRICE");
        return List.copyOf(prices);
    }
    private static Reward reward(String key,Object value,Map<String,Double> tiers,HolderLookup.Provider r){
        var tokens=body(value,"Type","Rarity","Weight","Broadcast","ItemsData","PreviewData","Custom_Preview","Placeholder_Apply",
          "Required_Permissions","Ignored_For_Permissions","Limits");
        require("ITEM".equalsIgnoreCase(string(tokens.get("Type"))),"REWARD_TYPE");
        if(tokens.containsKey("Broadcast"))require(!bool(tokens.get("Broadcast")),"BROADCAST");
        if(tokens.containsKey("Placeholder_Apply"))require(!bool(tokens.get("Placeholder_Apply")),"PLACEHOLDERS");
        boolean useIcon=bool(tokens.getOrDefault("Custom_Preview",false));
        if(tokens.containsKey("Required_Permissions"))list(tokens.get("Required_Permissions"),0);
        if(tokens.containsKey("Ignored_For_Permissions"))list(tokens.get("Ignored_For_Permissions"),0);
        if(tokens.containsKey("Limits"))disabled(tokens.get("Limits"),"REWARD_LIMITS","CooldownType","GlobalAmount","PlayerAmount","GlobalCooldown","PlayerCooldown");
        String tier=id(tokens.get("Rarity"));
        require(tiers.containsKey(tier),"UNRESOLVED_RARITY");
        var data=body(tokens.get("ItemsData"));
        require(!data.isEmpty()&&data.size()<=27,"ITEM_BUNDLE_BOUNDS");
        // NightCore reads the section by encounter order, not sorted numeric key order.
        // Accept only entire bounded, contiguous-index exports. Never merge or drop stacks.
        for(int i=0;i<data.size();i++)require(data.containsKey(Integer.toString(i)),"ITEM_BUNDLE_INDEX");
        var contents=new ArrayList<Picture>(data.size());
        for(var valueRow:data.values())contents.add(picture(valueRow,r,true));
        var item=contents.get(0);
        // Upstream ItemReward.getPreview selects configured PreviewData only when custom preview is on.
        // Always validate any explicit preview descriptor, even if display selection does not use it.
        require(!useIcon||tokens.containsKey("PreviewData"),"CUSTOM_PREVIEW_MISSING");
        var supplied=tokens.containsKey("PreviewData")?picture(tokens.get("PreviewData"),r,true):item;
        boolean original=contents.size()==1&&!useIcon&&supplied.equals(item)&&MATERIALS.contains(item.item());
        return new Reward(key,tier,weight(tokens.get("Weight")),contents,useIcon?supplied:item,useIcon,original);
    }
    private static void disabled(Object o,String reason,String... allowed){
        var a=new ArrayList<>(Arrays.asList(allowed));a.add("Enabled");
        var x=body(o,a.toArray(String[]::new));
        require(!bool(x.get("Enabled")),reason);
    }
    private static Picture picture(Object o,HolderLookup.Provider r){return picture(o,r,false);}
    private static Picture picture(Object o,HolderLookup.Provider r,boolean rewardPreview){
        var envelope=body(o,"Provider","Data");
        require("vanilla".equalsIgnoreCase(string(envelope.get("Provider"))),"ITEM_PROVIDER");
        var data=body(envelope.get("Data"),"Value","DataVersion");
        require(num(data.get("DataVersion"),0,10000,"ITEM_DATA_VERSION")==SOURCE_DATA,"ITEM_DATA_VERSION");
        String snbt=string(data.get("Value"));
        require(snbt.length()<=128,"ITEM_META");
        var match=STOCK.matcher(snbt);
        require(match.matches(),"ITEM_META");
        String key=match.group(1)==null?match.group(4):match.group(1), count=match.group(2)==null?match.group(3):match.group(2);
        if(!rewardPreview)require(MATERIALS.contains(key),"ITEM_REGISTRY");
        int amount=count==null?1:Integer.parseInt(count);
        require(amount>=1&&amount<=64,"ITEM_COUNT");
        var item=new Picture(key,amount);item.nativeStack(r);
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
