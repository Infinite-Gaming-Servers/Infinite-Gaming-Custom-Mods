// SPDX-License-Identifier: GPL-3.0-only
import java.util.*;
import java.util.jar.*;
import java.nio.file.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/** Static cross-check of hook ownership on exact patched SRG binaries. Does not start a server. */
public final class CheckHooks {
    static final List<JarFile> jars=new ArrayList<>();
    static final String BLOCK="net/minecraft/world/level/block/Block",LEVEL="net/minecraft/world/level/Level",POS="net/minecraft/core/BlockPos";
    static ClassNode cls(String name)throws Exception{
        for(var jar:jars){var e=jar.getJarEntry(name+".class");if(e!=null){var c=new ClassNode();try(var in=jar.getInputStream(e)){new ClassReader(in).accept(c,0);}return c;}}
        throw new AssertionError("Missing class "+name);
    }
    static MethodNode method(ClassNode c,String name,String desc){return c.methods.stream().filter(m->m.name.equals(name)&&(desc==null||m.desc.equals(desc))).findFirst().orElseThrow(()->new AssertionError(c.name+"."+name));}
    static List<MethodInsnNode> inv(MethodNode m){var l=new ArrayList<MethodInsnNode>();for(var a:m.instructions)if(a instanceof MethodInsnNode i)l.add(i);return l;}
    static int index(List<MethodInsnNode> l,String owner,String name){for(int k=0;k<l.size();k++)if(owner.equals(l.get(k).owner)&&name.equals(l.get(k).name))return k;return -1;}
    static void ck(String s,boolean v){if(!v)throw new AssertionError(s);System.out.println("PASS F120-ABI "+s);}
    static List<AnnotationNode> anns(MethodNode m){var a=new ArrayList<AnnotationNode>();if(m.visibleAnnotations!=null)a.addAll(m.visibleAnnotations);if(m.invisibleAnnotations!=null)a.addAll(m.invisibleAnnotations);return a;}
    static Object val(AnnotationNode a,String k){for(int i=0;i<a.values.size();i+=2)if(k.equals(a.values.get(i)))return a.values.get(i+1);return null;}
    static AnnotationNode ann(MethodNode m,String suffix){return anns(m).stream().filter(a->a.desc.endsWith(suffix+";")).findFirst().orElseThrow();}
    static boolean matches(MethodNode m,String n,String typ,MethodInsnNode i){
        var a=ann(m,"Redirect");
        var selector=val(a,"method");var target=(AnnotationNode)val(a,"at");
        return selector instanceof List<?> methods && methods.equals(List.of(n+typ)) && i!=null&&
          ("L"+i.owner+";"+i.name+i.desc).equals(val(target,"target"))&&Integer.valueOf(0).equals(val(a,"require"));
    }
    public static void main(String[] args)throws Exception{
        // Dependency order: mod, patched game, vanilla SRG, Forge universal.
        if(args.length!=4)throw new IllegalArgumentException("modJar patchedServer vanillaServerSRG forgeUniversal");
        for(var a:args)jars.add(new JarFile(a));
        var manager=cls("net/minecraft/server/level/ServerPlayerGameMode");
        var destroy=method(manager,"m_9280_","(L"+POS+";)Z");var calls=inv(destroy);
        int fire=index(calls,"net/minecraftforge/common/ForgeHooks","onBlockBreakEvent"),drop=index(calls,BLOCK,"m_6240_");
        ck("Forge native break event precedes playerDestroy",fire>=0&&drop>fire);
        ck("exactly one stock playerDestroy callsite",calls.stream().filter(c->c.owner.equals(BLOCK)&&c.name.equals("m_6240_")).count()==1);
        var actualDrop=calls.get(drop); var mm=cls("igs/skillwork/forge120/mixin/ManagerBreak");var srg=method(mm,"skillwork$srg",null);
        ck("reobfuscated manager redirect matches actual SRG owner, selector and descriptor",matches(srg,destroy.name,destroy.desc,actualDrop));
        var named=method(mm,"skillwork$named",null);
        ck("manager namespace pair requires exactly one of its redirects",val(ann(srg,"Group"),"name").equals(val(ann(named,"Group"),"name"))&&
            Integer.valueOf(1).equals(val(ann(srg,"Group"),"min"))&&Integer.valueOf(1).equals(val(ann(srg,"Group"),"max")));
        var b=cls(BLOCK);
        var pop=method(b,"m_152440_","(L"+LEVEL+";Ljava/util/function/Supplier;Lnet/minecraft/world/item/ItemStack;)V");
        var pi=inv(pop);int add=index(pi,LEVEL,"m_7967_");ck("exact stock loot helper has unique level insertion after supplier",index(pi,"java/util/function/Supplier","get")>=0&&add>index(pi,"java/util/function/Supplier","get")&&pi.stream().filter(i->i.owner.equals(LEVEL)&&i.name.equals("m_7967_")).count()==1);
        var dr=method(cls("igs/skillwork/forge120/mixin/StockDrop"),"skillwork$srg",null);
        ck("reobfuscated stock loot redirect resolves before registration result",matches(dr,pop.name,pop.desc,pi.get(add))&&pi.get(add).desc.endsWith(")Z"));
        ck("actual stock Forge loot helper guards restoring block snapshots",java.util.Arrays.stream(pop.instructions.toArray()).anyMatch(a->a instanceof FieldInsnNode f&&f.owner.equals(LEVEL)&&f.name.equals("restoringBlockSnapshots")));
        var ch=method(cls("net/minecraft/world/level/chunk/LevelChunk"),"m_6978_","(L"+POS+";Lnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;");
        ck("full chunk write injector targets the exact patched SRG method",((List<?>)val(ann(method(cls("igs/skillwork/forge120/mixin/ChunkWrites"),"skillwork$writing",null),"Inject"),"method")).contains(ch.name+ch.desc));
        var load=cls("net/minecraftforge/event/level/ChunkEvent$Load");var isNew=method(load,"isNewChunk","()Z");
        ck("actual 47.4.23 chunk load event returns its stored boolean",method(load,"<init>","(Lnet/minecraft/world/level/chunk/ChunkAccess;Z)V")!=null&&
            Arrays.stream(isNew.instructions.toArray()).anyMatch(a->a instanceof FieldInsnNode f&&f.desc.equals("Z")&&f.getOpcode()==Opcodes.GETFIELD));
        var clsForge=cls("igs/skillwork/ForgeSkillwork");var loadCalls=inv(method(clsForge,"chunk",null));
        ck("product chunk listener consumes native isNewChunk, not unconditional trust",index(loadCalls,load.name,"isNewChunk")!=-1&&index(loadCalls,"igs/skillwork/ForgeSiteTrust","loaded")>index(loadCalls,load.name,"isNewChunk"));
        var finish=inv(method(cls("igs/skillwork/ForgeTimber"),"finish",null));ck("finish verifies item actor and provenance before dispatch",index(finish,"igs/skillwork/ForgeTimber","player")>=0&&index(finish,"igs/skillwork/ForgeTimber","clean")>=0&&index(finish,"igs/skillwork/ForgeSkillwork","offer")>index(finish,"igs/skillwork/ForgeTimber","clean"));
        var send=inv(method(clsForge,"offer",null));ck("Forge award uses the real shared worker with the position receipt",index(send,"igs/skillwork/ForgeTimberCredit","award")>=0&&index(send,"igs/skillwork/AwardWorker","submit")>index(send,"igs/skillwork/ForgeTimberCredit","award"));
    }
}
