package dev.igs.recovery;

import dev.igs.crates.preview.ConfiguredOffer;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static dev.igs.recovery.WeightedPolicy.*;
import static dev.igs.recovery.MixedCustodyProof.*;
import static dev.igs.recovery.WeightedOpeningGameTest.ck;

/** Disposable, native original-schema YAML -> existing MariaDB quote planner, no inventory application. */
final class CopiedCatalogueCheck {
    private CopiedCatalogueCheck(){}
    static final String SETTINGS="Rewards:\n  Rarities:\n    common: {Name: Common, Weight: 3}\n    rare: {Name: Rare, Weight: 1}\n";
    static final String HEAD="Name: Garden\nPreview: {Enabled: true, Id: default}\nOpeningCooldown: {Enabled: true, Value: 45}\nOpeningLimits: {Amount: 9}\nCostOptions:\n  fee:\n    Enabled: true\n    Name: Single key\n    Entries:\n      first: {Type: key, Key: normal, Amount: 1}\nRewards:\n  List:\n";
    static String row(String id,String group,int weight,String item,int amount){
        return "    "+id+":\n      Type: ITEM\n      Rarity: "+group+"\n      Weight: "+weight+"\n      ItemsData:\n        '0':\n          Provider: vanilla\n          Data:\n            DataVersion: 4556\n            Value: '{id:\"minecraft:"+item+"\",count:"+amount+"}'\n";
    }
    static Catalog convert(ConfiguredOffer.QuoteBasis q) {
        // The integration fixture has only a single configured virtual key and uses only this fixture crate.
        if(!q.key().equals("normal")||!q.crate().equals("garden"))throw new IllegalArgumentException("Unexpected bound test key or crate");
        var tiers=new TreeMap<String,Tier>();var rewards=new ArrayList<Reward>();
        for(var o:q.options()){
            var t=new Tier(o.rarity(),o.rarityWeight());var old=tiers.putIfAbsent(t.name(),t);
            if(old!=null&&!old.equals(t))throw new IllegalArgumentException("Inconsistent rarity");
            rewards.add(new Reward(t.name(),o.id(),o.item(),o.quantity(),o.weight(),Set.of(),Set.of(),new Daily("-")));
        }
        return new Catalog(q.digest(),new Fixed(q.cap(),q.period()),tiers,rewards);
    }
    static Quote yamlDraft(){
        return new Quote(new UUID(0x59414D4CL,1L),new UUID(0x59414D4CL,2L),new UUID(0x59414D4CL,3L),Mode.FREE_VIRTUAL,1,
            null,null,2,0,"a".repeat(64),"b".repeat(64),null);
    }
    static void verifyRestart(WeightedOpeningGameTest.Fixture f){
        var q=yamlDraft();
        f.onDb(()->{
            var frozen=f.engine.plan(q,f.catalogB,()->{throw new AssertionError("Unexpected draw after independent restart");}).orElseThrow();
            ck("CY16 a fresh Fabric JVM after independent MariaDB crash replays the same four-diamond SQL offer",
                frozen.pin().name().equals("gem")&&frozen.pin().quantity()==4&&frozen.pin().kind().equals(new Fixed(9,45)));
            try(var c=f.recorder.getConnection();var r=c.prepareStatement("SELECT LOWER(HEX(digest)) FROM "+AUTH+"weight_catalog WHERE singleton=1");
                var rows=r.executeQuery()){
                ck("CY17 post-crash SQL still distinguishes the later operator-approved digest from the historical quote",
                    rows.next()&&!rows.getString(1).equals(frozen.pin().digest()));
            }
            return true;
        },ok->{ck("CY18 immutable quote recovery does not produce any native reward for the disconnected fixture owner",
                 ok&&f.p.method_31548().method_5438(2).method_7960()); f.thread.shutdown();f.gt.method_36036();});
    }
    static void run(WeightedOpeningGameTest.Fixture f)throws Exception{
        var copy=Files.createTempDirectory(Path.of(".").toAbsolutePath().normalize(),"generated-crate-copy-").toRealPath();
        var settings=copy.resolve("config.yml");var source=Files.createDirectory(copy.resolve("crates")).resolve("garden.yml");
        var key=Files.createDirectory(copy.resolve("keys")).resolve("normal.yml");Files.writeString(key,"Name: Normal Key\nVirtual: true\n");
        Files.writeString(settings,SETTINGS);
        String gold=row("gold","common",1,"gold_ingot",2),green=row("green","common",3,"emerald",3),gem=row("gem","rare",5,"diamond",4);
        String initial=HEAD+gold+green+gem; Files.writeString(source,initial);
        var reg=f.s.method_30611();
        var original=ConfiguredOffer.read(copy,"garden",reg).orElseThrow();
        ck("CY01 actual copied YAML and native registry produce fixed one-key terms",original.key().equals("normal")&&original.cap()==9&&original.period()==45);
        var options=original.options().stream().collect(java.util.stream.Collectors.toMap(ConfiguredOffer.Option::id,v->v));
        ck("CY02 native menu's graded configured shares survive the typed quote projection",
           options.get("gold").configuredChance()==.1875&&options.get("green").configuredChance()==.5625&&options.get("gem").configuredChance()==.25);
        ck("CY03 native registry-derived reward identities and counts travel with the projected odds",
           options.get("gold").item().equals("minecraft:gold_ingot")&&options.get("gold").quantity()==2&&options.get("gem").quantity()==4);
        Files.writeString(source,HEAD+gem+gold+green);
        ck("CY04 changing YAML declaration order alone preserves the economic identity",
           ConfiguredOffer.read(copy,"garden",reg).orElseThrow().digest().equals(original.digest()));
        Files.writeString(settings,SETTINGS+"    unused: {Name: Empty, Weight: 90}\n");
        ck("CY05 a rarity with no eligible configured rows adds no economic mass or ID drift",
            ConfiguredOffer.read(copy,"garden",reg).orElseThrow().digest().equals(original.digest()));
        Files.writeString(source,initial.replace("Value: 45","Value: 46"));
        ck("CY06 changing the cooldown alone alters the economic identity",!ConfiguredOffer.read(copy,"garden",reg).orElseThrow().digest().equals(original.digest()));
        Files.writeString(source,initial.replace("Amount: 9","Amount: 8"));
        ck("CY07 changing just the cap alters economic identity",!ConfiguredOffer.read(copy,"garden",reg).orElseThrow().digest().equals(original.digest()));
        Files.writeString(source,initial.replace("Key: normal, Amount: 1","Key: normal, Amount: 2"));
        ck("CY08 a valid preview with an unimplemented two-key debit does not acquire a planner offer",ConfiguredOffer.read(copy,"garden",reg).isEmpty());
        Files.writeString(source,initial.replace("minecraft:emerald","minecraft:iron_ingot"));
        ck("CY09 previewable iron outside the persisted item schema cannot enter planner",ConfiguredOffer.read(copy,"garden",reg).isEmpty());
        Files.writeString(source,initial.replace("diamond\",count:4","diamond\",count:8"));
        var updated=ConfiguredOffer.read(copy,"garden",reg).orElseThrow();
        ck("CY10 edited item quantity produces a distinct offer without mutating original projection",!updated.digest().equals(original.digest())&&options.get("gem").quantity()==4);
        Files.writeString(source,initial);
        var first=convert(original);var later=convert(updated);
        var owner=new UUID(0x59414D4CL,1L);var attempt=new UUID(0x59414D4CL,2L);
        var q=yamlDraft();
        f.onDb(()->{
            try(var c=f.admin.getConnection();var b=c.prepareStatement("INSERT INTO virtual_key_balance(player,key_id,quantity) VALUES(?,'normal',1)");
                var g=c.prepareStatement("INSERT INTO "+AUTH+"weight_identity(owner,grants) VALUES(?,'-')")){
                b.setBytes(1,id(owner));g.setBytes(1,id(owner));if(b.executeUpdate()!=1||g.executeUpdate()!=1)throw new SQLException("fixture seed");
            }
            Draw none=()->{throw new AssertionError("unexpected draw");};
            ck("CY11 real MariaDB refuses unreviewed copied source digest before consuming randomness",f.engine.plan(q,first,none).isEmpty());
            try(var c=f.authority.getConnection();var r=c.prepareStatement("UPDATE "+AUTH+"weight_catalog SET digest=UNHEX(?) WHERE singleton=1")){
                r.setString(1,first.digest());if(r.executeUpdate()!=1)throw new SQLException("review");
            }
            var calls=new AtomicInteger();
            var planned=f.engine.plan(q,first,()->{calls.incrementAndGet();return .1;}).orElseThrow();
            ck("CY12 MariaDB pins the menu-compatible quarter-mass rare four-diamond outcome after two draws",
                calls.get()==2&&planned.pin().name().equals("gem")&&planned.reward()==4&&planned.pin().digest().equals(original.digest()));
            try(var c=f.authority.getConnection();var r=c.prepareStatement("UPDATE "+AUTH+"weight_catalog SET digest=UNHEX(?) WHERE singleton=1")){
                r.setString(1,later.digest());if(r.executeUpdate()!=1)throw new SQLException("second review");
            }
            var replay=f.engine.plan(q,later,none).orElseThrow();
            ck("CY13 later approved eight-diamond definition cannot reroll or resize the earlier SQL-pinned offer",
                planned.equals(replay)&&replay.reward()==4);
            try(var c=f.recorder.getConnection();var r=c.prepareStatement("SELECT COUNT(*),MAX(pin) FROM weighted_plan WHERE owner=?");
                var x=c.prepareStatement("SELECT (SELECT COUNT(*) FROM mixed_intent WHERE owner=?),(SELECT quantity FROM virtual_key_balance WHERE player=? AND key_id='normal')")){
                r.setBytes(1,id(owner));x.setBytes(1,id(owner));x.setBytes(2,id(owner));try(var a=r.executeQuery();var z=x.executeQuery()){
                    ck("CY14 independent SQL read sees one canonical plan and no native intent or key spend",
                        a.next()&&a.getInt(1)==1&&Pin.parse(a.getString(2)).equals(planned.pin())&&z.next()&&z.getInt(1)==0&&z.getInt(2)==1);
                }
            }
            return true;
        },ok->{ck("CY15 copied definition and actual native world remain unchanged after SQL planning",
                  ok&&Files.readString(source).equals(initial)&&f.p.method_31548().method_5438(2).method_7960());
              f.thread.shutdown();f.gt.method_36036();});
    }
}
