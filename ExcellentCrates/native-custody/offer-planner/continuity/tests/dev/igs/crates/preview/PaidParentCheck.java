package dev.igs.crates.preview;
import java.io.*;import java.nio.file.*;import java.sql.*;import java.util.*;
import net.minecraft.nbt.*;import net.minecraft.world.item.*;import net.minecraft.core.*;
import dev.igs.recovery.*;
import static dev.igs.crates.preview.CurrencyCases.*;

/** Actual native encoding and DB queries against detached synthetic files; no connected player or game startup. */
public final class PaidParentCheck {
    private PaidParentCheck(){}
    static String hex(String s){if(!s.matches("[a-f0-9]{64}"))throw new IllegalArgumentException();return "UNHEX('"+s+"')";}
    static String uuid(UUID u){return "UNHEX('"+u.toString().replace("-","")+"')";}
    static int tests;
    static void ok(String label,boolean passed){if(!passed)throw new AssertionError(label);System.out.printf("PASS NP%02d %s%n",++tests,label);}
    static void tags(CompoundTag t,String... v){var l=new ListTag();for(String x:v)l.add(StringTag.valueOf(x));t.put("Tags",l);}
    public static void main(String[] args)throws Exception{
        net.neoforged.fml.loading.LoadingModList.of(List.of(),List.of(),List.of(),List.of(),Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();
        var reg=RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY);var w=new StockWire(reg);
        var path=Path.of(args[0]);Files.createDirectories(path.resolve("crates"));Files.writeString(path.resolve("config.yml"),OfferMatrix.CONFIG);
        var basis=src(path,(p,id)->ItemCurrencySource.read(p,id,reg).orElseThrow(),CRATE.replace("Value: 45","Value: 2"),CFG);
        if(basis.period()!=2)throw new AssertionError("Expected actual two-second source period");
        var initial=doc(w,O,new ItemStack(Items.IRON_INGOT,8),false,0);tags(initial,"keep");
        var after=doc(w,O,new ItemStack(Items.IRON_INGOT,5),false,0);
        after.getList("Inventory",Tag.TAG_COMPOUND).add(row(w,new ItemStack(Items.DIAMOND,4),2));
        Path backup=path.resolve("old.dat"),primary=path.resolve("new.dat");Files.write(backup,export(initial));
        var old=NativeStockProjection.capture(Files.readAllBytes(backup),w);var scope=scoped(old,O,A);
        var obs=ItemCurrencyPlan.observe(basis,scope,old,w).orElseThrow();
        var vars=System.getenv();int port=Integer.parseInt(vars.get("OFFER_PORT"));String ca=vars.get("OFFER_CA");
        var api=ItemCurrencyPlan.verifiedLocal(port,vars.get("CURRENCY_WRITE"),vars.get("CURRENCY_READ"),ca);
        var ds=Maria.verifiedTls("localhost:"+port+"/igs_slot_custody_qa","qa_admin",vars.get("OFFER_ADMIN"),ca);
        var inspector=PaidParentInspector.verifiedLocal(port,vars.get("PARENT_READ"),ca);UUID next=new UUID(73,351);
        try(var c=ds.getConnection();var sql=c.createStatement()){
            sql.executeUpdate("INSERT INTO igs_slot_authority_qa.weight_identity VALUES("+uuid(O)+",'-')");
            sql.executeUpdate("INSERT INTO igs_slot_authority_qa.weight_catalog VALUES(1,"+hex(basis.digest())+")");
            var first=api.hold(obs).orElseThrow();String mark="igs.copied_open."+first.binding();tags(after,"keep",mark);
            Files.write(primary,export(after));var post=NativeStockProjection.capture(Files.readAllBytes(primary),w);
            var now=NativeStockProjection.capture(Files.readAllBytes(primary),w);
            var yes=PaidParentInspector.Evidence.MATCHED_AT_READ_ONLY;var no=PaidParentInspector.Evidence.WITHHELD;
            ok("real held terms forecast the five iron and four plain diamonds with no item metadata added",first.projection().equals(post.inventory()));
            ok("plan alone is not an observed parent",inspector.inspect(obs,old,post,now,next)==no);
            String handle=uuid(A)+","+uuid(O)+","+hex(first.binding());
            sql.executeUpdate("INSERT INTO igs_slot_authority_qa.copied_open_request VALUES("+handle+")");
            sql.executeUpdate("INSERT INTO copied_open_hold VALUES("+handle+",'ITEM',"+hex(first.digest())+",'igs_metal','minecraft:iron_ingot',3,8,0,2,'minecraft:diamond',4,"+
                hex(old.primary())+","+hex(old.inventory())+","+hex(post.inventory())+",'isolated-slot-realm','isolated-slot-epoch-01')");
            String pair=handle+","+hex(old.primary())+","+hex(post.primary());
            sql.executeUpdate("INSERT INTO igs_slot_authority_qa.copied_open_observed VALUES("+pair+")");
            ok("independent observation without receipts is withheld",inspector.inspect(obs,old,post,now,next)==no);
            // Choose old timestamps for ONE corroborating side only. Keep the other on the real DB clock.
            sql.executeUpdate("INSERT INTO copied_open_receipt VALUES("+pair+",CURRENT_TIMESTAMP(6)-INTERVAL 1 DAY)");
            ok("one old game receipt does not replace the independent mirror",inspector.inspect(obs,old,post,now,next)==no);
            sql.executeUpdate("INSERT INTO igs_slot_authority_qa.copied_open_receipt(attempt,owner,binding,prior_bytes,after_bytes) VALUES("+pair+")");
            ok("newer mirror must age a full configured period even though the game receipt is old",inspector.inspect(obs,old,post,now,next)==no);
            // The database advances naturally; no SET timestamp or mutable prior receipts.
            sql.executeQuery("SELECT SLEEP(2.1)").close();
            ok("two aged receipts and matched exact raw files produce read-only evidence",inspector.inspect(obs,old,post,now,next)==yes);
            ok("old primary cannot stand in for current primary",inspector.inspect(obs,old,post,old,next)==no);
            ok("parent attempt cannot act as its own successor",inspector.inspect(obs,old,post,now,A)==no);
            var bytesChanged=after.copy();bytesChanged.putLong("Unrelated",7);var changed=im(w,bytesChanged);
            ok("unchanged slots and tags but different raw current save withheld",inspector.inspect(obs,old,post,changed,next)==no);
            var wrongTag=after.copy();tags(wrongTag,"keep","igs.copied_open."+"e".repeat(64));var wt=im(w,wrongTag);
            ok("foreign binding in player Tags withheld",inspector.inspect(obs,old,wt,wt,next)==no);
            var drop=after.copy();tags(drop,mark);var dropped=im(w,drop);
            ok("unrelated original tag cannot disappear",inspector.inspect(obs,old,dropped,dropped,next)==no);
            var modified=after.copy();
            var custom=new ItemStack(Items.DIAMOND,4);custom.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("unapproved label"));
            modified.getList("Inventory",Tag.TAG_COMPOUND).set(2,row(w,custom,2));var edited=im(w,modified);
            ok("named reward with equal material and count is not the plain planned reward",inspector.inspect(obs,old,edited,edited,next)==no);
            var stranger=after.copy();stranger.putUUID("UUID",new UUID(90,91));var other=im(w,stranger);
            ok("same inventory from another saved owner cannot attest this owner",inspector.inspect(obs,old,other,other,next)==no);
            var dup=after.copy();tags(dup,"keep",mark,mark);boolean duplicate=false;try{im(w,dup);}catch(IOException expected){duplicate=true;}
            ok("duplicate root receipt tag refused at native image capture",duplicate);
            sql.executeUpdate("UPDATE igs_slot_authority_qa.gate_epoch SET active=0");
            ok("withdrawn realm/epoch review with old receipts withheld",inspector.inspect(obs,old,post,now,next)==no);
            sql.executeUpdate("UPDATE igs_slot_authority_qa.gate_epoch SET active=1");
            try(var rd=Maria.verifiedTls("localhost:"+port+"/igs_slot_custody_qa","paid_parent_read",vars.get("PARENT_READ"),ca).getConnection();var q=rd.createStatement()){
                boolean denied=false;try{q.executeUpdate("UPDATE copied_open_receipt SET recorded_at=recorded_at");}catch(SQLException e){denied=e.getErrorCode()==1142;}
                ok("actual inspector role cannot rewrite receipt time",denied);
            }
            sql.executeUpdate("UPDATE igs_slot_authority_qa.weight_catalog SET digest=UNHEX(REPEAT('99',32)) WHERE singleton=1");
            ok("different currently approved economic digest cannot reuse the old receipt",inspector.inspect(obs,old,post,now,next)==no);
            sql.executeUpdate("UPDATE igs_slot_authority_qa.weight_catalog SET digest="+hex(first.digest())+" WHERE singleton=1");
            ok("restoring the original review only restores the same historical evidence",inspector.inspect(obs,old,post,now,next)==yes);
            String fingerprint="SELECT CONCAT((SELECT COUNT(*) FROM weighted_plan),':',(SELECT COUNT(*) FROM copied_second_lineage),':',"+
                "(SELECT COUNT(*) FROM copied_open_receipt),':',(SELECT COUNT(*) FROM igs_slot_authority_qa.copied_open_receipt),':',(SELECT COUNT(*) FROM vote_key_receipt))";
            try(var r=sql.executeQuery(fingerprint)){ok("repeated inspection creates no successor, second charge, or vote",r.next()&&r.getString(1).equals("1:0:1:1:0"));}
        }
    }
}
