package com.infinitegamingservers.prism;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Only the stock scheduler's chosen crop and its own successful native setter can produce metadata. */
public final class CropGrowthAudit {
    private static final ThreadLocal<Sample> current=new ThreadLocal<>();
    private static CropGrowthAudit live;
    private final MinecraftServer server;
    private final MariaGrowthWriter writer;
    private CropGrowthAudit(MinecraftServer s,MariaGrowthWriter w){server=s;writer=w;}
    static void start(MinecraftServer s){var w=MariaGrowthWriter.configured();if(w!=null)live=new CropGrowthAudit(s,w);}
    static void stop(MinecraftServer s){if(live!=null&&live.server==s){var a=live;live=null;a.writer.close();}}
    public static Sample startTick(BlockState selected,ServerLevel l,BlockPos at){
        var a=live;if(a==null||current.get()!=null)return null;
        try{
            if(!a.server.isSameThread()||l.getServer()!=a.server||!l.isInWorldBounds(at)||!l.hasChunkAt(at)
                ||l.getBlockState(at)!=selected)return null;
            var crop=selected.is(Blocks.WHEAT)?MariaGrowthWriter.Crop.WHEAT:
                selected.is(Blocks.CARROTS)?MariaGrowthWriter.Crop.CARROTS:
                selected.is(Blocks.POTATOES)?MariaGrowthWriter.Crop.POTATOES:null;
            if(crop==null)return null;
            int age=selected.getValue(CropBlock.AGE);if(age<0||age>=7)return null;
            var sample=new Sample(a,l,at.immutable(),selected,selected.setValue(CropBlock.AGE,age+1),crop,age);
            current.set(sample);return sample;
        }catch(RuntimeException uncertain){return null;}
    }
    public static Sample beforeWrite(Object crop,ServerLevel l,BlockPos at,BlockState update){
        var s=current.get();
        return s!=null&&!s.written&&l==s.level&&s.at.equals(at)&&s.before.getBlock()==crop&&s.expected==update
            &&l.getBlockState(at)==s.before?s:null;
    }
    public static void afterWrite(Sample s,boolean result){
        if(s!=null&&current.get()==s&&result&&s.level.getBlockState(s.at)==s.expected)s.written=true;
    }
    public static void endTick(Sample s,boolean normal){
        if(s==null||current.get()!=s)return;
        current.remove();
        try{
            if(normal&&s.written&&s.audit==live&&s.level.hasChunkAt(s.at)&&s.level.getBlockState(s.at)==s.expected)
                s.audit.writer.observe(new MariaGrowthWriter.Event(System.currentTimeMillis(),
                    s.level.dimension().location().toString(),s.at.getX(),s.at.getY(),s.at.getZ(),s.crop,s.age,s.age+1));
        }catch(RuntimeException uncertain){s.audit.writer.recordGap();}
    }
    public static final class Sample {
        private final CropGrowthAudit audit;private final ServerLevel level;private final BlockPos at;
        private final BlockState before,expected;private final MariaGrowthWriter.Crop crop;private final int age;
        private boolean written;
        private Sample(CropGrowthAudit a,ServerLevel l,BlockPos p,BlockState before,BlockState expected,MariaGrowthWriter.Crop crop,int age){
            this.audit=a;this.level=l;this.at=p;this.before=before;this.expected=expected;this.crop=crop;this.age=age;
        }
    }
}
