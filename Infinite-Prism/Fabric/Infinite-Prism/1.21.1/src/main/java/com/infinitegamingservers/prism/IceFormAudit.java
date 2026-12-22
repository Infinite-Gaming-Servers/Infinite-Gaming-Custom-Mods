package com.infinitegamingservers.prism;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/** Stock scheduler cold-biome water freeze only. No actor guess, general change capture, or inverse. */
public final class IceFormAudit {
    private static final ThreadLocal<Sample> current=new ThreadLocal<>();
    private static IceFormAudit live;
    private final MinecraftServer server;
    private final MariaIceWriter writer;
    private IceFormAudit(MinecraftServer s,MariaIceWriter w){server=s;writer=w;}
    static void start(MinecraftServer s){var w=MariaIceWriter.configured();if(w!=null)live=new IceFormAudit(s,w);}
    static void stop(MinecraftServer s){if(live!=null&&live.server==s){var a=live;live=null;a.writer.close();}}
    public static Sample selected(ServerLevel level,BlockPos column){
        var a=live;if(a==null||current.get()!=null||!a.server.isSameThread()||level.getServer()!=a.server)return null;
        try{
            var sky=level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING,column);
            var pos=sky.below();
            if(!level.isInWorldBounds(pos)||!level.hasChunkAt(pos)||!level.getBiome(sky).is(Biomes.SNOWY_PLAINS)
                ||level.getBlockState(pos)!=Blocks.WATER.defaultBlockState()||!level.getFluidState(pos).isSource()
                ||level.getBlockEntity(pos)!=null)return null;
            var p=new Sample(a,level,pos.immutable());current.set(p);return p;
        }catch(RuntimeException doubtful){return null;}
    }
    public static Sample beforeIce(ServerLevel level,BlockPos pos,BlockState newState){
        var s=current.get();
        if(s==null||s.written||level!=s.level||!s.at.equals(pos)||newState!=Blocks.ICE.defaultBlockState())return null;
        try{
            return level.hasChunkAt(pos)&&level.getBlockState(pos)==Blocks.WATER.defaultBlockState()
                &&level.getFluidState(pos).isSource()&&level.getBiome(pos.above()).is(Biomes.SNOWY_PLAINS)?s:null;
        }catch(RuntimeException doubtful){return null;}
    }
    public static void afterIce(Sample s,boolean confirmed){
        if(s==null||current.get()!=s||!confirmed)return;
        try{s.written=frozen(s);}catch(RuntimeException doubtful){s.audit.writer.recordGap();}
    }
    public static void ended(Sample s,boolean normal){
        if(s==null||current.get()!=s)return;
        current.remove();
        try{
            if(normal&&s.written&&s.audit==live&&frozen(s))
                s.audit.writer.observe(new MariaIceWriter.Event(System.currentTimeMillis(),
                    s.level.dimension().location().toString(),s.at.getX(),s.at.getY(),s.at.getZ(),"minecraft:snowy_plains"));
        }catch(RuntimeException doubtful){s.audit.writer.recordGap();}
    }
    private static boolean frozen(Sample s){
        return s.level.hasChunkAt(s.at)&&s.level.getBlockState(s.at)==Blocks.ICE.defaultBlockState()
            &&s.level.getFluidState(s.at).isEmpty()&&s.level.getBiome(s.at.above()).is(Biomes.SNOWY_PLAINS);
    }
    public static final class Sample{
        private final IceFormAudit audit;private final ServerLevel level;private final BlockPos at;private boolean written;
        private Sample(IceFormAudit a,ServerLevel l,BlockPos at){audit=a;level=l;this.at=at;}
    }
}
