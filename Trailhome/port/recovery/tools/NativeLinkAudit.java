// SPDX-License-Identifier: Apache-2.0
import org.objectweb.asm.*;
import java.util.*;
import java.util.zip.*;
import java.nio.file.*;
import java.io.*;

public final class NativeLinkAudit {
    record Member(String owner,String name,String desc,boolean field){}
    static final class Owner{
        String superClass;List<String> interfaces;
        Set<String> methods=new HashSet<>(),fields=new HashSet<>();
    }
    static final Map<String,Owner> types=new HashMap<>();
    static final Set<Member> requested=new LinkedHashSet<>();
    static int artifacts;
    static boolean needs(String owner){return owner.startsWith("net/minecraft/")||owner.startsWith("net/minecraftforge/")||owner.startsWith("net/neoforged/");}
    static boolean has(String owner,Member member,Set<String> visited){
        if(owner==null||!visited.add(owner))return false;
        var s=types.get(owner);if(s==null)return false;
        if((member.field()?s.fields:s.methods).contains(member.name()+member.desc()))return true;
        if(member.name().equals("<init>"))return false;
        if(has(s.superClass,member,visited))return true;
        return s.interfaces.stream().anyMatch(i->has(i,member,visited));
    }
    static void record(String owner,String name,String desc,boolean field){
        if(needs(owner))requested.add(new Member(owner,name,desc,field));
    }
    static void handle(Handle h){record(h.getOwner(),h.getName(),h.getDesc(),h.getTag()<=Opcodes.H_PUTSTATIC);}
    static void read(Path path,boolean inspect)throws Exception{
        try(var z=new ZipFile(path.toFile())){
            for(var item:Collections.list(z.entries())){
                var n=item.getName();
                if(!n.endsWith(".class"))continue;
                if(inspect&&!(n.startsWith("net/william278/huskhomes/forge/")||n.startsWith("net/william278/huskhomes/command/Forge")||n.startsWith("net/william278/huskhomes/neoforge/")||n.startsWith("net/william278/huskhomes/command/NeoForge")))continue;
                if(!inspect&&!needs(n))continue;
                try(var stream=z.getInputStream(item)){
                    var c=new ClassReader(stream);
                    if(!inspect){
                        var newType=new Owner();newType.superClass=c.getSuperName();newType.interfaces=List.of(c.getInterfaces());
                        if(types.putIfAbsent(c.getClassName(),newType)!=null)continue;
                        c.accept(new ClassVisitor(Opcodes.ASM9){
                            @Override public MethodVisitor visitMethod(int a,String n,String d,String s,String[] ex){newType.methods.add(n+d);return null;}
                            @Override public FieldVisitor visitField(int a,String n,String d,String s,Object v){newType.fields.add(n+d);return null;}
                        },ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                    }else{
                        artifacts++;
                        c.accept(new ClassVisitor(Opcodes.ASM9){
                            @Override public MethodVisitor visitMethod(int a,String n,String d,String s,String[] ex){
                                return new MethodVisitor(Opcodes.ASM9){
                                    @Override public void visitMethodInsn(int o,String owner,String method,String descriptor,boolean isInterface){record(owner,method,descriptor,false);}
                                    @Override public void visitFieldInsn(int o,String owner,String field,String descriptor){record(owner,field,descriptor,true);}
                                    @Override public void visitInvokeDynamicInsn(String mn,String md,Handle bootstrap,Object... payload){
                                        handle(bootstrap);for(Object x:payload)if(x instanceof Handle h)handle(h);
                                    }
                                };
                            }
                        },ClassReader.SKIP_DEBUG|ClassReader.SKIP_FRAMES);
                    }
                }
            }
        }
    }
    public static void main(String[] args)throws Exception{
        if(args.length<4)throw new IllegalArgumentException();
        for(int i=1;i<args.length;i++)read(Path.of(args[i]),false);
        read(Path.of(args[0]),true);
        var failed=requested.stream().filter(m->!has(m.owner(),m,new HashSet<>())).toList();
        failed.forEach(System.err::println);
        if(!failed.isEmpty()||artifacts<8||requested.size()<80)throw new IllegalStateException("Native ABI linkage failed");
        System.out.println("PASS "+artifacts+" exact adapter classes, "+requested.size()+" distinct native runtime links and 0 unresolved.");
    }
}
