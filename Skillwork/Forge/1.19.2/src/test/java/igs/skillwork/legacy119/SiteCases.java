// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.legacy119;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.core.BlockPos;
import net.minecraft.data.BuiltinRegistries;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.levelgen.feature.trunkplacers.StraightTrunkPlacer;

/** A detached vanilla ProtoChunk and the exact candidate state machine. No Forge world or user is started. */
public final class SiteCases {
    static int n;
    static void ck(String name,boolean b){if(!b)throw new AssertionError(name);System.out.println("PASS ORIGIN119 "+(++n)+" "+name);}
    static SiteEvidence.Ticket ready(SiteEvidence a,long p,SiteEvidence.Species s){
        var t=a.reserve(p,s);a.before(p,t);a.returned(t,true);return t;
    }
    public static void main(String[] args){
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
        var center=new ChunkPos(-4,6);var chunk=new ProtoChunk(center,UpgradeData.EMPTY,LevelHeightAccessor.create(-64,384),BuiltinRegistries.BIOME,null);
        var pos=new BlockPos(-61,73,99);var neighbor=pos.east();var trace=new SiteEvidence();long x=pos.asLong(),y=neighbor.asLong();var O=SiteEvidence.Species.OAK;var B=SiteEvidence.Species.BIRCH;
        ck("empty proto has no source evidence",trace.inspect(x)==null&&chunk.getBlockState(pos).isAir());
        ck("actual stock oak/birch configurations use straight native trunk implementation",
            net.minecraft.data.worldgen.features.TreeFeatures.OAK.value().config().trunkPlacer.getClass()==StraightTrunkPlacer.class&&
            net.minecraft.data.worldgen.features.TreeFeatures.BIRCH.value().config().trunkPlacer.getClass()==StraightTrunkPlacer.class);
        var t=trace.reserve(x,O);ck("declaring an expected log is not proof",trace.inspect(x)==null);
        trace.before(x,t);var oak=Blocks.OAK_LOG.defaultBlockState();var before=chunk.setBlockState(pos,oak,false);
        ck("genuine 1.19.2 proto mutation returns prior vanilla air and contains stock oak",before==Blocks.AIR.defaultBlockState()&&chunk.getBlockState(pos)==oak);
        trace.returned(t,before==Blocks.AIR.defaultBlockState()&&chunk.getBlockState(pos)==oak);
        ck("a returned voxel write remains provisional until feature and decoration confirm",trace.inspect(x)==null);
        trace.finish(t,true);ck("accepted same-cell record identifies oak only",trace.inspect(x)==O&&trace.inspect(y)==null);
        var v=ready(trace,y,B);trace.finish(v,false);ck("aborted tree never promotes birch",trace.inspect(y)==null);
        var miss=trace.reserve(y,B);trace.before(y,miss);trace.returned(miss,false);trace.finish(miss,true);ck("wrong old state refused even after feature success",trace.inspect(y)==null);
        var foreign=new SiteEvidence();var a=ready(trace,y,B);foreign.finish(a,true);ck("cross-proto token cannot certify another chunk",foreign.inspect(y)==null&&trace.inspect(y)==null);
        trace.before(y,null);trace.finish(a,true);ck("intervening external write invalidates unconfirmed ticket",trace.inspect(y)==null);
        var twice=trace.reserve(y,B);trace.before(y,twice);trace.before(y,twice);trace.returned(twice,true);trace.finish(twice,true);ck("second write during one trunk callback is denied",trace.inspect(y)==null);
        var b=ready(trace,y,B);trace.finish(b,true);var full=trace.promote();
        ck("one-time in-memory promotion transfers only exact confirmed species",full.inspect(x)==O&&full.inspect(y)==B&&trace.inspect(x)==null);
        ck("re-promoting same proto cannot duplicate proof",trace.promote().inspect(x)==null);
        trace.invalidate(y);ck("late write from pre-promotion proto invalidates transferred coordinate",full.inspect(y)==null&&full.inspect(x)==O);
        var afterHead=new SiteEvidence();var head=ready(afterHead,x,B);afterHead.finish(head,true);var headFull=afterHead.promote();
        afterHead.before(x,null);ck("old proto entering another write immediately retires promoted witness even if mutation throws",headFull.inspect(x)==null);
        full.invalidate(x);ck("identical full-chunk replacement invalidates source before mutation",full.inspect(x)==null);
        var late=ready(foreign,x,B);var moved=foreign.promote();foreign.finish(late,true);ck("pending write finishing after promotion cannot acquire credit",moved.inspect(x)==null);
        ck("reloaded or unrelated full chunk defaults unknown",new SiteEvidence().inspect(y)==null);
        var cap=new SiteEvidence();for(int i=0;i<2048;i++){var tmp=ready(cap,i,O);cap.finish(tmp,true);}
        ck("last admitted bounded slot can carry a valid witness",cap.inspect(2047)==O);
        ck("next distinct position closes the entire saturated chunk",cap.reserve(2048,B)==null&&cap.inspect(0)==null&&cap.promote().inspect(2047)==null);
        var shut=new SiteEvidence();var st=ready(shut,x,O);shut.finish(st,true);shut.close();ck("unloaded source cannot be reopened by a new declaration",shut.reserve(y,B)==null&&shut.inspect(x)==null);
        System.out.println("ORIGIN119 TOTAL "+n);
    }
}
