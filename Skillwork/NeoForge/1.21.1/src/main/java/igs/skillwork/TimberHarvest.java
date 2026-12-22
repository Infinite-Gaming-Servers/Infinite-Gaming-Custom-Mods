// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

import java.util.Set;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;

/** Observes one unmodified, successful survival harvest; never causes a break, extra drop or replacement tool. */
public final class TimberHarvest {
    private TimberHarvest() {}
    private static final Set<Item> AXES=Set.of(Items.WOODEN_AXE,Items.STONE_AXE,Items.IRON_AXE,Items.GOLDEN_AXE,Items.DIAMOND_AXE,Items.NETHERITE_AXE);
    private static final ThreadLocal<Frame> ACTIVE=new ThreadLocal<>();
    private static volatile boolean listening="1".equals(System.getenv("SKILLWORK_GATHERING_PREVIEW"));
    static void start(){listening=true;}
    static void stop(){listening=false;}
    public static boolean listening(){return listening;}
    private static final Set<Item> PICKS=Set.of(Items.WOODEN_PICKAXE,Items.STONE_PICKAXE,Items.IRON_PICKAXE,Items.GOLDEN_PICKAXE,Items.DIAMOND_PICKAXE,Items.NETHERITE_PICKAXE);
    private static final Set<Item> SHOVELS=Set.of(Items.WOODEN_SHOVEL,Items.STONE_SHOVEL,Items.IRON_SHOVEL,Items.GOLDEN_SHOVEL,Items.DIAMOND_SHOVEL,Items.NETHERITE_SHOVEL);
    private record DigDrop(GatheringCatalog.Dig row,Item item,Item alternative){}
    private static final java.util.Map<Block,DigDrop> DIG;
    private static Item item(String id){return net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(net.minecraft.resources.ResourceLocation.withDefaultNamespace(id)).orElseThrow();}
    static boolean dig(BlockState s){return DIG.containsKey(s.getBlock());}
    private record OreDrop(GatheringCatalog.Ore ore,Item item){}
    private static final java.util.Map<Block,OreDrop> ORES;
    static {
        var map=new java.util.IdentityHashMap<Block,OreDrop>();
        for(var ore:GatheringCatalog.Ore.values()){
            var block=net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(net.minecraft.resources.ResourceLocation.parse(ore.id())).orElseThrow();
            var item=net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(net.minecraft.resources.ResourceLocation.withDefaultNamespace(ore.drop)).orElseThrow();
            map.put(block,new OreDrop(ore,item));
        }
        ORES=java.util.Map.copyOf(map);
        var digs=new java.util.IdentityHashMap<Block,DigDrop>();
        for(var d:GatheringCatalog.Dig.values()){
            var b=net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(net.minecraft.resources.ResourceLocation.parse(d.id())).orElseThrow();
            digs.put(b,new DigDrop(d,item(d.drop),d.alternative==null?null:item(d.alternative)));
        }
        DIG=java.util.Map.copyOf(digs);
    }
    static boolean ore(BlockState state){return ORES.containsKey(state.getBlock());}
    static boolean gold(BlockState state){return state.is(Blocks.GOLD_ORE)||state.is(Blocks.DEEPSLATE_GOLD_ORE);}
    public static boolean tracks(BlockState s){return ore(s)||s.is(Blocks.OAK_LOG)||s.is(Blocks.BIRCH_LOG)||dig(s);}
    public static boolean litTransition(BlockState prior,BlockState next){
        return (next.is(Blocks.REDSTONE_ORE)||next.is(Blocks.DEEPSLATE_REDSTONE_ORE))
            && prior.getBlock()==next.getBlock() && prior.cycle(RedStoneOreBlock.LIT)==next;
    }
    static void load(net.neoforged.neoforge.event.level.ChunkEvent.Load e) {
        if(listening && e.getChunk() instanceof LevelChunk c && e.getLevel() instanceof ServerLevel w){
            if(e.isNewChunk() && w.getChunkSource().getGenerator().getClass()==NoiseBasedChunkGenerator.class)
                ((TimberChunk)c).skillwork$markNewNoise();
            else ((TimberChunk)c).skillwork$close(); // Old/custom chunks need neither awards nor growing replacement sets.
        }
    }
    static void unload(net.neoforged.neoforge.event.level.ChunkEvent.Unload e) {
        if(e.getChunk() instanceof LevelChunk c)((TimberChunk)c).skillwork$close();
    }
    private static final class Frame {
        final ServerLevel w; final ServerPlayer p; final LevelChunk c; final BlockPos x; final BlockState state;
        final ItemStack axe; final Object connection; final int wear, slot;
        int writes, additions,originalCount; boolean drop,air,bad; ItemEntity offered,accepted; ItemStack originalItem;
        Frame(ServerLevel w,ServerPlayer p,LevelChunk c,BlockPos x,BlockState s,ItemStack a){
            this.w=w;this.p=p;this.c=c;this.x=x.immutable();state=s;axe=a;
            connection=p.connection;wear=a.getDamageValue();slot=p.getInventory().selected;
        }
    }
    static boolean plain(ItemStack a) {
        if(a.isEmpty()||a.getCount()!=1||(!AXES.contains(a.getItem())&&!PICKS.contains(a.getItem())&&!SHOVELS.contains(a.getItem())))return false;
        var base=new ItemStack(a.getItem());
        int damage=a.getDamageValue();
        if(damage<0||damage>=base.getMaxDamage()-1)return false;
        base.setDamageValue(damage);
        return ItemStack.isSameItemSameComponents(base,a);
    }
    static boolean player(ServerLevel w,ServerPlayer p) {
        return p.getClass()==ServerPlayer.class && p.isAlive() && p.serverLevel()==w && w.getServer().isSameThread()
                && p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL && p.connection!=null
                && w.getServer().getPlayerList().getPlayer(p.getUUID())==p;
    }
    private static Frame capture(ServerLevel w,ServerPlayer p,BlockPos x){
        if(!player(w,p)||!SkillworkNeo.loaded().readyFor(w.getServer())||!w.mayInteract(p,x)||!p.canInteractWithBlock(x,1))return null;
        var c=w.getChunkSource().getChunkNow(x.getX()>>4,x.getZ()>>4);
        if(c==null||!((TimberChunk)c).skillwork$clean(x.asLong()))return null;
        var s=c.getBlockState(x);var a=p.getMainHandItem();
        if(!tracks(s)||!plain(a))return null;
        if(dig(s)){
            if(!s.is(BlockTags.MINEABLE_WITH_SHOVEL)||!SHOVELS.contains(a.getItem())||!a.isCorrectToolForDrops(s))return null;
        }else if(ore(s)){
            if(!s.is(BlockTags.MINEABLE_WITH_PICKAXE)||!PICKS.contains(a.getItem())||!a.isCorrectToolForDrops(s))return null;
        }else if(!s.is(BlockTags.MINEABLE_WITH_AXE)||!AXES.contains(a.getItem()))return null;
        return new Frame(w,p,c,x,s,a);
    }
    public static boolean observe(ServerLevel w,ServerPlayer p,BlockPos x,BooleanSupplier vanilla) {
        if(!listening||SkillworkNeo.loaded()==null)return vanilla.getAsBoolean();
        var previous=ACTIVE.get();
        if(previous!=null)previous.bad=true;
        var f=previous==null?capture(w,p,x):null; ACTIVE.set(f);
        try {
            boolean ok=vanilla.getAsBoolean();
            if(ok&&f!=null&&!f.bad&&f.writes==1&&f.air&&f.additions==1&&f.accepted!=null
               &&indexed(w,f.accepted)
               &&f.offered==f.accepted&&exactDrop(f,f.accepted)&&player(w,p)&&f.connection==p.connection&&p.getInventory().selected==f.slot
               &&p.getMainHandItem()==f.axe&&matchesWear(f)
               &&w.getChunkSource().getChunkNow(x.getX()>>4,x.getZ()>>4)==f.c
               &&((TimberChunk)f.c).skillwork$clean(x.asLong())&&w.getBlockState(x).isAir())
                SkillworkNeo.loaded().timber(w,p,x,f.state);
            return ok;
        }finally{if(previous==null)ACTIVE.remove();else ACTIVE.set(previous);}
    }
    private static boolean matchesWear(Frame f){
        var expected=new ItemStack(f.axe.getItem());expected.setDamageValue(f.wear+1);
        return f.axe.getCount()==1&&ItemStack.isSameItemSameComponents(expected,f.axe);
    }
    public static void offered(ServerLevel w,BlockPos pos,BlockState state,BlockEntity be,java.util.List<ItemEntity> drops,Entity breaker,ItemStack tool){
        var f=ACTIVE.get();if(f==null||!f.drop)return;
        if(f.offered!=null||f.w!=w||f.p!=breaker||f.state!=state||!f.x.equals(pos)||be!=null
          ||tool.getItem()!=f.axe.getItem()||!plain(tool)||tool.getDamageValue()!=f.wear||drops.size()!=1
          ||!exactDrop(f,drops.getFirst())){f.bad=true;return;}
        f.offered=drops.getFirst(); f.originalCount=f.offered.getItem().getCount();f.originalItem=f.offered.getItem().copy();
    }
    public static void write(LevelChunk c,BlockPos x,BlockState next) {
        var f=ACTIVE.get(); if(f!=null&&f.c==c&&f.x.equals(x)){
            if(f.writes<2)f.writes++;
            f.air=next.isAir();
        }
    }
    public static void playerDrop(Block b,Level w,Player p,BlockPos x,BlockState s,BlockEntity entity,ItemStack tool,Runnable vanilla){
        var f=ACTIVE.get();
        if(f==null){vanilla.run();return;}
        if(f.drop||w!=f.w||p!=f.p||!x.equals(f.x)||s!=f.state||b!=s.getBlock()||entity!=null
                ||!plain(tool)||tool.getItem()!=f.axe.getItem()||tool.getDamageValue()!=f.wear){
            f.bad=true;vanilla.run();return;
        }
        f.drop=true;
        try{vanilla.run();}finally{f.drop=false;}
    }
    static boolean indexed(ServerLevel w,ItemEntity i) {
        if(i.getClass()!=ItemEntity.class||i.level()!=w||i.isRemoved()||!i.isAddedToLevel())return false;
        var visible=w.getEntity(i.getUUID()); if(visible!=null)return visible==i;
        // Freshly generated sections can already accept entities before they become visible to tracking.
        var manager=((igs.skillwork.mixin.TimberEntityAccess)w).skillwork$manager();
        if(!manager.isLoaded(i.getUUID()))return false;
        var section=((igs.skillwork.mixin.TimberSectionAccess)manager).skillwork$sections()
                        .getSection(net.minecraft.core.SectionPos.asLong(i.blockPosition()));
        return section!=null&&section.getEntities().limit(512).anyMatch(e->e==i);
    }
    private static boolean exactDrop(Frame f,ItemEntity e){
        var stack=e.getItem();
        var row=ORES.get(f.state.getBlock());
        int count=stack.getCount();
        if(!f.x.equals(e.blockPosition())||(f.offered!=null&&count!=f.originalCount))return false;
        if(f.offered!=null&&(f.originalItem==null||!ItemStack.isSameItemSameComponents(stack,f.originalItem)))return false;
        var d=DIG.get(f.state.getBlock());
        if(d!=null){
            int n=d.row==GatheringCatalog.Dig.SNOW?f.state.getValue(SnowLayerBlock.LAYERS):d.row.count;
            return count==n&&(ItemStack.isSameItemSameComponents(stack,new ItemStack(d.item))||
                    d.alternative!=null&&ItemStack.isSameItemSameComponents(stack,new ItemStack(d.alternative)));
        }
        return (row==null?count==1:count>=row.ore.min&&count<=row.ore.max)
            && ItemStack.isSameItemSameComponents(stack,new ItemStack(row==null?f.state.getBlock().asItem():row.item));
    }
    public static void added(ServerLevel w,Entity entity,boolean accepted){
        var f=ACTIVE.get(); if(f==null||!f.drop||f.w!=w)return;
        if(f.additions<2)f.additions++;
        if(!accepted||f.offered!=entity||!(entity instanceof ItemEntity i)||!exactDrop(f,i)||!indexed(w,i)){f.bad=true;return;}
        f.accepted=i;
    }
}
