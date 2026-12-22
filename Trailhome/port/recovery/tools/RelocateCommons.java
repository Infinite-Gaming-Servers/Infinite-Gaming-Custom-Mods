// SPDX-License-Identifier: Apache-2.0
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.objectweb.asm.*;
import org.objectweb.asm.commons.*;

public final class RelocateCommons {
    static final String STR="org/apache/commons/";
    static final String DEST="net/william278/huskhomes/trailhome/internal/apache/commons/";
    static final Set<String> ROOTS=Set.of(STR+"lang3/",STR+"text/");
    static final Remapper REMAP=new Remapper(){
        @Override public String map(String name){
            return ROOTS.stream().anyMatch(name::startsWith)?DEST+name.substring(STR.length()):name;
        }
    };
    public static void main(String[] args)throws Exception{
        var entries=new TreeMap<String,byte[]>();
        try(var unpacked=new ZipFile(args[0])){
            for(var entry:Collections.list(unpacked.entries())){
                if(entry.isDirectory())continue;
                byte[] value;
                try(var data=unpacked.getInputStream(entry)){value=data.readAllBytes();}
                String name=entry.getName();
                if(name.endsWith(".class")){
                    var writer=new ClassWriter(0);
                    new ClassReader(value).accept(new ClassRemapper(writer,REMAP),0);
                    value=writer.toByteArray();
                    name=REMAP.map(name.substring(0,name.length()-6))+".class";
                }
                if(entries.putIfAbsent(name,value)!=null)throw new IllegalStateException("Unexpected duplicate entry");
            }
        }
        var result=Path.of(args[1]);
        var staged=result.resolveSibling(result.getFileName()+".stage");
        try(var z=new ZipOutputStream(Files.newOutputStream(staged))){
            for(var item:entries.entrySet()){
                var e=new ZipEntry(item.getKey());e.setTimeLocal(java.time.LocalDateTime.of(2000,1,1,0,0));
                z.putNextEntry(e);z.write(item.getValue());z.closeEntry();
            }
        }
        Files.move(staged,result,StandardCopyOption.REPLACE_EXISTING);
    }
}
