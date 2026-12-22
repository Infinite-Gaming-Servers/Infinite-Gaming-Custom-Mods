package dev.igs.crates.keyreview;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import org.snakeyaml.engine.v2.api.*;

/** Read-only audit of a narrow copied fee + key definition. No ItemStack, SQL credential, serial, or spending API. */
public final class SourceKeyReview {
    private SourceKeyReview(){}
    public enum Status { REGISTERED_CARRIER_NOT_ISSUANCE, CARRIER_MISSING, STACK_POLICY_UNREPRESENTED,
        UNSUPPORTED_PRICE, UNKNOWN_KEY, NOT_EXPLICIT_PHYSICAL, UNRESOLVED_ITEM }
    public enum Origin { NONE, EXPLICIT_PLAIN_VANILLA, UPSTREAM_FALLBACK }
    public record Finding(Status status,String key,int amount,String carrier,boolean stackable,Origin source){}
    private static final LoadSettings YAML=LoadSettings.builder().setCodePointLimit(65536).setAllowDuplicateKeys(false).setAllowRecursiveKeys(false).setMaxAliasesForCollections(0).build();
    private static final Pattern KEY=Pattern.compile("[a-z][a-z0-9_-]{0,31}"),
        VALUE=Pattern.compile("\\{\\s*id\\s*:\\s*\"(minecraft:[a-z0-9_]+)\"(?:\\s*,\\s*count\\s*:\\s*1)?\\s*\\}");
    private static Map<?,?> doc(String y){
        if(y==null||y.getBytes(StandardCharsets.UTF_8).length>65536)throw new IllegalArgumentException();
        return map(new Load(YAML).loadFromString(y));
    }
    private static Map<?,?> map(Object x){if(!(x instanceof Map<?,?> m)||m.size()>256)throw new IllegalArgumentException();return m;}
    private static Finding no(Status s){return new Finding(s,"",0,"",false,Origin.NONE);}
    private static Object get(Map<?,?> m,String k,Object absent){return m.containsKey(k)?m.get(k):absent;}
    /** Only fee declaration and carrier availability, never acquisition, validity of an inventory stack, or opening eligibility. */
    public static Finding inspect(String copiedCrate,Map<String,String> keyFiles){
        String key;int count;
        try{
            var options=map(doc(copiedCrate).get("CostOptions"));Map<?,?> choice=null;
            for(var e:options.values()){
                var option=map(e);var enabled=get(option,"Enabled",true);
                if(!(enabled instanceof Boolean))return no(Status.UNSUPPORTED_PRICE);
                if(Boolean.TRUE.equals(enabled)){if(choice!=null)return no(Status.UNSUPPORTED_PRICE);choice=option;}
            }
            if(choice==null)return no(Status.UNSUPPORTED_PRICE);
            var entries=map(choice.get("Entries"));if(entries.size()!=1)return no(Status.UNSUPPORTED_PRICE);
            var fee=map(entries.values().iterator().next());
            if(!Set.of("Type","Key","Amount").containsAll(fee.keySet())||!"key".equals(fee.get("Type"))||!(fee.get("Key") instanceof String k)||!KEY.matcher(k).matches()
                ||!(get(fee,"Amount",1) instanceof Integer n)||n<1||n>64)return no(Status.UNSUPPORTED_PRICE);
            key=k;count=n;
        }catch(RuntimeException invalid){return no(Status.UNSUPPORTED_PRICE);}
        if(keyFiles==null||keyFiles.size()>64||!keyFiles.containsKey(key))return no(Status.UNKNOWN_KEY);
        try{
            var spec=doc(keyFiles.get(key));if(!Boolean.FALSE.equals(spec.get("Virtual")))return no(Status.NOT_EXPLICIT_PHYSICAL);
            if(!Set.of("Name","Virtual","ItemData","ItemStackable").containsAll(spec.keySet())
                ||!(get(spec,"ItemStackable",true) instanceof Boolean stackable))return no(Status.UNRESOLVED_ITEM);
            Origin origin;String material;
            if(!spec.containsKey("ItemData")){origin=Origin.UPSTREAM_FALLBACK;material="minecraft:trial_key";}
            else{
                var item=map(spec.get("ItemData"));if(!item.keySet().equals(Set.of("Provider","Data"))||!"vanilla".equals(item.get("Provider")))return no(Status.UNRESOLVED_ITEM);
                var data=map(item.get("Data"));if(!data.keySet().equals(Set.of("DataVersion","Value"))||!Integer.valueOf(4556).equals(data.get("DataVersion"))||!(data.get("Value") instanceof String text)||text.length()>128)return no(Status.UNRESOLVED_ITEM);
                var m=VALUE.matcher(text);if(!m.matches())return no(Status.UNRESOLVED_ITEM);material=m.group(1);origin=Origin.EXPLICIT_PLAIN_VANILLA;
            }
            var status=!RegistryView.exists(material)?Status.CARRIER_MISSING:
                !stackable&&!RegistryView.COMPONENTS?Status.STACK_POLICY_UNREPRESENTED:Status.REGISTERED_CARRIER_NOT_ISSUANCE;
            return new Finding(status,key,count,material,stackable,origin);
        }catch(RuntimeException invalid){return no(Status.UNRESOLVED_ITEM);}
    }
}
