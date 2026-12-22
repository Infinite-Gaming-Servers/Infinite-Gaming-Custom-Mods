package com.infinitegamingservers.prism;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Narrow stock snow-layer fade: metadata only, no actor or inverse. */
public final class SnowFadeAudit {
    private static final ThreadLocal<Sample> current=new ThreadLocal<>();
    private static SnowFadeAudit live;
    private final MinecraftServer server;
    private final MariaSnowWriter writer;
    private SnowFadeAudit(MinecraftServer s,MariaSnowWriter w){server=s;writer=w;}
    static void start(MinecraftServer s){var w=MariaSnowWriter.configured();if(w!=null)live=new SnowFadeAudit(s,w);}
    static void stop(MinecraftServer s){if(live!=null&&live.server==s){var a=live;live=null;a.writer.close();}}
    public static Sample selected(BlockState type,ServerLevel l,BlockPos at){
        var a=live;if(a==null||current.get()!=null)return null;
        try{
            if(!type.is(Blocks.SNOW)||!a.server.isSameThread()||l.getServer()!=a.server||!l.isInWorldBounds(at)
                ||!l.hasChunkAt(at)||l.getBlockState(at)!=type||l.getBrightness(LightLayer.BLOCK,at)<=11)return null;
            int layers=type.getValue(SnowLayerBlock.LAYERS);
            if(layers<1||layers>8)return null;
            var s=new Sample(a,l,at.immutable(),type,layers);
            current.set(s);return s;
        }catch(RuntimeException doubtful){return null;}
    }
    public static Sample beforeRemove(Object snow,ServerLevel l,BlockPos pos,boolean moved){
        var s=current.get();if(s==null||s.removed||snow!=Blocks.SNOW||moved||l!=s.level||!s.at.equals(pos))return null;
        try{return l.hasChunkAt(pos)&&l.getBlockState(pos)==s.before&&l.getBrightness(LightLayer.BLOCK,pos)>11?s:null;}
        catch(RuntimeException doubtful){return null;}
    }
    public static void afterRemove(Sample s,boolean confirmed){
        if(s==null||current.get()!=s||!confirmed)return;
        try{s.removed=gone(s);}catch(RuntimeException doubtful){s.audit.writer.recordGap();}
    }
    public static void ended(Sample s,boolean ok){
        if(s==null||current.get()!=s)return;
        current.remove();
        try{
            if(ok&&s.removed&&s.audit==live&&gone(s))s.audit.writer.observe(new MariaSnowWriter.Event(System.currentTimeMillis(),
                s.level.dimension().location().toString(),s.at.getX(),s.at.getY(),s.at.getZ(),s.layers));
        }catch(RuntimeException doubtful){s.audit.writer.recordGap();}
    }
    private static boolean gone(Sample s){return s.level.hasChunkAt(s.at)&&s.level.getBlockState(s.at)==Blocks.AIR.defaultBlockState()
        &&s.level.getFluidState(s.at).isEmpty();}
    public static final class Sample{
        private final SnowFadeAudit audit;private final ServerLevel level;private final BlockPos at;
        private final BlockState before;private final int layers;private boolean removed;
        private Sample(SnowFadeAudit a,ServerLevel l,BlockPos at,BlockState b,int layers){
            this.audit=a;this.level=l;this.at=at;this.before=b;this.layers=layers;
        }
    }
}
