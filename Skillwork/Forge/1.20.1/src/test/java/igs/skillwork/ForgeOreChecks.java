// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

import java.util.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import com.google.gson.*;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.network.chat.Component;

/** Detached, unmodified 1.20.1 registry and data, not a loaded world, player or injected Mixin. */
public final class ForgeOreChecks {
    static void ck(String n,boolean ok){if(!ok)throw new AssertionError(n);System.out.println("PASS F120-ORE-DATA "+n);}
    static JsonObject resource(String p)throws Exception{
        try(var in=ForgeOreChecks.class.getClassLoader().getResourceAsStream(p)){if(in==null)throw new FileNotFoundException(p);
            return JsonParser.parseReader(new InputStreamReader(in,StandardCharsets.UTF_8)).getAsJsonObject();}
    }
    static ResourceLocation id(String s){return Objects.requireNonNull(ResourceLocation.tryParse(s));}
    static void readTag(ResourceLocation id,Set<Holder<Block>> out,Set<ResourceLocation> visited)throws Exception{
        if(!visited.add(id))return;var items=resource("data/"+id.getNamespace()+"/tags/blocks/"+id.getPath()+".json").getAsJsonArray("values");
        for(var e:items){
            String key=e.isJsonObject()?e.getAsJsonObject().get("id").getAsString():e.getAsString();
            if(key.startsWith("#"))readTag(id(key.substring(1)),out,visited);
            else{var b=BuiltInRegistries.BLOCK.getOptional(id(key));if(b.isEmpty()&&e.isJsonObject()&&!e.getAsJsonObject().get("required").getAsBoolean())continue;out.add(BuiltInRegistries.BLOCK.wrapAsHolder(b.orElseThrow()));}
        }
    }
    static void loadVanillaMiningTags()throws Exception{
        Map<TagKey<Block>,List<Holder<Block>>> map=new HashMap<>();
        for(var t:List.of(BlockTags.MINEABLE_WITH_PICKAXE,BlockTags.NEEDS_STONE_TOOL,BlockTags.NEEDS_IRON_TOOL,BlockTags.NEEDS_DIAMOND_TOOL)){
            var entries=new LinkedHashSet<Holder<Block>>();readTag(t.location(),entries,new HashSet<>());map.put(t,List.copyOf(entries));
        }
        BuiltInRegistries.BLOCK.bindTags(map);
    }
    static void vanillaLoot(GatheringCatalog.Ore o)throws Exception{
        String key=o.id().substring(10);var pools=resource("data/minecraft/loot_tables/blocks/"+key+".json").getAsJsonArray("pools");
        if(pools.size()!=1)throw new AssertionError(key+" non-single loot pool");
        var pool=pools.get(0).getAsJsonObject();if(pool.get("rolls").getAsDouble()!=1||pool.getAsJsonArray("entries").size()!=1)throw new AssertionError(key+" unfamiliar rolls");
        var loot=pool.getAsJsonArray("entries").get(0).getAsJsonObject();
        if(loot.get("type").getAsString().equals("minecraft:alternatives")){
            var alts=loot.getAsJsonArray("children");if(alts.size()!=2||!alts.get(0).toString().contains("minecraft:silk_touch"))throw new AssertionError(key+" invalid stock alternatives");
            loot=alts.get(1).getAsJsonObject();
        }
        int min=1,max=1;var functions=loot.getAsJsonArray("functions");
        if(functions!=null)for(var item:functions){var f=item.getAsJsonObject();switch(f.get("function").getAsString()){
            case "minecraft:set_count"->{var c=f.getAsJsonObject("count");if(!c.get("type").getAsString().equals("minecraft:uniform")||f.get("add").getAsBoolean())throw new AssertionError("Unexpected loot count");min=c.get("min").getAsInt();max=c.get("max").getAsInt();}
            case "minecraft:apply_bonus"->{if(!f.get("enchantment").getAsString().equals("minecraft:fortune"))throw new AssertionError("Unexpected bonus");}
            case "minecraft:explosion_decay"->{}
            default->throw new AssertionError("Unexpected stock loot operation");
        }}
        ck(key+" exact 1.20.1 unenchanted loot table quantity and item",min==o.min&&max==o.max&&loot.get("name").getAsString().equals("minecraft:"+o.drop)&&!loot.has("conditions"));
    }
    public static void main(String[] args)throws Exception{
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();loadVanillaMiningTags();
        var all=BuiltInRegistries.BLOCK.keySet().stream().filter(k->k.getNamespace().equals("minecraft")&&(k.getPath().endsWith("_ore")||k.getPath().equals("ancient_debris"))).map(Object::toString).collect(java.util.stream.Collectors.toSet());
        ck("1.20.1 exact registry ore inventory equals common 19 IDs",all.equals(GatheringCatalog.Ore.BY_ID.keySet())&&all.size()==19);
        for(var o:GatheringCatalog.Ore.values()){
            var state=BuiltInRegistries.BLOCK.getOptional(id(o.id())).orElseThrow().defaultBlockState();
            var item=BuiltInRegistries.ITEM.getOptional(id("minecraft:"+o.drop)).orElseThrow();String key=o.id().substring(10);
            ck(key+" binds its real registered block and exact skill payout",ForgeOres.row(state)==o&&GatheringCatalog.block(o.id()).xp()==o.xp&&ForgeTimber.tracks(state));
            vanillaLoot(o);
            var lo=new ItemStack(item,o.min);var hi=new ItemStack(item,o.max);
            ck(key+" low/high native stacks accepted; overflow/foreign loot denied",ForgeTimber.stockDrop(state,lo)&&ForgeTimber.stockDrop(state,hi)&&!ForgeTimber.stockDrop(state,new ItemStack(item,o.max+1))&&!ForgeTimber.stockDrop(state,new ItemStack(Items.STICK)));
            var named=new ItemStack(item,o.min);named.setHoverName(Component.literal("Changed drop"));ck(key+" custom NBT rejected",!ForgeTimber.stockDrop(state,named));
            Item pick=switch(key){case "coal_ore"->Items.WOODEN_PICKAXE;case "copper_ore","deepslate_iron_ore"->Items.STONE_PICKAXE;case "nether_quartz_ore"->Items.GOLDEN_PICKAXE;case "emerald_ore","redstone_ore"->Items.IRON_PICKAXE;case "ancient_debris"->Items.NETHERITE_PICKAXE;default->Items.DIAMOND_PICKAXE;};
            ck(key+" native correct tier from actual vanilla block tags, non-pick denied",ForgeOres.correctTool(state,new ItemStack(pick))&&!ForgeOres.correctTool(state,new ItemStack(Items.IRON_AXE)));
        }
        ck("stone pick cannot harvest diamond",!ForgeOres.correctTool(Blocks.DIAMOND_ORE.defaultBlockState(),new ItemStack(Items.STONE_PICKAXE)));
        ck("iron pick cannot harvest debris",!ForgeOres.correctTool(Blocks.ANCIENT_DEBRIS.defaultBlockState(),new ItemStack(Items.IRON_PICKAXE)));
        var worn=new ItemStack(Items.IRON_PICKAXE);worn.setDamageValue(worn.getMaxDamage()-1);ck("last use denied",!ForgeOres.stockPick(worn));
        var named=new ItemStack(Items.NETHERITE_PICKAXE);named.setHoverName(Component.literal("Changed pick"));ck("modified pick denied",!ForgeOres.stockPick(named));
        for(var b:List.of(Blocks.REDSTONE_ORE,Blocks.DEEPSLATE_REDSTONE_ORE)){var off=b.defaultBlockState();var on=off.cycle(RedStoneOreBlock.LIT);
            ck(b+" brightness-only transitions recognized both directions, replacement never qualifies",ForgeOres.litOnly(off,on)&&ForgeOres.litOnly(on,off)&&!ForgeOres.litOnly(off,off)&&!ForgeOres.litOnly(Blocks.AIR.defaultBlockState(),on));}
        ck("raw gold blocks/gilded blackstone/crops cannot masquerade as ore",ForgeOres.row(Blocks.RAW_GOLD_BLOCK.defaultBlockState())==null&&ForgeOres.row(Blocks.GILDED_BLACKSTONE.defaultBlockState())==null&&ForgeOres.row(Blocks.WHEAT.defaultBlockState())==null);
    }
}
