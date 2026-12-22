package com.infinitegamingservers.prism;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/** Stock scheduler initial cold-biome snowfall only. No actor guess, general change capture, or inverse. */
public final class SnowFormAudit {
    private static final ThreadLocal<Sample> current=new ThreadLocal<>();
    private static SnowFormAudit live;
    private final MinecraftServer server;
    private final MariaSnowFormWriter writer;
    private SnowFormAudit(MinecraftServer s,MariaSnowFormWriter w){server=s;writer=w;}
    static void start(MinecraftServer s){var w=MariaSnowFormWriter.configured();if(w!=null)live=new SnowFormAudit(s,w);}
    static void stop(MinecraftServer s){if(live!=null&&live.server==s){var a=live;live=null;a.writer.close();}}
    public static Sample selected(ServerLevel level,BlockPos column){
        var a=live;if(a==null||current.get()!=null||!a.server.isSameThread()||level.getServer()!=a.server)return null;
        try{
            var sky=level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING,column);
            var pos=sky;
            if(!level.isInWorldBounds(pos)||!level.hasChunkAt(pos)||!level.getBiome(sky).is(Biomes.SNOWY_PLAINS)
                ||level.getBlockState(pos)!=Blocks.AIR.defaultBlockState()||!level.getFluidState(pos).isEmpty()||!level.isRaining()
                ||level.getBlockEntity(pos)!=null)return null;
            var p=new Sample(a,level,pos.immutable());current.set(p);return p;
        }catch(RuntimeException doubtful){return null;}
    }
    public static Sample beforeSnow(ServerLevel level,BlockPos pos,BlockState newState){
        var s=current.get();
        if(s==null||s.written||level!=s.level||!s.at.equals(pos)||newState!=Blocks.SNOW.defaultBlockState())return null;
        try{
            return level.hasChunkAt(pos)&&level.getBlockState(pos)==Blocks.AIR.defaultBlockState()
                &&level.getFluidState(pos).isEmpty() && level.isRaining()&&level.getBiome(pos).is(Biomes.SNOWY_PLAINS)?s:null;
        }catch(RuntimeException doubtful){return null;}
    }
    public static void afterSnow(Sample s,boolean confirmed){
        if(s==null||current.get()!=s||!confirmed)return;
        try{s.written=oneLayer(s);}catch(RuntimeException doubtful){s.audit.writer.recordGap();}
    }
    public static void ended(Sample s,boolean normal){
        if(s==null||current.get()!=s)return;
        current.remove();
        try{
            if(normal&&s.written&&s.audit==live&&oneLayer(s))
                s.audit.writer.observe(new MariaSnowFormWriter.Event(System.currentTimeMillis(),
                    s.level.dimension().location().toString(),s.at.getX(),s.at.getY(),s.at.getZ(),"minecraft:snowy_plains"));
        }catch(RuntimeException doubtful){s.audit.writer.recordGap();}
    }
    private static boolean oneLayer(Sample s){
        return s.level.hasChunkAt(s.at)&&s.level.getBlockState(s.at)==Blocks.SNOW.defaultBlockState()
            &&s.level.getFluidState(s.at).isEmpty()&&s.level.getBiome(s.at).is(Biomes.SNOWY_PLAINS);
    }
    public static final class Sample{
        private final SnowFormAudit audit;private final ServerLevel level;private final BlockPos at;private boolean written;
        private Sample(SnowFormAudit a,ServerLevel l,BlockPos at){audit=a;level=l;this.at=at;}
    }
}
