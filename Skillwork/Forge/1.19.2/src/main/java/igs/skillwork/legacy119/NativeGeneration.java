// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.legacy119;

import java.util.*;
import java.util.function.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.feature.*;
import net.minecraft.world.level.levelgen.feature.configurations.*;
import net.minecraft.world.level.levelgen.feature.stateproviders.SimpleStateProvider;
import net.minecraft.world.level.levelgen.feature.trunkplacers.StraightTrunkPlacer;

/** Witnesses only the center protochunk of genuine FEATURES decoration, not pre-existing or loaded logs. */
public final class NativeGeneration {
    public static final boolean ENABLED="1".equals(System.getenv("SKILLWORK_FORGE119_ORIGIN"));
    private static final int MAX_TREE=192,MAX_DECORATION=2048;
    private static final class Batch {
        final ChunkGenerator gen;final WorldGenRegion w;final ProtoChunk c;
        final List<SiteEvidence.Ticket> done=new ArrayList<>();Tree tree;
        boolean closed;
        Batch(ChunkGenerator g,WorldGenRegion w,ProtoChunk c){gen=g;this.w=w;this.c=c;}
    }
    private static final class Tree {
        final TreeConfiguration config;final SiteEvidence.Species species;
        final List<SiteEvidence.Ticket> offered=new ArrayList<>();
        Tree(TreeConfiguration config,SiteEvidence.Species species){this.config=config;this.species=species;}
    }
    private record Write(ProtoChunk chunk,BlockPos pos,BlockState expected,SiteEvidence.Ticket ticket){}
    private static final ThreadLocal<Batch> BATCH=new ThreadLocal<>();
    private static final ThreadLocal<Write> WRITE=new ThreadLocal<>();
    public static void decorate(ChunkGenerator generator,WorldGenLevel region,ChunkAccess center,Runnable nativeCall){
        if(!ENABLED||generator.getClass()!=NoiseBasedChunkGenerator.class||region.getClass()!=WorldGenRegion.class
          ||center.getClass()!=ProtoChunk.class||!center.getPos().equals(((WorldGenRegion)region).getCenter())){nativeCall.run();return;}
        var parent=BATCH.get();
        if(parent!=null){parent.closed=true;nativeCall.run();return;}
        var batch=new Batch(generator,(WorldGenRegion)region,(ProtoChunk)center);BATCH.set(batch);boolean ok=false;
        try{nativeCall.run();ok=true;}
        finally{
            BATCH.remove();WRITE.remove();
            for(var t:batch.done)t.owner.finish(t,ok&&!batch.closed);
        }
    }
    public static boolean feature(ConfiguredFeature<?,?> source,Feature<?> feature,FeatureConfiguration config,
                                  WorldGenLevel region,ChunkGenerator gen,BooleanSupplier original){
        var a=BATCH.get();
        if(a==null||a.closed||a.w!=region||a.gen!=gen)return original.getAsBoolean();
        // Ordinary configured selectors may nest. A second configured feature while our exact tree is running is ambiguous.
        if(a.tree!=null){a.closed=true;return original.getAsBoolean();}
        if(feature!=Feature.TREE||!(config instanceof TreeConfiguration c)||c.trunkPlacer.getClass()!=StraightTrunkPlacer.class
          ||c.trunkProvider.getClass()!=SimpleStateProvider.class)return original.getAsBoolean();
        var name=a.w.registryAccess().registryOrThrow(Registry.CONFIGURED_FEATURE_REGISTRY).getKey(source);
        if(name==null)return original.getAsBoolean();
        var species=switch(name.toString()){case "minecraft:oak" -> SiteEvidence.Species.OAK;case "minecraft:birch" -> SiteEvidence.Species.BIRCH;default -> null;};
        if(species==null)return original.getAsBoolean();
        var tree=new Tree(c,species);a.tree=tree;boolean ok=false;
        try{ok=original.getAsBoolean();return ok;}
        finally{
            a.tree=null;
            if(ok&&!a.closed&&a.done.size()+tree.offered.size()<=MAX_DECORATION)a.done.addAll(tree.offered);
            else for(var t:tree.offered)t.owner.finish(t,false);
        }
    }
    public static void trunk(Object placer,LevelSimulatedReader reader,BiConsumer<BlockPos,BlockState> writer,TreeConfiguration config,BlockPos requested,
                             BlockPos pos,BlockState planned,Runnable original){
        var a=BATCH.get();var nested=WRITE.get();
        if(nested!=null){nested.ticket.owner.invalidate(nested.ticket.pos);original.run();return;}
        if(a==null||a.closed||a.tree==null||a.w!=reader||a.tree.config!=config||placer!=config.trunkPlacer||!requested.equals(pos)
          ||!a.c.getPos().equals(new ChunkPos(pos))||a.c.getBlockState(pos)!=Blocks.AIR.defaultBlockState()||
          planned!=(a.tree.species==SiteEvidence.Species.OAK?Blocks.OAK_LOG:Blocks.BIRCH_LOG).defaultBlockState()){
            original.run();return;
        }
        // Restrict to the known center chunk without resolving or loading a neighbor.
        if(a.w.getChunk(a.c.getPos().x,a.c.getPos().z,ChunkStatus.EMPTY,false)!=a.c||a.tree.offered.size()>=MAX_TREE){original.run();return;}
        var trace=((NativeSites)a.c).skillwork$sites();var t=trace.reserve(pos.asLong(),a.tree.species);
        if(t==null){original.run();return;}
        var w=new Write(a.c,pos.immutable(),planned,t);WRITE.set(w);boolean ok=false;
        try{original.run();ok=true;}
        finally{
            WRITE.remove();if(ok&&a.c.getBlockState(pos)==planned)a.tree.offered.add(t);else trace.finish(t,false);
        }
    }
    public static void before(ProtoChunk chunk,BlockPos x,BlockState next){
        var current=WRITE.get();var expected=current!=null&&current.chunk==chunk&&current.pos.equals(x)&&current.expected==next?current.ticket:null;
        ((NativeSites)chunk).skillwork$sites().before(x.asLong(),expected);
    }
    public static void returned(ProtoChunk chunk,BlockPos x,BlockState next,BlockState previous){
        var w=WRITE.get();if(w!=null&&w.chunk==chunk&&w.pos.equals(x))
            ((NativeSites)chunk).skillwork$sites().returned(w.ticket,previous==Blocks.AIR.defaultBlockState()&&next==w.expected&&chunk.getBlockState(x)==next);
        else ((NativeSites)chunk).skillwork$sites().invalidate(x.asLong());
    }
    private NativeGeneration(){}
}
