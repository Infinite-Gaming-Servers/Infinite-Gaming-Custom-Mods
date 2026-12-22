package dev.igs.crates.preview;
import java.io.*;
import java.nio.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import org.snakeyaml.engine.v2.api.*;
import org.snakeyaml.engine.v2.exceptions.YamlEngineException;

/** Reads one bounded crate and independently supplied NightCore currencies; uses the installed native parser for rewards. */
final class CurrencyCatalogue {
    private static final int YAML_BOUND=96*1024, SOURCE_DATA=4556;
    private static final Pattern ID=Pattern.compile("[a-z][a-z0-9_-]{0,31}");
    private static final Pattern TEXT=Pattern.compile("[A-Za-z0-9][A-Za-z0-9 .,'()+_!-]{0,63}");
    private static final Set<String> MATERIALS=Set.of("minecraft:gold_ingot","minecraft:iron_ingot","minecraft:diamond","minecraft:emerald",
        "minecraft:paper","minecraft:tripwire_hook","minecraft:barrel","minecraft:chest");
    private static final Pattern STOCK=Pattern.compile("\\{ *(?:id *: *\"(minecraft:[a-z_]+)\"(?: *, *count *: *([1-9][0-9]?))?|count *: *([1-9][0-9]?) *, *id *: *\"(minecraft:[a-z_]+)\") *}");
    static IllegalArgumentException deny(String category){return new IllegalArgumentException("Unsupported ExcellentCrates input: "+category);}
    private static void require(boolean b,String category){if(!b)throw deny(category);}
    private static final LoadSettings YAML=LoadSettings.builder().setCodePointLimit(YAML_BOUND)
        .setAllowDuplicateKeys(false).setAllowRecursiveKeys(false).setMaxAliasesForCollections(0).build();

    interface Parse { UpstreamCatalogue.Crate read(String config,String id,String rewardsOnly); }
    static Optional<ItemOffer.QuoteBasis> read(Path copy,String name,Consumer<UpstreamCatalogue.Picture> verify,Parse parser)throws IOException{
        Path d=copy.toAbsolutePath().normalize();
        if(!Files.isDirectory(d,LinkOption.NOFOLLOW_LINKS)||!d.toRealPath().equals(d))throw new IOException("Not a staged catalogue");
        String id=id(name);var raw=fields(doc(text(d.resolve("currencies.yml"))),"Items","Currencies");
        var external=body(raw.getOrDefault("Currencies",Map.of()));var items=body(raw.get("Items"));
        var currencies=new HashMap<String,UpstreamCatalogue.Picture>();
        for(var e:items.entrySet()){
            var k=id(e.getKey());require(external.keySet().stream().noneMatch(x->x.equalsIgnoreCase(k)),"CURRENCY_COLLISION");
            var v=body(e.getValue(),"Tag","Settings");if(v.containsKey("Settings"))body(v.get("Settings"),"Name","Format","Icon");
            require(v.get("Tag")!=null,"MISSING_CURRENCY_TAG");var unit=picture(Map.of("Provider","vanilla","Data",v.get("Tag")),verify);
            require(unit.count()==1,"CURRENCY_UNIT");currencies.put(k,unit);
        }
        var crate=doc(text(d.resolve("crates").resolve(id+".yml")));var cost=currencyFee(crate.getOrDefault("CostOptions",Map.of()),currencies,verify);
        // Two typed views of the SAME single read. The stock browser validates the remainder as reward data only.
        // No free/virtual plan is built or exposed. The only output constructor requires the resolved actual item currency.
        var rewards=new LinkedHashMap<>(crate);rewards.remove("CostOptions");
        var encoded=new Dump(DumpSettings.builder().setDefaultFlowStyle(org.snakeyaml.engine.v2.common.FlowStyle.BLOCK).build()).dumpToString(rewards);
        return ItemOffer.from(parser.read(text(d.resolve("config.yml")),id,encoded),cost);
    }
    private static String text(Path p)throws IOException{
        if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)||!p.toRealPath().equals(p))throw new IOException("Unsupported copy path");
        try(var in=Files.newInputStream(p,StandardOpenOption.READ,LinkOption.NOFOLLOW_LINKS)){
            byte[] b=in.readNBytes(YAML_BOUND+1);if(b.length>YAML_BOUND)throw new IOException("Copy too large");return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(b)).toString();
        }
    }
    private static ItemOffer.ItemPrice currencyFee(Object o,Map<String,UpstreamCatalogue.Picture> currencies,Consumer<UpstreamCatalogue.Picture> verify){
        var row=costRow(o,verify).orElseThrow(()->deny("NO_ITEM_CURRENCY"));
        var x=body(row,"Type","Currency","Amount");require("currency".equals(x.get("Type")),"NOT_CURRENCY");
        var currency=id(x.get("Currency"));require(currency.startsWith("igs_"),"ITEM_CURRENCY_NAMESPACE");var unit=currencies.get(currency);require(unit!=null,"UNKNOWN_ITEM_CURRENCY");
        require(x.get("Amount") instanceof Number,"CURRENCY_AMOUNT");double n=((Number)x.get("Amount")).doubleValue();
        require(n>=1&&n<=64&&n==Math.rint(n),"CURRENCY_AMOUNT");
        return new ItemOffer.ItemPrice(currency,unit.item(),(int)n);
    }
    private static Optional<Object> costRow(Object o,Consumer<UpstreamCatalogue.Picture> verify){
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
    private static UpstreamCatalogue.Picture picture(Object o,Consumer<UpstreamCatalogue.Picture> verify){
        var envelope=body(o,"Provider","Data");
        require("vanilla".equalsIgnoreCase(string(envelope.get("Provider"))),"ITEM_PROVIDER");
        var data=body(envelope.get("Data"),"Value","DataVersion");
        require(num(data.get("DataVersion"),0,10000,"ITEM_DATA_VERSION")==SOURCE_DATA,"ITEM_DATA_VERSION");
        String snbt=string(data.get("Value"));
        require(snbt.length()<=128,"ITEM_META");
        var match=STOCK.matcher(snbt);
        require(match.matches(),"ITEM_META");
        String key=match.group(1)==null?match.group(4):match.group(1), count=match.group(2)==null?match.group(3):match.group(2);
        require(MATERIALS.contains(key),"ITEM_REGISTRY");
        int amount=count==null?1:Integer.parseInt(count);
        require(amount>=1&&amount<=64,"ITEM_COUNT");
        var item=new UpstreamCatalogue.Picture(key,amount);verify.accept(item);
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
