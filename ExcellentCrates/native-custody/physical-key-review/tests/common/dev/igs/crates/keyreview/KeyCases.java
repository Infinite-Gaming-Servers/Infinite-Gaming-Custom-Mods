package dev.igs.crates.keyreview;
import java.nio.file.*;
import java.util.*;
import static dev.igs.crates.keyreview.SourceKeyReview.*;
final class KeyCases {
 private KeyCases(){}
 static void check(String id,String reason,boolean ok){if(!ok)throw new AssertionError(id+" "+reason);System.out.println("PASS "+id+" "+reason);}
 static final String OPTION="CostOptions:\n  basic:\n    Enabled: true\n    Name: A price label\n    Entries:\n      first: {Type: key, Key: vault, Amount: 2}\n";
 static final String KEY="Name: Decorative key name\nVirtual: false\nItemStackable: true\nItemData: {Provider: vanilla, Data: {DataVersion: 4556, Value: '{id:\"minecraft:tripwire_hook\",count:1}'}}\n";
 static Finding test(String option,String key){return inspect(option,Map.of("vault",key));}
 interface Read{Object run(Path p)throws Exception;}
 static void run(Path p,Read normal,boolean modern)throws Exception{
    var report=test(OPTION,KEY);
    check("KY03","explicit key ID and two-unit fee are preserved; registered carrier is not an issued key",report.status()==Status.REGISTERED_CARRIER_NOT_ISSUANCE&&report.key().equals("vault")&&report.amount()==2&&report.carrier().equals("minecraft:tripwire_hook")&&report.source()==Origin.EXPLICIT_PLAIN_VANILLA);
    check("KY04","changing the display label and amount omitted in source does not turn the fee into inventory authority",test(OPTION.replace(", Amount: 2","").replace("A price label","Something else"),KEY.replace("Decorative key name","A misleading label")).amount()==1);
    var fallback=test(OPTION,"Virtual: false\n");
    check("KY05","missing ItemData is recorded as upstream trial-key fallback without substituting a hook or accepting issuance",fallback.source()==Origin.UPSTREAM_FALLBACK&&fallback.carrier().equals("minecraft:trial_key")&&fallback.status()==(modern?Status.REGISTERED_CARRIER_NOT_ISSUANCE:Status.CARRIER_MISSING));
    var nativeLimit=test(OPTION,KEY.replace("ItemStackable: true","ItemStackable: false"));
    check("KY06","unstackable source policy is preserved and legacy per-stack override is refused",!nativeLimit.stackable()&&nativeLimit.status()==(modern?Status.REGISTERED_CARRIER_NOT_ISSUANCE:Status.STACK_POLICY_UNREPRESENTED));
    check("KY07","raw fee material is not a named key even if the carrier before and after looks the same",test(OPTION.replace("Type: key","Type: item"),KEY).status()==Status.UNSUPPORTED_PRICE);
    check("KY08","unknown named key cannot resolve by its display text or vanilla item",inspect(OPTION,Map.of("other",KEY)).status()==Status.UNKNOWN_KEY);
    check("KY09","virtual flag or absent physical declaration does not enter the physical survey",test(OPTION,KEY.replace("Virtual: false","Virtual: true")).status()==Status.NOT_EXPLICIT_PHYSICAL&&test(OPTION,KEY.replace("Virtual: false\n","")).status()==Status.NOT_EXPLICIT_PHYSICAL);
    check("KY10","custom provider is unresolved; no trial-key, hook or economy fallback",test(OPTION,KEY.replace("Provider: vanilla","Provider: external")).status()==Status.UNRESOLVED_ITEM);
    check("KY11","unknown source data version refuses plain-material translation",test(OPTION,KEY.replace("DataVersion: 4556","DataVersion: 0")).status()==Status.UNRESOLVED_ITEM);
    check("KY12","unsupported native components or legacy item conversion cannot be flattened to a plain carrier",test(OPTION,KEY.replace("count:1","count:1,components:{}")).status()==Status.UNRESOLVED_ITEM&&test(OPTION,KEY+"Item: {}\n").status()==Status.UNRESOLVED_ITEM);
    check("KY13","duplicate alternatives and compound entries cannot become a single physical price",test(OPTION+"  second: {Enabled: true, Entries: {}}\n",KEY).status()==Status.UNSUPPORTED_PRICE&&test(OPTION+"      side: {Type: key, Key: vault, Amount: 1}\n",KEY).status()==Status.UNSUPPORTED_PRICE);
    check("KY14","disabled-only price and malformed or unrepresentable counts cannot become a payable quote",test(OPTION.replace("Enabled: true","Enabled: false"),KEY).status()==Status.UNSUPPORTED_PRICE&&test(OPTION.replace("Amount: 2","Amount: -1"),KEY).status()==Status.UNSUPPORTED_PRICE);
    check("KY15","an unregistered vanilla resource is reported missing, not the registry air default",test(OPTION,KEY.replace("tripwire_hook","igs_not_registered")).status()==Status.CARRIER_MISSING);
    Files.createDirectory(p);Files.createDirectory(p.resolve("keys"));Files.createDirectory(p.resolve("crates"));Files.writeString(p.resolve("config.yml"),"Rewards:\n  Rarities: {common: {Name: Common, Weight: 1}}\n");
    Files.writeString(p.resolve("keys/vault.yml"),KEY);Files.writeString(p.resolve("crates/gold.yml"),OPTION);
    boolean held=false;try{normal.run(p);}catch(IllegalArgumentException e){held="Unsupported ExcellentCrates input: PHYSICAL_KEY".equals(e.getMessage());}
    check("KY16","the real public native catalogue still refuses the entire physical-key copy before planning",held);
 }
}
