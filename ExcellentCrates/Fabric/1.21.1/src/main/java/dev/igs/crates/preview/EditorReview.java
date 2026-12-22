package dev.igs.crates.preview;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributeView;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;
import java.util.regex.Pattern;
import org.snakeyaml.engine.v2.api.LoadSettings;
import org.snakeyaml.engine.v2.api.lowlevel.Parse;
import org.snakeyaml.engine.v2.events.NodeEvent;

/** A review of one manually staged copy, not a writer or live runtime configuration reader. */
final class EditorReview {
    static final String DIRECTORY="igs-excellentcrates-editor-review-copy";
    private static final Pattern ID=Pattern.compile("[a-z][a-z0-9_-]{0,31}");
    private static final int CONFIG=8192, CRATE=24576, KEY=4096;
    private static final LoadSettings LEX=LoadSettings.builder().setCodePointLimit(CRATE).setUseMarks(false).build();
    private static final Set<OpenOption> READ=Set.of(StandardOpenOption.READ,LinkOption.NOFOLLOW_LINKS);
    enum Verdict {
        COPY_SUPPORTED("Reviewed copy fits the supported one-virtual-key crate subset."),
        REFUSED("Reviewed copy is missing, changed during inspection, or outside the supported subset.");
        final String message;
        Verdict(String message){this.message=message;}
    }
    record Prepared(List<UpstreamCatalogue.Picture> items) {
        Prepared{items=List.copyOf(items);if(items.isEmpty()||items.size()>220)throw new IllegalArgumentException();}
        Verdict verify(net.minecraft.class_7225.class_7874 registry){
            if(registry==null)return Verdict.REFUSED;
            try{items.forEach(p->p.nativeStack(registry));return Verdict.COPY_SUPPORTED;}
            catch(RuntimeException closed){return Verdict.REFUSED;}
        }
    }
    private record ReadCopy(String config,String crate,String key,String keyId){}
    static boolean validId(String id){return id!=null&&ID.matcher(id).matches();}
    static Optional<Prepared> prepare(Path configFolder,String crateId){
        if(!validId(crateId))return Optional.empty();
        try{
            Path base=configFolder.toAbsolutePath().normalize();
            if(!base.equals(base.toRealPath()))return Optional.empty();
            ReadCopy first=read(base,crateId),second=read(base,crateId);
            if(!first.equals(second))return Optional.empty();
            Set<UpstreamCatalogue.Picture> items=new LinkedHashSet<>();
            var table=UpstreamCatalogue.parse(first.config(),Map.of(first.keyId(),first.key()),Map.of(crateId,first.crate()),picture->{items.add(picture);});
            var price=table.crate(crateId).orElseThrow().gate().orElseThrow();
            if(price.amount()!=1||!first.keyId().equals(price.key().id()))return Optional.empty();
            return Optional.of(new Prepared(new ArrayList<>(items)));
        }catch(IOException|RuntimeException closed){return Optional.empty();}
    }
    private static ReadCopy read(Path base,String crateId)throws IOException{
        try(var baseDs=Files.newDirectoryStream(base)){
            if(!(baseDs instanceof SecureDirectoryStream<Path> config))throw new IOException();
            Path copyPath=Path.of(DIRECTORY),abs=base.resolve(copyPath);
            try(var copy=config.newDirectoryStream(copyPath,LinkOption.NOFOLLOW_LINKS);
                var crates=copy.newDirectoryStream(Path.of("crates"),LinkOption.NOFOLLOW_LINKS);
                var keys=copy.newDirectoryStream(Path.of("keys"),LinkOption.NOFOLLOW_LINKS)){
                String root=text(copy,abs,"config.yml",CONFIG);
                String crate=text(crates,abs.resolve("crates"),crateId+".yml",CRATE);
                String key=UpstreamCatalogue.reviewKeyId(crate);
                return new ReadCopy(root,crate,text(keys,abs.resolve("keys"),key+".yml",KEY),key);
            }
        }
    }
    private static BasicFileAttributes attributes(SecureDirectoryStream<Path> dir,Path absolute,Path relative,int max)throws IOException{
        var nativeView=dir.getFileAttributeView(relative,BasicFileAttributeView.class,LinkOption.NOFOLLOW_LINKS);
        if(nativeView==null)throw new IOException();
        var a=nativeView.readAttributes();
        if(!a.isRegularFile()||a.fileKey()==null||a.size()<=0||a.size()>max)throw new IOException();
        var posix=Files.readAttributes(absolute,"unix:dev,ino,nlink,fileKey",LinkOption.NOFOLLOW_LINKS);
        if(!a.fileKey().equals(posix.get("fileKey"))||!Integer.valueOf(1).equals(posix.get("nlink")))throw new IOException();
        return a;
    }
    private static String text(SecureDirectoryStream<Path> dir,Path absolute,String filename,int max)throws IOException{
        Path path=Path.of(filename),full=absolute.resolve(path);
        var before=attributes(dir,full,path,max);
        byte[] bytes;
        try(var ch=dir.newByteChannel(path,READ);var in=Channels.newInputStream(ch)){bytes=in.readNBytes(max+1);}
        var after=attributes(dir,full,path,max);
        if(bytes.length>max||bytes.length!=before.size()||after.size()!=before.size()
            ||!before.fileKey().equals(after.fileKey())||!before.lastModifiedTime().equals(after.lastModifiedTime()))throw new IOException();
        String value=StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
        int depth=0,events=0,documents=0;
        for(var event:new Parse(LEX).parseString(value)){
            if(++events>4800||event instanceof NodeEvent node&&node.getAnchor().isPresent())throw new IOException();
            switch(event.getEventId()){
                case MappingStart,SequenceStart->{if(++depth>18)throw new IOException();}
                case MappingEnd,SequenceEnd->--depth;
                case Alias->throw new IOException();
                case DocumentStart->{if(++documents>1)throw new IOException();}
                default->{}
            }
        }
        if(depth!=0||documents!=1)throw new IOException();
        return value;
    }
}
