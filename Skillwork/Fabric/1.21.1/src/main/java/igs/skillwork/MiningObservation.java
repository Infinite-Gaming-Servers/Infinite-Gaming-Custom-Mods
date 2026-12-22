// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

import java.util.function.BooleanSupplier;
import net.minecraft.*;

/** Honest evidence from one native noncombat player break and exactly one accepted vanilla afterBreak drop stack. */
public final class MiningObservation {
    private static final ThreadLocal<Frame> current=new ThreadLocal<>();
    private static final class Lane {
        private static final java.util.Map<class_2248,Lane> ORES;
        static final Lane COAL, CHERRY=wood("cherry_log",105),OAK=wood("oak_log",70),BIRCH=wood("birch_log",90),
            ROOT=dig("rooted_dirt",60),DIRT=dig("dirt",40),ALLIUM=herb("allium",300),POPPY=herb("poppy",100),
            DANDELION=herb("dandelion",100),WHEAT=herb("wheat",50);
        final class_2248 block;final class_1792 tool,drop;final class_6862<class_2248> toolTag;
        final XpStore.Skill skill;final int xp,min,max;
        static {
            var ores=new java.util.IdentityHashMap<class_2248,Lane>();
            for(var o:GatheringCatalog.Ore.values()){
                var lane=new Lane(o.id(),"iron_pickaxe",o.drop,class_3481.field_33715,XpStore.Skill.MINING,o.xp,o.min,o.max);
                if(ores.put(lane.block,lane)!=null)throw new IllegalStateException("Invalid stock ore registry");
            }
            ORES=java.util.Map.copyOf(ores); COAL=ores.get(block("minecraft:coal_ore"));
        }
        private Lane(String id,String tool,String drop,class_6862<class_2248> tag,XpStore.Skill skill,int xp,int min,int max){
            this.block=block(id);this.tool=tool==null?null:item(tool);this.drop=item(drop);this.toolTag=tag;this.skill=skill;this.xp=xp;this.min=min;this.max=max;
        }
        static class_2248 block(String id){return class_7923.field_41175.method_10223(class_2960.method_60654(id));}
        static class_1792 item(String name){return class_7923.field_41178.method_10223(class_2960.method_60654("minecraft:"+name));}
        private static Lane wood(String n,int xp){return new Lane("minecraft:"+n,"iron_axe",n,class_3481.field_33713,XpStore.Skill.WOODCUTTING,xp,1,1);}
        private static Lane dig(String n,int xp){return new Lane("minecraft:"+n,"iron_shovel",n,class_3481.field_33716,XpStore.Skill.EXCAVATION,xp,1,1);}
        private static Lane herb(String n,int xp){return new Lane("minecraft:"+n,null,n,null,XpStore.Skill.HERBALISM,xp,1,1);}
    }
    private static Lane lane(class_2680 s){
        if(s==null)return null;
        var b=s.method_26204();
        var ore=Lane.ORES.get(b);if(ore!=null)return ore;
        if(MiningFabric.MORE_ENABLED){
            if(b==Lane.OAK.block)return Lane.OAK;
            if(b==Lane.BIRCH.block)return Lane.BIRCH;
            if(b==Lane.CHERRY.block)return Lane.CHERRY;
            if(b==Lane.ROOT.block)return Lane.ROOT;
        }
        if(Archaeology.ENABLED&&b==Lane.DIRT.block)return Lane.DIRT;
        if(!MiningFabric.HERBS_ENABLED)return null;
        if(b==Lane.ALLIUM.block)return Lane.ALLIUM;
        if(b==Lane.POPPY.block)return Lane.POPPY;
        if(b==Lane.DANDELION.block)return Lane.DANDELION;
        return b==Lane.WHEAT.block?Lane.WHEAT:null;
    }
    private static final class Frame {
        final class_3218 world; final class_3222 player; final class_2818 chunk; final class_2338 pos;
        final class_2680 source; final class_1799 tool; final Lane lane; final int wear,slot; final Object connection;
        class_1542 primary,offered;int offeredCount;
        int writes,stacks,seedStacks; boolean endedInAir,inVanillaDrop,invalid;
        Frame(class_3218 l,class_3222 p,class_2818 c,class_2338 x,class_2680 s,class_1799 t,Lane lane){
            world=l;player=p;chunk=c;pos=x.method_10062();source=s;tool=t;this.lane=lane;wear=t.method_7919();
            slot=p.method_31548().field_7545;connection=p.field_13987;
        }
    }
    public static boolean enabled(){return MiningFabric.ENABLED;}
    public static boolean tracked(class_2680 s){return lane(s)!=null;}
    // Use the registered stock items, not IDs from tool tags (custom axes can have non-stock wear).
    private static final java.util.Set<class_1792> STOCK_AXES=java.util.Set.of(
        Lane.item("wooden_axe"),Lane.item("stone_axe"),Lane.item("iron_axe"),
        Lane.item("golden_axe"),Lane.item("diamond_axe"),Lane.item("netherite_axe"));
    private static final java.util.Set<class_1792> STOCK_PICKS=java.util.Set.of(
        Lane.item("wooden_pickaxe"),Lane.item("stone_pickaxe"),Lane.item("iron_pickaxe"),
        Lane.item("golden_pickaxe"),Lane.item("diamond_pickaxe"),Lane.item("netherite_pickaxe"));
    public static boolean litTransition(class_2680 old,class_2680 next){
        return redstone(next)
            &&old.method_26204()==next.method_26204()&&old.method_28493(class_2741.field_12548)==next;
    }
    public static boolean redstone(class_2680 s){return s.method_26204()==RED||s.method_26204()==DEEP_RED;}
    private static final class_2248 RED=Lane.block("minecraft:redstone_ore"),DEEP_RED=Lane.block("minecraft:deepslate_redstone_ore");
    private static boolean stockTool(Lane lane,class_1799 tool,class_2680 state){
        if(lane.tool==null)return tool==class_1799.field_8037;
        boolean wood=lane.skill==XpStore.Skill.WOODCUTTING;
        boolean ore=lane.skill==XpStore.Skill.MINING;
        var expected=wood||ore?tool.method_7909():lane.tool;
        if(wood&&!STOCK_AXES.contains(expected)||ore&&!STOCK_PICKS.contains(expected))return false;
        var plain=new class_1799(expected);
        if(tool.method_7960()||tool.method_7909()!=expected||tool.method_7947()!=1
          ||tool.method_7936()!=plain.method_7936()||tool.method_7919()<0||tool.method_7919()>=plain.method_7936()||!state.method_26164(lane.toolTag)||(ore&&!tool.method_7951(state)))return false;
        plain.method_7974(tool.method_7919());
        return class_1799.method_31577(plain,tool);
    }
    static boolean nativeCoal(class_2680 state){return state.method_26204()==Lane.COAL.block;}
    static boolean plainCoalTool(class_1799 tool){
        if(!stockTool(Lane.COAL,tool,Lane.COAL.block.method_9564()))return false;
        var plain=new class_1799(Lane.COAL.tool);plain.method_7974(tool.method_7919());
        return class_1799.method_31577(plain,tool);
    }
    static boolean nativeDirt(class_2680 state){return state.method_26204()==Lane.DIRT.block;}
    static boolean plainDirtTool(class_1799 tool){return stockTool(Lane.DIRT,tool,Lane.DIRT.block.method_9564());}
    static class_2818 loadedChunk(class_3218 w,class_2338 x){return w.method_14178().method_21730(x.method_10263()>>4,x.method_10260()>>4);}
    private static Frame capture(class_3218 w,class_3222 p,class_2338 x){
        if(!MiningFabric.player(w,p)||!w.method_8505(p,x)||!p.method_56093(x,1d))return null;
        var c=loadedChunk(w,x);
        if(c==null||!((FreshChunk)c).skillwork$eligible(x.method_10063()))return null;
        var s=c.method_8320(x);var tool=p.method_6047();
        var lane=lane(s);
        if(lane==null||!stockTool(lane,tool,s)||(lane.tool!=null&&tool.method_7919()>=tool.method_7936()-1)
           ||(lane==Lane.WHEAT&&(!(lane.block instanceof class_2302 crop)||!crop.method_9825(s))))return null;
        return new Frame(w,p,c,x,s,tool,lane);
    }
    public static boolean observedBreak(class_3218 w,class_3222 p,class_2338 x,BooleanSupplier vanilla){
        if(!MiningFabric.ENABLED)return vanilla.getAsBoolean();
        var prior=current.get();
        if(prior!=null)prior.invalid=true; // Never let nested native work be attributed to the enclosing actor.
        var f=prior==null?capture(w,p,x):null;current.set(f);
        try {
            boolean broken=vanilla.getAsBoolean();
            if(broken&&f!=null&&!f.invalid&&f.writes==1&&f.endedInAir&&f.stacks==1
               &&MiningFabric.player(w,p)&&p.field_13987==f.connection
               &&p.method_31548().field_7545==f.slot&&p.method_6047()==f.tool&&f.tool.method_7919()==f.wear+(f.lane.tool==null?0:1)
               &&(f.lane.skill!=XpStore.Skill.MINING || f.primary==f.offered && f.primary!=null
                  &&ServerItemWitness.registered(w,f.primary)&&stockTool(f.lane,f.tool,f.source)
                  &&f.primary.method_6983().method_7947()==f.offeredCount&&validOreStack(f,f.primary.method_6983()))
               &&loadedChunk(w,x)==f.chunk&&((FreshChunk)f.chunk).skillwork$eligible(x.method_10063())
               &&w.method_8320(x).method_26215())
                if(f.lane==Lane.DIRT)MiningFabric.awardDirt(w,p,f.chunk,x,f.tool);
                else if(f.lane==Lane.COAL&&GigaDrill.SUPER&&f.primary!=null&&plainCoalTool(f.tool))
                    MiningFabric.awardSuper(w,p,f.chunk,x,f.tool,f.primary);
                else MiningFabric.awardGathering(w,p,x,f.lane.skill,f.lane.xp);
            return broken;
        }finally{if(prior!=null)current.set(prior);else current.remove();}
    }
    public static void mutation(class_2818 c,class_2338 x,class_2680 next){
        if(!MiningFabric.ENABLED)return;
        var f=current.get();
        if(f!=null&&f.chunk==c&&f.pos.equals(x)){
            if(f.writes<2)f.writes++;
            f.endedInAir=next.method_26215();
        }
    }
    public static void nativeAfter(class_2248 block,class_1937 w,class_1657 p,class_2338 x,
                                  class_2680 state,class_2586 entity,class_1799 tool,Runnable vanilla){
        var f=current.get();
        if(f==null||f.inVanillaDrop||f.invalid||f.world!=w||f.player!=p||!f.pos.equals(x)
           ||f.source!=state||block!=f.lane.block||entity!=null||!stockTool(f.lane,tool,state)){
            if(f!=null)f.invalid=true;
            vanilla.run();return;
        }
        f.inVanillaDrop=true;
        try{vanilla.run();}finally{f.inVanillaDrop=false;}
    }
    private static boolean validOreStack(Frame f,class_1799 s){
        int n=s.method_7947();return n>=f.lane.min&&n<=f.lane.max&&class_1799.method_31577(s,new class_1799(f.lane.drop,n));
    }
    public static void offeredStack(class_1937 level,class_1297 e,class_1799 source){
        var f=current.get();
        if(f==null||!f.inVanillaDrop||f.lane.skill!=XpStore.Skill.MINING)return;
        if(f.offered!=null||f.world!=level||!(e instanceof class_1542 i)||!f.pos.equals(i.method_24515())
            ||!validOreStack(f,source)||!validOreStack(f,i.method_6983())||source.method_7947()!=i.method_6983().method_7947()){
            f.invalid=true;return;
        }
        f.offered=i;f.offeredCount=source.method_7947();
    }
    public static void vanillaStack(class_1937 level,class_1297 e,boolean accepted){
        if(!MiningFabric.ENABLED)return;
        var f=current.get();
        if(f==null||!f.inVanillaDrop||f.world!=level||!(e instanceof class_1542 i))return;
        if(!f.pos.equals(i.method_24515())||!accepted||!ServerItemWitness.registered(f.world,i)){
            if(f.lane.tool==null||f.lane.skill==XpStore.Skill.MINING)f.invalid=true;
            return;
        }
        var real=i.method_6983();
        if(f.lane.skill==XpStore.Skill.MINING){
            if(f.offered!=i||real.method_7947()!=f.offeredCount||!validOreStack(f,real)){f.invalid=true;return;}
            if(f.stacks<2)f.stacks++;if(f.stacks==1)f.primary=i;
        }else if(real.method_7947()==1&&class_1799.method_31577(real,new class_1799(f.lane.drop))){
            if(f.stacks<2)f.stacks++;
            if(f.stacks==1)f.primary=i;
        }else if(f.lane==Lane.WHEAT&&f.seedStacks==0&&real.method_7947()>=1&&real.method_7947()<=4
             &&class_1799.method_31577(real,new class_1799(Lane.item("wheat_seeds"),real.method_7947()))){
            f.seedStacks++;
        }else f.invalid=true;
    }
    private MiningObservation(){}
}
