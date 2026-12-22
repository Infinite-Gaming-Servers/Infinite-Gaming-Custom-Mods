// SPDX-License-Identifier: GPL-3.0-only
import java.util.*;
import java.util.jar.JarFile;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/** Inspects real bootstrap/game bytecode; never constructs a world or simulates an applied Mixin. */
public final class OriginHooks119 {
    static List<JarFile> jars=new ArrayList<>();
    static final String C="net/minecraft/world/level/chunk/",L="net/minecraft/server/level/",F="net/minecraft/world/level/levelgen/feature/",M="igs/skillwork/legacy119/mixin/";
    static final String setter="(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;";
    static ClassNode cls(String name)throws Exception{
        for(var j:jars){var e=j.getJarEntry(name+".class");if(e==null)continue;try(var in=j.getInputStream(e)){var c=new ClassNode();new ClassReader(in).accept(c,0);return c;}}
        throw new AssertionError(name);
    }
    static MethodNode meth(String owner,String name,String d)throws Exception{
        return cls(owner).methods.stream().filter(x->x.name.equals(name)&&(d==null||x.desc.equals(d))).findFirst().orElseThrow(()->new AssertionError(owner+"."+name));
    }
    static List<MethodInsnNode> calls(MethodNode m){List<MethodInsnNode> r=new ArrayList<>();for(var a:m.instructions)if(a instanceof MethodInsnNode i)r.add(i);return r;}
    static List<MethodInsnNode> targets(MethodNode m,String o,String n){return calls(m).stream().filter(x->x.owner.equals(o)&&x.name.equals(n)).toList();}
    static MethodInsnNode one(MethodNode m,String o,String n){var l=targets(m,o,n);if(l.size()!=1)throw new AssertionError(m.name+" "+o+"."+n+" count="+l.size());return l.get(0);}
    static int count;static void ck(String s,boolean b){if(!b)throw new AssertionError(s);System.out.println("PASS ABI119 "+(++count)+" "+s);}
    static AnnotationNode annotation(MethodNode m,String suffix){var a=new ArrayList<AnnotationNode>();if(m.visibleAnnotations!=null)a.addAll(m.visibleAnnotations);if(m.invisibleAnnotations!=null)a.addAll(m.invisibleAnnotations);return a.stream().filter(x->x.desc.endsWith("/"+suffix+";")).findFirst().orElseThrow();}
    static Object val(AnnotationNode a,String k){for(int i=0;i<a.values.size();i+=2)if(a.values.get(i).equals(k))return a.values.get(i+1);return null;}
    static boolean redirect(MethodNode hook,MethodNode method,MethodInsnNode target){
        var rec=annotation(hook,"Redirect");var at=(AnnotationNode)val(rec,"at");var sels=(List<?>)val(rec,"method");
        return (sels.contains(method.name)||sels.contains(method.name+method.desc))&&("L"+target.owner+";"+target.name+target.desc).equals(val(at,"target"));
    }
    static boolean hasInsn(MethodNode m,int op){for(var a:m.instructions)if(a.getOpcode()==op)return true;return false;}
    static boolean inject(MethodNode hook,MethodNode m,String at){var a=annotation(hook,"Inject");var ats=(List<?>)val(a,"at");
        return ((List<?>)val(a,"method")).contains(m.name+m.desc)&&ats.stream().anyMatch(x->at.equals(val((AnnotationNode)x,"value")));}
    public static void main(String[] args)throws Exception{
        if(args.length!=4)throw new IllegalArgumentException("modJar patchedServer vanillaSRG forgeUniversal");
        for(String arg:args)jars.add(new JarFile(arg));
        String load="net/minecraftforge/event/level/ChunkEvent$Load";
        ck("43.5.2 chunk load has no generation flag",cls(load).methods.stream().noneMatch(m->m.name.equals("isNewChunk"))&&meth(load,"<init>","(L"+C+"ChunkAccess;)V")!=null);
        String map=L+"ChunkMap";String empty="m_214961_";var all=cls(map).methods;
        ck("load failure can create an empty proto: not provenance",one(meth(map,"m_214901_",null),map,empty)!=null);
        ck("independent normal missing-data path can create an empty proto as well",all.stream().anyMatch(m->!m.name.equals("m_214901_")&&!targets(m,map,empty).isEmpty()));
        var decor=meth(C+"ChunkStatus","m_223313_",null);var place=one(decor,C+"ChunkGenerator","m_213609_");
        ck("decoration passes a genuine WorldGenRegion to the native generator",calls(decor).indexOf(one(decor,L+"WorldGenRegion","<init>"))<calls(decor).indexOf(place));
        ck("packaged decoration redirect points to the exact stock call",redirect(meth(M+"DecorationCall","sw119$srg",null),decor,place));
        var configured=meth(F+"ConfiguredFeature","m_224953_",null);var feature=one(configured,F+"Feature","m_225028_");
        ck("packaged configured feature redirect observes native boolean success",feature.desc.endsWith(")Z")&&redirect(meth(M+"ConfiguredTreeCall","sw119$srg",null),configured,feature));
        var trunk=meth(F+"trunkplacers/TrunkPlacer","m_226175_",null);var accept=one(trunk,"java/util/function/BiConsumer","accept");
        int accepted=calls(trunk).indexOf(accept);
        ck("native validity test precedes provider calculation and trunk write",calls(trunk).indexOf(one(trunk,F+"trunkplacers/TrunkPlacer","m_213554_"))<calls(trunk).indexOf(one(trunk,F+"stateproviders/BlockStateProvider","m_213972_"))&&calls(trunk).indexOf(one(trunk,F+"stateproviders/BlockStateProvider","m_213972_"))<accepted);
        ck("packaged stock trunk redirect wraps the transformed planned state",calls(trunk).indexOf(one(trunk,"java/util/function/Function","apply"))<accepted&&redirect(meth(M+"TrunkWriteCall","sw119$stockTrunk",null),trunk,accept));
        var w=meth(L+"WorldGenRegion","m_6933_",null);ck("stock region mutates resolved chunk via exact blockstate setter",one(w,C+"ChunkAccess","m_6978_").desc.equals(setter));
        var pw=meth(C+"ProtoChunk","m_6978_",setter);ck("stock proto writes section and returns a BlockState",calls(pw).stream().anyMatch(x->x.owner.equals(C+"LevelChunkSection")&&x.desc.endsWith(")Lnet/minecraft/world/level/block/state/BlockState;"))&&hasInsn(pw,Opcodes.ARETURN));
        ck("packaged proto hooks target both entry and actual returns",inject(meth(M+"ProtoProvenance","sw119$before",null),pw,"HEAD")&&inject(meth(M+"ProtoProvenance","sw119$after",null),pw,"RETURN"));
        var promote=meth(C+"LevelChunk","<init>","(L"+L+"ServerLevel;L"+C+"ProtoChunk;L"+C+"LevelChunk$PostLoadProcessor;)V");
        ck("only native proto-promoting constructor is observed",inject(meth(M+"FullProvenance","sw119$promoted",null),promote,"RETURN"));
        var disk=meth(C+"storage/ChunkSerializer","m_188230_",null);ck("disk full-chunk constructor cannot copy a proto witness",targets(disk,C+"LevelChunk","<init>").stream().anyMatch(x->!x.desc.equals(promote.desc))&&targets(disk,C+"LevelChunk","<init>").stream().noneMatch(x->x.desc.equals(promote.desc)));
        var fw=meth(C+"LevelChunk","m_6978_",setter);ck("packaged full-chunk invalidation is at entry, not filtered by material",inject(meth(M+"FullProvenance","sw119$invalidate",null),fw,"HEAD"));
        var product=jars.get(0);ck("read-only version omits ledger writer and paid break hooks",product.getJarEntry("igs/skillwork/legacy119/CommittedRead.class")!=null&&product.stream().noneMatch(e->e.getName().contains("AwardWorker")||e.getName().contains("XpStore")||e.getName().contains("ManagerBreak")));
    }
}
