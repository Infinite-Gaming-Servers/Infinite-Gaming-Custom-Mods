package dev.igs.recovery;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;
import net.minecraft.*;
import net.minecraft.server.MinecraftServer;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;
import static java.nio.file.StandardOpenOption.*;
import static dev.igs.recovery.MixedCustodyProof.*;

final class NativeMixedWitness {
    private static final int COMPRESSED=1<<20,INFLATED=1<<22;
    
    private static final String CUSTOM="minecraft:custom_data",MARK="igs_slot_mixed_receipt";
    static final String KEY="igs_crates_fixture_issued_identity", LEGACY="PublicBukkitValues";
    record Image(String hash,class_2487 doc,Map<Integer,class_2487> inventory){}
    record Pair(Image primary,Image old){}
    private NativeMixedWitness(){}
    static Path directory(MinecraftServer s) throws IOException {
        Path path=s.method_27050(class_5218.field_24182).toAbsolutePath().normalize();
        require(path.equals(path.toRealPath())&&attrs(path).isDirectory()&&attrs(path).fileKey()!=null);
        return path;
    }
    static Path primary(MinecraftServer s)throws IOException{return directory(s).resolve(SyntheticOwner.OWNER+".dat");}
    private static BasicFileAttributes attrs(Path p)throws IOException{return Files.readAttributes(p,BasicFileAttributes.class,NOFOLLOW_LINKS);}
    private static void require(boolean ok)throws IOException{if(!ok)throw new IOException("Unverified canonical mixed native observation");}
    private static boolean same(BasicFileAttributes a,BasicFileAttributes b){
        return a.fileKey()!=null&&Objects.equals(a.fileKey(),b.fileKey())&&a.size()==b.size()
            &&a.lastModifiedTime().equals(b.lastModifiedTime())&&b.isRegularFile()&&!b.isSymbolicLink();
    }
    private static String sha(byte[] raw)throws Exception{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(raw));}
    private static byte[] read(FileChannel f,int max)throws IOException{
        var out=new ByteArrayOutputStream();var b=ByteBuffer.allocate(8192);
        for(int n;(n=f.read(b))>=0;){
            if(n==0)continue;
            require(n<=max-out.size());out.write(b.array(),0,n);b.clear();
        }
        return out.toByteArray();
    }
    private static long le32(byte[] zip,int p){
        return (zip[p]&255L)|((zip[p+1]&255L)<<8)|((zip[p+2]&255L)<<16)|((zip[p+3]&255L)<<24);
    }
    static class_2487 decode(byte[] zip)throws IOException {
        require(zip.length>=19&&zip.length<=COMPRESSED&&(zip[0]&255)==31&&(zip[1]&255)==139&&zip[2]==8&&zip[3]==0);
        var inflater=new Inflater(true);var uncompressed=new ByteArrayOutputStream();var crc=new CRC32();
        try{
            inflater.setInput(zip,10,zip.length-10);
            var b=new byte[8192];
            while(!inflater.finished()){
                int n=inflater.inflate(b);require(n>0||inflater.finished());
                require(n<=INFLATED-uncompressed.size());uncompressed.write(b,0,n);crc.update(b,0,n);
            }
            require(inflater.getRemaining()==8&&crc.getValue()==le32(zip,zip.length-8)&&uncompressed.size()==le32(zip,zip.length-4));
        }catch(DataFormatException bad){throw new IOException("Unverified compressed member",bad);}
        finally{inflater.end();}
        try(var from=new DataInputStream(new ByteArrayInputStream(uncompressed.toByteArray()))){
            var doc=class_2507.method_10625(from,class_2505.method_53899(INFLATED));
            require(doc!=null&&from.read()==-1);return doc;
        }
    }
    private static Image image(MinecraftServer s,Path p,boolean force)throws Exception{
        var first=attrs(p);var parent=attrs(p.getParent());
        require(p.equals(p.toRealPath())&&first.isRegularFile()&&first.fileKey()!=null&&parent.fileKey()!=null&&first.size()<=COMPRESSED);
        byte[] b;
        if(force){
            try(var f=FileChannel.open(p,READ,WRITE,NOFOLLOW_LINKS)){
                require(same(first,attrs(p)));b=read(f,COMPRESSED);f.force(true);f.position(0);
                require(Arrays.equals(b,read(f,COMPRESSED))&&same(first,attrs(p)));
            }
        }else{
            try(var f=FileChannel.open(p,READ,NOFOLLOW_LINKS)){b=read(f,COMPRESSED);}
        }
        require(b.length==first.size()&&same(first,attrs(p))&&parent.fileKey().equals(attrs(p.getParent()).fileKey()));
        return parse(s,b);
    }
    static Image parse(MinecraftServer s,byte[] b)throws Exception{
        require(s.method_18854()&&s.getClass()==class_6306.class);
        var doc=decode(b);
        require(doc.method_10573("DataVersion",3)&&doc.method_10550("DataVersion")==3955&&doc.method_25928("UUID")
            &&SyntheticOwner.OWNER.equals(doc.method_25926("UUID"))&&doc.method_10573("Inventory",9));
        var src=doc.method_10554("Inventory",10);
        require(doc.method_10580("Inventory") instanceof class_2499 && src.equals(doc.method_10580("Inventory"))&&src.size()<=41);
        var ops=s.method_30611().method_57093(class_2509.field_11560);
        var decoded=new TreeMap<Integer,class_2487>();
        for(int i=0;i<src.size();i++){
            var raw=src.method_10602(i);
            require(raw.method_10573("Slot",1)&&raw.method_10573("id",8));
            int n=Byte.toUnsignedInt(raw.method_10571("Slot"));
            require(n<36||n>=100&&n<=103||n==150);
            require(decoded.put(n,raw)==null);
            var nativeStack=class_1799.field_51397.parse(ops,raw).result().orElseThrow(()->new IOException("Incomplete native ItemStack codec"));
            require(!nativeStack.method_7960()&&nativeStack.method_7947()<=nativeStack.method_7914()
                &&raw.method_10558("id").equals(class_7923.field_41178.method_10221(nativeStack.method_7909()).toString())
                &&(raw.method_10545("count")?raw.method_10573("count",3)&&raw.method_10550("count")==nativeStack.method_7947():nativeStack.method_7947()==1)
                &&(!raw.method_10545("components")||raw.method_10573("components",10)));
            var rawCustom=raw.method_10562("components").method_10562(CUSTOM);
            if(!rawCustom.method_33133()){
                var stackCustom=nativeStack.method_57824(class_9334.field_49628);
                require(stackCustom!=null&&rawCustom.equals(stackCustom.method_57461()));
            }
        }
        return new Image(sha(b),doc,Map.copyOf(decoded));
    }
    static Image baseline(MinecraftServer s,boolean force)throws Exception{
        var d=directory(s);var x=image(s,d.resolve(SyntheticOwner.OWNER+".dat"),force);
        if(force)try(var f=FileChannel.open(d,READ,NOFOLLOW_LINKS)){f.force(true);}
        return x;
    }
    static Pair paired(MinecraftServer s,boolean force)throws Exception{
        Path d=directory(s);var starting=attrs(d).fileKey();
        var p=d.resolve(SyntheticOwner.OWNER+".dat");var b=d.resolve(SyntheticOwner.OWNER+".dat_old");
        var a0=attrs(p);var b0=attrs(b);
        require(!Objects.equals(a0.fileKey(),b0.fileKey()));
        var pri=image(s,p,force);var old=image(s,b,force);
        if(force)try(var f=FileChannel.open(d,READ,NOFOLLOW_LINKS)){f.force(true);}
        require(same(a0,attrs(p))&&same(b0,attrs(b))&&starting.equals(attrs(d).fileKey()));
        require(pri.hash().equals(image(s,p,false).hash())&&old.hash().equals(image(s,b,false).hash()));
        return new Pair(pri,old);
    }
    static int debit(Mode mode){
        return switch(mode){case FREE_VIRTUAL->-1;case ITEM_COST->ITEM_SLOT;case ISSUED_KEY->KEY_SLOT;};
    }
    static String others(Image i,Mode mode,int award){
        try {
            var heap=new ByteArrayOutputStream();
            try(var d=new DataOutputStream(heap)){
                for(var e:new TreeMap<>(i.inventory()).entrySet()){
                    if(e.getKey()==debit(mode)||e.getKey()==award)continue;
                    var raw=e.getValue().toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
                    d.writeInt(e.getKey());d.writeInt(raw.length);d.write(raw);
                }
            }
            return MixedCustodyProof.sha(heap.toByteArray());
        }catch(IOException impossible){throw new IllegalStateException(impossible);}
    }
    private static class_2487 custom(class_2487 stack){return stack.method_10562("components").method_10562(CUSTOM);}
    private static boolean marked(class_2487 r,Quote q){
        return custom(r).method_10562(MARK).method_10558("attempt").equals(q.attempt().toString());
    }
    private static boolean possibleKey(class_2487 r){
        var c=custom(r);
        return c.method_10545(KEY)||c.method_10545(LEGACY);
    }
    static class_2487 issuedIdentity(UUID owner,UUID serial){
        var data=new class_2487();
        data.method_10582("serial",serial.toString());data.method_10582("owner",owner.toString());
        data.method_10582("world",REALM);data.method_10582("epoch",EPOCH);data.method_10582("crate",CATEGORY);
        data.method_10582("format",FORMAT);data.method_10582("origin",ORIGIN);data.method_10569("slot",KEY_SLOT);
        return data;
    }
    static class_1799 nativeKey(UUID owner,UUID serial){
        var i=new class_1799(class_1802.field_47315,1);
        var c=new class_2487();c.method_10566(KEY,issuedIdentity(owner,serial));
        i.method_57379(class_9334.field_49628,class_9279.method_57456(c));
        return i;
    }
    private static boolean amount(class_2487 r,int n){
        return r.method_10545("count")?r.method_10573("count",3)&&r.method_10550("count")==n:n==1;
    }
    private static boolean plainIron(class_2487 r,int count){
        if(r==null)return count==0;
        return count>0&&IRON.equals(r.method_10558("id"))&&amount(r,count)
            &&r.method_10541().equals(r.method_10545("count")?Set.of("Slot","id","count"):Set.of("Slot","id"));
    }
    private static boolean knownKey(Image item,Quote q){
        var key=item.inventory().get(KEY_SLOT);
        if(key==null||!CARRIER.equals(key.method_10558("id"))||!amount(key,1)
           ||item.inventory().values().stream().filter(NativeMixedWitness::possibleKey).count()!=1)return false;
        var fields=key.method_10541();
        if(!fields.equals(key.method_10545("count")?Set.of("Slot","id","count","components"):Set.of("Slot","id","components")))return false;
        return key.method_10562("components").method_10541().equals(Set.of(CUSTOM))&&custom(key).method_10541().equals(Set.of(KEY))
            &&issuedIdentity(q.owner(),q.serial()).equals(custom(key).method_10562(KEY));
    }
    static boolean before(Image item,Quote q){
        if(item==null||!q.base().equals(item.hash())||!q.other().equals(others(item,q.mode(),q.award()))||item.inventory().containsKey(q.award())
            ||item.inventory().values().stream().anyMatch(r->marked(r,q)||custom(r).method_10545(LEGACY)))return false;
        return switch(q.mode()){
            case FREE_VIRTUAL->true;
            case ITEM_COST->plainIron(item.inventory().get(ITEM_SLOT),q.count());
            case ISSUED_KEY->knownKey(item,q);
        };
    }
    static class_2487 mark(Quote q){
        var data=new class_2487();
        data.method_10582("attempt",q.attempt().toString());data.method_10582("owner",q.owner().toString());
        if(q.serial()!=null)data.method_10582("serial",q.serial().toString());
        if(q.prior()!=null)data.method_10582("previous",q.prior().toString());
        data.method_10582("world",REALM);data.method_10582("epoch",EPOCH);data.method_10582("mode",q.mode().name());
        data.method_10582("binding",q.binding());data.method_10582("rarity",q.pin().tier());data.method_10582("reward",q.pin().name());
        
        data.method_10582("review",q.pin().digest());data.method_10582("dailyZone",q.pin().daily().zone());
        data.method_10544("previousDailyUntil",q.pin().previousDue());data.method_10544("generation",q.generation());
        data.method_10569("debitSlot",q.debit());data.method_10569("awardSlot",q.award());
        return data;
    }
    static class_1799 reward(Quote q) {
        var nativeItem=switch(q.item()){
            case "minecraft:gold_ingot"->class_1802.field_8695;
            case "minecraft:emerald"->class_1802.field_8687;
            case "minecraft:diamond"->class_1802.field_8477;
            default->throw new IllegalArgumentException("Unreviewed native weighted reward");
        };
        var i=new class_1799(nativeItem,q.reward());var custom=new class_2487();
        custom.method_10566(MARK,mark(q));i.method_57379(class_9334.field_49628,class_9279.method_57456(custom));
        return i;
    }
    static boolean binds(Pair present,Quote q){
        if(present==null||!before(present.old(),q)||q.base().equals(present.primary().hash())
            ||!q.other().equals(others(present.primary(),q.mode(),q.award())))return false;
        var post=present.primary().inventory();
        var spot=post.get(q.award());if(spot==null)return false;
        var parts=spot.method_10562("components");var c=parts.method_10562(CUSTOM);
        if(!q.item().equals(spot.method_10558("id"))||!amount(spot,q.reward())
                ||!spot.method_10541().equals(spot.method_10545("count")?Set.of("Slot","id","count","components"):Set.of("Slot","id","components"))||!parts.method_10541().equals(Set.of(CUSTOM))
                ||!c.method_10541().equals(Set.of(MARK))||!mark(q).equals(c.method_10562(MARK))
                ||post.values().stream().filter(x->marked(x,q)).count()!=1)return false;
        return switch(q.mode()){
            case FREE_VIRTUAL->true;
            case ITEM_COST->plainIron(post.get(ITEM_SLOT),q.count()-TAKE);
            case ISSUED_KEY->!post.containsKey(KEY_SLOT)&&post.values().stream().noneMatch(NativeMixedWitness::possibleKey);
        };
    }
    static Observation exact(Pair p,Quote q)throws Exception{
        require(binds(p,q));return new Observation(q,p.primary().hash(),p.old().hash());
    }
}
