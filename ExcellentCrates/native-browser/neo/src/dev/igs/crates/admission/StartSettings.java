package dev.igs.crates.admission;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

record StartSettings(Kind kind,Set<OpeningPolicy.Mode> modes) {
    enum Kind { DEFAULT_OFF, EXPLICIT_OFF, REQUESTED_BUT_INERT, MALFORMED }
    StartSettings{modes=Set.copyOf(modes);}
    private static final StartSettings BAD=new StartSettings(Kind.MALFORMED,Set.of());
    static StartSettings read(Path p){
        if(p==null)return BAD;
        try{
            if(Files.notExists(p,NOFOLLOW_LINKS))return new StartSettings(Kind.DEFAULT_OFF,Set.of());
            if(!p.toAbsolutePath().normalize().equals(p.toRealPath())||!Files.isRegularFile(p,NOFOLLOW_LINKS))return BAD;
            try(var in=Files.newInputStream(p,StandardOpenOption.READ,NOFOLLOW_LINKS)){
                var bytes=in.readNBytes(1025);return parse(bytes);
            }
        }catch(IOException|RuntimeException unavailable){return BAD;}
    }
    static StartSettings parse(byte[] bytes){
        if(bytes==null||bytes.length==0||bytes.length>1024)return BAD;
        try{
            var raw=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes)).toString();
            if(!raw.matches("[A-Za-z0-9_,.\n=-]+"))return BAD;
            var lines=raw.split("\n",-1);
            if(lines.length<2||lines.length>4||!"schema=1".equals(lines[0]))return BAD;
            boolean want="opening=on".equals(lines[1]);
            if(!want&&!"opening=off".equals(lines[1]))return BAD;
            Set<OpeningPolicy.Mode> modes=EnumSet.noneOf(OpeningPolicy.Mode.class);
            for(int i=2;i<lines.length;i++){
                var line=lines[i];
                if(i==lines.length-1&&line.isEmpty())continue;
                if(i!=2||!line.startsWith("modes="))return BAD;
                for(var a:line.substring(6).split(",",-1))if(!modes.add(OpeningPolicy.Mode.valueOf(a)))return BAD;
            }
            if(want&&modes.isEmpty())return BAD;
            return new StartSettings(want?Kind.REQUESTED_BUT_INERT:Kind.EXPLICIT_OFF,modes);
        }catch(CharacterCodingException|IllegalArgumentException malformed){return BAD;}
    }
}
