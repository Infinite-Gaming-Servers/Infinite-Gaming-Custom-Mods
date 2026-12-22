package dev.igs.crates.forgewitness;

import java.io.*;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.*;
import dev.igs.recovery.Maria;
import static dev.igs.crates.forgewitness.PhysicalKeyDiagnostic.*;
import static dev.igs.crates.forgewitness.PhysicalAuthorityDiagnostic.State.*;

public final class PhysicalProbeProof {
    private static Path root;
    private static ReceiptObserver.LocalEndpoint endpoint;
    private static final String A="igs_slot_authority_qa",D="igs_slot_custody_qa",TRIAL=MixedQuote.CARRIER,
        HOOK="minecraft:tripwire_hook",BOOK="minecraft:knowledge_book";
    private static final UUID SERIAL=UUID.fromString("10000000-0000-0000-0000-000000000120"),
        OWNER=UUID.fromString("20000000-0000-0000-0000-000000000120"), NEW=UUID.fromString("30000000-0000-0000-0000-000000000120");
    private static String env(String name){return Objects.requireNonNull(System.getenv("F120_"+name));}
    private static void ck(String id,String label,boolean ok){
        if(!ok)throw new AssertionError(id+": "+label);
        System.out.println("PASS "+id+" "+label);
    }
    private static String yaml(String carrier,boolean stackable,int ver){
        return yamlText(stackable,ver,ver==3465?"{id:\""+carrier+"\",Count:1b}":"{count:1,id:\""+carrier+"\"}");
    }
    private static String yamlText(boolean stackable,int ver,String declaration){
        return "Name: Private check\nVirtual: false\nItemStackable: "+stackable+"\nItemData:\n  Provider: vanilla\n  Data:\n    DataVersion: "+ver+"\n    Value: '"+declaration+"'\n";
    }
    private static Result fallback(){return inspect("Name: Private check\nVirtual: false\n");}
    private static Result book(){return inspect(yaml(BOOK,false,3465));}
    private static Result hook(){return inspect(yaml(HOOK,true,4556));}
    private static PhysicalAuthorityDiagnostic.State sql(Result parsed){
        return PhysicalAuthorityDiagnostic.inspect(endpoint,env("READ"),parsed);
    }
    @SuppressWarnings("deprecation") // Pinned target ABI, deliberately detached from mod registry lifecycle.
    private static void nativeReview()throws Exception {
        ck("C01","actual Forge-qualified Java17 detached Mojang 1.20.1 SRG/NBT generation, not newer registry runtime",
            Runtime.version().feature()==17&&SharedConstants.getCurrentVersion().getDataVersion().getVersion()==3465
            &&ItemStack.class.getProtectionDomain().getCodeSource().getLocation().toString().endsWith("server-1.20.1-20230612.114412-srg.jar"));
        var defaultKey=fallback();
        ck("C02","loader fallback trial_key is separate from createKey hook and truly missing in native registry",
            defaultKey.state()==State.FALLBACK_CARRIER_UNAVAILABLE&&TRIAL.equals(defaultKey.carrier())
            &&!BuiltInRegistries.ITEM.containsKey(Objects.requireNonNull(ResourceLocation.tryParse(TRIAL)))&&!defaultKey.canIssue());
        ck("C03","configured explicit trial key still fails native target compatibility even though current upstream default can use it",
            inspect(yaml(TRIAL,true,4556)).state()==State.NATIVE_CARRIER_UNAVAILABLE);
        var hook=hook();
        ck("C04","explicit plain upstream vanilla tripwire hook under documented fields resolves native template only",
            hook.state()==State.NATIVE_TEMPLATE_ONLY&&HOOK.equals(hook.carrier())&&hook.nativeMaxStack()==64&&Boolean.TRUE.equals(hook.sourceStackable())&&!hook.canIssue());
        var rigid=inspect(yaml(HOOK,false,4556));
        ck("C05","native stock tripwire hook cannot preserve explicit upstream per-stack unstackable metadata on legacy target",
            rigid.state()==State.STACK_POLICY_UNREPRESENTABLE&&rigid.nativeMaxStack()==64&&Boolean.FALSE.equals(rigid.sourceStackable()));
        var book=book();
        ck("C06","explicit version-native knowledge book is naturally unstackable but only a raw item template, never ownership",
            book.state()==State.NATIVE_TEMPLATE_ONLY&&BOOK.equals(book.carrier())&&book.nativeMaxStack()==1&&!book.canIssue());
        ck("C07","real native book type/count ensures plain carrier suggestion is not an invented registry alias or fake code stub",
            BuiltInRegistries.ITEM.get(Objects.requireNonNull(ResourceLocation.tryParse(BOOK)))==Items.KNOWLEDGE_BOOK
            &&new ItemStack(Items.KNOWLEDGE_BOOK).getMaxStackSize()==1);
        ck("C08","virtual definition is not a physical carrier migration and malformed implicit mode not guessed",
            inspect("Name: Private\nVirtual: true\n").state()==State.NOT_PHYSICAL&&inspect("Name: Private\n").state()==State.INVALID_COPY
            &&inspect("Virtual: 'false'\n").state()==State.INVALID_COPY);
        ck("C09","deprecated Bukkit Item cosmetics and modern ItemData simultaneously are held, no reinterpretation",
            inspect("Virtual: false\nItem: legacy\n").state()==State.DEPRECATED_COSMETIC_REQUIRES_REVIEW
            &&inspect(yaml(BOOK,false,3465)+"Item: legacy\n").state()==State.INVALID_COPY);
        ck("C10","custom item-provider namespaces and missing adapter fields aren't silently treated as vanilla",
            inspect(yaml(BOOK,false,3465).replace("Provider: vanilla","Provider: oraxen")).state()==State.PROVIDER_REQUIRES_REVIEW
            &&inspect(yaml(BOOK,false,3465).replace("  Provider: vanilla\n","")).state()==State.INVALID_COPY);
        ck("C11","arbitrary copied data version and numeric-string not allowed to invoke hidden down-conversion",
            inspect(yaml(BOOK,false,3120)).state()==State.VERSION_REQUIRES_REVIEW
            &&inspect(yaml(BOOK,false,3465).replace("DataVersion: 3465","DataVersion: '3465'")).state()==State.VERSION_REQUIRES_REVIEW);
        ck("C12","source PDC category, private fixture issuance-looking tag and recipe-book effects are not copied or interpreted",
            inspect(yamlText(false,3465,"{Count:1b,id:\"minecraft:knowledge_book\",tag:{PublicBukkitValues:{}}}")).state()==State.STACK_PAYLOAD_REQUIRES_REVIEW
            &&inspect(yamlText(false,3465,"{Count:1b,id:\"minecraft:knowledge_book\",tag:{igs_crates_fixture_issued_identity:{}}}")).state()==State.STACK_PAYLOAD_REQUIRES_REVIEW
            &&inspect(yamlText(false,3465,"{Count:1b,id:\"minecraft:knowledge_book\",tag:{Recipes:[]}}")).state()==State.STACK_PAYLOAD_REQUIRES_REVIEW);
        ck("C13","plain projection rejects stacked amounts, double fields and forced modern components",
            inspect(yamlText(true,4556,"{count:2,id:\"minecraft:tripwire_hook\"}")).state()==State.STACK_PAYLOAD_REQUIRES_REVIEW
            &&inspect(yamlText(true,4556,"{count:1,id:\"minecraft:tripwire_hook\",id:\"minecraft:knowledge_book\"}")).state()==State.STACK_PAYLOAD_REQUIRES_REVIEW
            &&inspect(yamlText(true,4556,"{components:{},id:\"minecraft:tripwire_hook\"}")).state()==State.STACK_PAYLOAD_REQUIRES_REVIEW);
        ck("C14","unknown registry IDs and air aliases have no compatible template",
            inspect(yaml("minecraft:no_key_there",false,3465)).state()==State.NATIVE_CARRIER_UNAVAILABLE
            &&inspect(yaml("minecraft:air",false,3465)).state()==State.NATIVE_CARRIER_UNAVAILABLE);
        ck("C15","YAML duplicate, alias, external tag, excess and multi-document inputs all fail closed",
            inspect("Virtual: false\nVirtual: false\n").state()==State.INVALID_COPY
            &&inspect("Name: &k plain\nVirtual: *k\n").state()==State.INVALID_COPY
            &&inspect("Virtual: !!java/object true\n").state()==State.INVALID_COPY
            &&inspect("Virtual: false\n"+" ".repeat(8192)).state()==State.INVALID_COPY
            &&inspect("Virtual: false\n---\nVirtual: false\n").state()==State.INVALID_COPY);
        var copy=root.resolve("copy/descriptor.yml");Files.writeString(copy,yaml(BOOK,false,3465));
        var bytes=Files.readAllBytes(copy);var real=copied(copy);
        ck("C16","native diagnosis reads bounded copied file without rewriting it or using private name as key authorization",
            real.equals(book)&&!real.toString().contains("Private check")&&Arrays.equals(bytes,Files.readAllBytes(copy)));
        var link=copy.resolveSibling("link.yml");Files.createSymbolicLink(link,copy);
        ck("C17","symlink and invalid UTF-8 copied input refused without changing real fixture bytes",
            copied(link).state()==State.INVALID_COPY&&Arrays.equals(bytes,Files.readAllBytes(copy)));
        Files.delete(link);Path bad=copy.resolveSibling("invalid.yml");Files.write(bad,new byte[]{(byte)0xff,9});
        ck("C18","invalid UTF-8 is not normalized into a usable key template",copied(bad).state()==State.INVALID_COPY);
        Files.delete(bad);
        ck("C19","an explicitly unreviewed future issuance option cannot force candidate permission",
            inspect(yaml(BOOK,false,3465)+"IssueReplacement: true\n").state()==State.INVALID_COPY);
    }
    private static Connection connection(String schema,String user,String role)throws SQLException{
        return Maria.verifiedTls("localhost:"+env("PORT")+"/"+schema,user,env(role),env("CA")).getConnection();
    }
    private static void seed(String carrier,UUID serial,String category,String format,String origin)throws SQLException{
        try(var c=connection(A,"key_issuer","ISSUER")){
            // Canonical current nine-field manifest; even the genuine independent fixture issuer may not rewrite carrier.
            try(var real=c.prepareStatement("INSERT INTO mixed_issuer(serial,owner,realm,epoch,key_slot,category,carrier,wire_format,origin) VALUES(?,?,?,?,?,?,?,?,?)")){
                real.setBytes(1,FreeQuote.id(serial));real.setBytes(2,FreeQuote.id(OWNER));real.setString(3,MixedQuote.REALM);real.setString(4,MixedQuote.EPOCH);
                real.setInt(5,MixedQuote.KEY_SLOT);real.setString(6,category);real.setString(7,carrier);real.setString(8,format);real.setString(9,origin);
                if(real.executeUpdate()!=1)throw new SQLException("Fixture exact issuer count");
            }
        }
    }
    private static boolean rejected(String carrier,String category,String format,String origin)throws SQLException{
        try{seed(carrier,NEW,category,format,origin);return false;}
        catch(SQLException expected){if(expected.getErrorCode()!=4025)throw expected;return true;}
    }
    private static int count(String query)throws SQLException {
        try(var c=connection(D,"slot_admin","DBA");var s=c.createStatement();var r=s.executeQuery(query)){
            if(!r.next())throw new SQLException("Missing exact detached fixture count");return r.getInt(1);
        }
    }
    private static boolean empty(){
        try{return count("SELECT COUNT(*) FROM mixed_intent")==0&&count("SELECT COUNT(*) FROM mixed_receipt")==0
            &&count("SELECT COUNT(*) FROM "+A+".mixed_receipt")==0&&count("SELECT COUNT(*) FROM vote_key_receipt")==0;}
        catch(SQLException bad){return false;}
    }
    private static void admin(String q)throws SQLException{
        try(var c=connection(D,"slot_admin","DBA");var s=c.createStatement()){s.execute(q);}
    }
    private static void before()throws Exception {
        nativeReview();
        seed(TRIAL,SERIAL,MixedQuote.CATEGORY,MixedQuote.FORMAT,MixedQuote.ORIGIN);
        ck("Q01","known current exact trial-key origin may appear in protected MariaDB fixture independently from native capability",
            count("SELECT COUNT(*) FROM "+A+".mixed_issuer WHERE carrier='minecraft:trial_key'")==1);
        ck("Q02","verified TLS read-only authority binds the current carrier while native target cannot represent it",
            sql(fallback())==EXISTING_PROTOCOL_BUT_WRONG_NATIVE_TARGET);
        ck("Q03","known stock knowledge book and hook are template-only even under genuine protected TLS authority",
            sql(book())==EXISTING_PROTOCOL_REJECTS_REPLACEMENT&&sql(hook())==EXISTING_PROTOCOL_REJECTS_REPLACEMENT);
        ck("Q04","invalid copied category or provider never creates a report of an authorized key or mints entitlement",
            sql(inspect("Virtual: true\n"))==NO_REVIEWED_TEMPLATE
            &&sql(inspect(yaml(BOOK,false,3465).replace("vanilla","unreviewed")))==NO_REVIEWED_TEMPLATE);
        ck("Q05","real independent issuer SQL role cannot mint a new knowledge book with current protected carrier check",
            rejected(BOOK,MixedQuote.CATEGORY,MixedQuote.FORMAT,MixedQuote.ORIGIN));
        ck("Q06","real independent issuer SQL role cannot substitute an upstream creation hook in current reviewed protocol",
            rejected(HOOK,MixedQuote.CATEGORY,MixedQuote.FORMAT,MixedQuote.ORIGIN));
        ck("Q07","protected schema rejects changed category/version/origin even if trial key id itself matches",
            rejected(TRIAL,"test-other-category",MixedQuote.FORMAT,MixedQuote.ORIGIN)
            &&rejected(TRIAL,MixedQuote.CATEGORY,"other.fixture",MixedQuote.ORIGIN)
            &&rejected(TRIAL,MixedQuote.CATEGORY,MixedQuote.FORMAT,"Unreviewed"));
        ck("Q08","no active issuance, reservations, receipts, reward or vote results from any diagnostic",
            count("SELECT COUNT(*) FROM "+A+".mixed_issuer")==1&&empty());
        var badHost=new ReceiptObserver.LocalEndpoint("127.0.0.1",endpoint.port(),endpoint.ca());
        var badCa=new ReceiptObserver.LocalEndpoint("localhost",endpoint.port(),Path.of(env("WRONG_CA")));
        ck("Q09","verified TLS hostname and trust-anchor negative identities withhold even harmless diagnostics",
            PhysicalAuthorityDiagnostic.inspect(badHost,env("READ"),book())==UNVERIFIED_AUTHORITY
            &&PhysicalAuthorityDiagnostic.inspect(badCa,env("READ"),book())==UNVERIFIED_AUTHORITY);
        try(var c=connection(D,"slot_witness","READ");var s=c.createStatement()){
            boolean denied=false;try{s.executeUpdate("UPDATE "+A+".mixed_issuer SET carrier=carrier WHERE 1=0");}
            catch(SQLException failed){denied=true;}
            ck("Q10","actual least-privilege SQL diagnostics account cannot update even zero issuer rows",denied);
        }
        admin("UPDATE "+A+".gate_epoch SET active=0");
        ck("Q11","disabled protected realm/epoch suppresses prior diagnostic state instead of silently treating schema as active",sql(book())==UNVERIFIED_AUTHORITY);
        admin("UPDATE "+A+".gate_epoch SET active=1");
    }
    private static void restart()throws Exception {
        ck("Q12","fresh Java17 and real MariaDB SIGKILL recovery retain single trial-key record, no conversion and missing native trial key",
            sql(fallback())==EXISTING_PROTOCOL_BUT_WRONG_NATIVE_TARGET&&count("SELECT COUNT(*) FROM "+A+".mixed_issuer")==1
            &&empty()&&copied(root.resolve("copy/descriptor.yml")).equals(book()));
        ck("Q13","independently protected native-capable knowledge book and upstream creation hook remain read-only suggestions after restart",
            sql(book())==EXISTING_PROTOCOL_REJECTS_REPLACEMENT&&sql(hook())==EXISTING_PROTOCOL_REJECTS_REPLACEMENT
            &&rejected(BOOK,MixedQuote.CATEGORY,MixedQuote.FORMAT,MixedQuote.ORIGIN));
    }
    public static void main(String[] args)throws Exception{
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();root=Path.of(args[1]);
        endpoint=new ReceiptObserver.LocalEndpoint("localhost",Integer.parseInt(env("PORT")),Path.of(env("CA")));
        switch(args[0]){case "before"->before();case "resume"->restart();default->throw new IllegalArgumentException("Only private detached proof");}
    }
}
