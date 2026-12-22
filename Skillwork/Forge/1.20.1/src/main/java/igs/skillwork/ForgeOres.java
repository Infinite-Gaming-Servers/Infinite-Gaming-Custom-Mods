// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

/** Forge 47 mapped stock types; XP comes only from the loader-independent pinned catalog. */
public final class ForgeOres {
    private record Binding(GatheringCatalog.Ore row,Item drop){}
    private static final Map<Block,Binding> BY_BLOCK;
    private static final Map<GatheringCatalog.Ore,Item> DROPS;
    private static final Set<Item> PICKS=Set.of(Items.WOODEN_PICKAXE,Items.STONE_PICKAXE,Items.IRON_PICKAXE,
            Items.GOLDEN_PICKAXE,Items.DIAMOND_PICKAXE,Items.NETHERITE_PICKAXE);
    static {
        var blocks=new IdentityHashMap<Block,Binding>();var drops=new EnumMap<GatheringCatalog.Ore,Item>(GatheringCatalog.Ore.class);
        for(var row:GatheringCatalog.Ore.values()){
            Block b=BuiltInRegistries.BLOCK.getOptional(Objects.requireNonNull(ResourceLocation.tryParse(row.id()))).orElseThrow();
            Item d=BuiltInRegistries.ITEM.getOptional(Objects.requireNonNull(ResourceLocation.tryBuild("minecraft",row.drop))).orElseThrow();
            if(blocks.put(b,new Binding(row,d))!=null)throw new IllegalStateException("Duplicate ore binding");
            drops.put(row,d);
        }
        BY_BLOCK=Map.copyOf(blocks);DROPS=Map.copyOf(drops);
    }
    static GatheringCatalog.Ore row(BlockState state){var data=BY_BLOCK.get(state.getBlock());return data==null?null:data.row();}
    static boolean stockPick(ItemStack tool){
        if(tool==null||tool.isEmpty()||tool.getCount()!=1||!PICKS.contains(tool.getItem()))return false;
        var plain=new ItemStack(tool.getItem());int d=tool.getDamageValue();
        if(plain.getMaxDamage()!=tool.getMaxDamage()||d<0||d>=plain.getMaxDamage()-1)return false;
        plain.setDamageValue(d);return ItemStack.isSameItemSameTags(tool,plain);
    }
    static boolean correctTool(BlockState state,ItemStack tool){
        return row(state)!=null&&stockPick(tool)&&state.is(BlockTags.MINEABLE_WITH_PICKAXE)&&tool.isCorrectToolForDrops(state);
    }
    static boolean loot(GatheringCatalog.Ore ore,ItemStack actual){
        int n=actual.getCount();return n>=ore.min&&n<=ore.max&&ItemStack.isSameItemSameTags(actual,new ItemStack(DROPS.get(ore)));
    }
    public static boolean redstone(BlockState s){return s.is(Blocks.REDSTONE_ORE)||s.is(Blocks.DEEPSLATE_REDSTONE_ORE);}
    public static boolean litOnly(BlockState before,BlockState next){
        return redstone(next)&&before.getBlock()==next.getBlock()&&before.cycle(RedStoneOreBlock.LIT)==next;
    }
    private ForgeOres(){}
}
