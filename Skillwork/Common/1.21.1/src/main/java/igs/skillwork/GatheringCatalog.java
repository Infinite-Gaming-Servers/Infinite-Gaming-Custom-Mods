// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Selected ordinary payouts from pinned mcMMO Experience_Values, no bonus/drop modifications. */
final class GatheringCatalog {
    enum Tool { PICKAXE, AXE, SHOVEL, HAND_OR_TOOL }
    record Entry(XpStore.Skill skill, int xp, Tool tool) { }

    /** Exact 1.21.1 mining IDs; no tag expansion, aliases, or inferred payouts for modded ores. */
    enum Ore {
        COAL_ORE(400,"coal"), DEEPSLATE_COAL_ORE(700,"coal"),
        COPPER_ORE(500,"raw_copper",2,5), DEEPSLATE_COPPER_ORE(750,"raw_copper",2,5),
        IRON_ORE(900,"raw_iron"), DEEPSLATE_IRON_ORE(1300,"raw_iron"),
        GOLD_ORE(1300,"raw_gold"), DEEPSLATE_GOLD_ORE(1900,"raw_gold"),
        REDSTONE_ORE(600,"redstone",4,5), DEEPSLATE_REDSTONE_ORE(900,"redstone",4,5),
        LAPIS_ORE(800,"lapis_lazuli",4,9), DEEPSLATE_LAPIS_ORE(1400,"lapis_lazuli",4,9),
        DIAMOND_ORE(2400,"diamond"), DEEPSLATE_DIAMOND_ORE(3600,"diamond"),
        EMERALD_ORE(1000,"emerald"), DEEPSLATE_EMERALD_ORE(1700,"emerald"),
        NETHER_QUARTZ_ORE(300,"quartz"), NETHER_GOLD_ORE(1300,"gold_nugget",2,6),
        ANCIENT_DEBRIS(7777,"ancient_debris");
        final int xp,min,max; final String drop;
        Ore(int xp,String drop){this(xp,drop,1,1);}
        Ore(int xp,String drop,int min,int max){this.xp=xp;this.drop=drop;this.min=min;this.max=max;}
        String id(){return "minecraft:"+name().toLowerCase(java.util.Locale.ROOT);}
        static final java.util.Map<String,Ore> BY_ID=java.util.Arrays.stream(values())
            .collect(java.util.stream.Collectors.toUnmodifiableMap(Ore::id,o->o));
    }
    /** All ordinary Excavation rows from the pinned upstream that exist in vanilla 1.21.1.
     * Snow brick variants in that YAML are not registered blocks in this game version.
     * Non-silk-touch harvests. Layered snow yields one snowball per layer. */
    enum Dig {
        CLAY(40,"clay_ball",4), DIRT(40,"dirt"), ROOTED_DIRT(60,"rooted_dirt"), COARSE_DIRT(40,"coarse_dirt"),
        PODZOL(40,"dirt"), GRASS_BLOCK(40,"dirt"), GRAVEL(40,"gravel","flint"), MYCELIUM(40,"dirt"),
        SAND(40,"sand"), RED_SAND(40,"red_sand"), SNOW(20,"snowball"), SNOW_BLOCK(40,"snowball",4),
        SOUL_SAND(40,"soul_sand"), SOUL_SOIL(40,"soul_soil"), MUD(80,"mud"), MUDDY_MANGROVE_ROOTS(90,"muddy_mangrove_roots");
        final int xp,count;final String drop,alternative;
        Dig(int xp,String item){this(xp,item,null,1);}
        Dig(int xp,String item,int n){this(xp,item,null,n);}
        Dig(int xp,String item,String other){this(xp,item,other,1);}
        Dig(int xp,String item,String other,int n){this.xp=xp;drop=item;alternative=other;count=n;}
        String id(){return "minecraft:"+name().toLowerCase(java.util.Locale.ROOT);}
        static final java.util.Map<String,Dig> BY_ID=java.util.Arrays.stream(values()).collect(java.util.stream.Collectors.toUnmodifiableMap(Dig::id,d->d));
    }
    static Entry block(String resource) {
        Ore ore=Ore.BY_ID.get(resource);
        if(ore!=null)return mining(ore.xp);
        Dig d=Dig.BY_ID.get(resource);if(d!=null)return dig(d.xp);
        return switch (resource) {
            case "minecraft:oak_log", "minecraft:stripped_oak_log", "minecraft:oak_wood",
                    "minecraft:stripped_oak_wood", "minecraft:spruce_wood", "minecraft:birch_wood",
                    "minecraft:jungle_wood", "minecraft:acacia_wood", "minecraft:dark_oak_wood",
                    "minecraft:stripped_cherry_wood", "minecraft:red_mushroom_block",
                    "minecraft:brown_mushroom_block" -> wood(70);
            case "minecraft:spruce_log", "minecraft:stripped_spruce_log", "minecraft:stripped_spruce_wood",
                    "minecraft:mangrove_wood", "minecraft:mushroom_stem" -> wood(80);
            case "minecraft:birch_log", "minecraft:stripped_birch_log", "minecraft:stripped_birch_wood",
                    "minecraft:acacia_log", "minecraft:stripped_acacia_log", "minecraft:stripped_acacia_wood",
                    "minecraft:dark_oak_log", "minecraft:stripped_dark_oak_log", "minecraft:stripped_dark_oak_wood" -> wood(90);
            case "minecraft:mangrove_log" -> wood(95);
            case "minecraft:jungle_log", "minecraft:stripped_jungle_log", "minecraft:stripped_jungle_wood" -> wood(100);
            case "minecraft:cherry_log", "minecraft:stripped_cherry_log", "minecraft:cherry_wood" -> wood(105);
            case "minecraft:stripped_mangrove_log" -> wood(110);
            case "minecraft:mangrove_roots" -> wood(10);
            case "minecraft:crimson_stem", "minecraft:warped_stem" -> wood(35);
            case "minecraft:crimson_hyphae", "minecraft:warped_hyphae", "minecraft:stripped_crimson_hyphae",
                    "minecraft:stripped_warped_hyphae", "minecraft:stripped_crimson_stem",
                    "minecraft:stripped_warped_stem" -> wood(50);

            // Cultivated/repeatable growth requires a separate, verified generation boundary.
            case "minecraft:dandelion", "minecraft:poppy" -> plant(100);
            case "minecraft:allium" -> plant(300);
            case "minecraft:azure_bluet", "minecraft:blue_orchid", "minecraft:orange_tulip",
                    "minecraft:pink_tulip", "minecraft:red_tulip", "minecraft:white_tulip",
                    "minecraft:oxeye_daisy", "minecraft:cornflower", "minecraft:lily_of_the_valley",
                    "minecraft:brown_mushroom", "minecraft:red_mushroom" -> plant(150);
            case "minecraft:dead_bush" -> plant(30);
            case "minecraft:lily_pad" -> plant(100);
            default -> null;
        };
    }

    static int fish(String resource) {
        return switch (resource) {
            case "minecraft:cod" -> 100;
            case "minecraft:salmon" -> 600;
            case "minecraft:tropical_fish" -> 10_000;
            case "minecraft:pufferfish" -> 2400;
            default -> 0;
        };
    }

    static long eligible(Entry entry, boolean survival, boolean fake, boolean rightTool,
                         boolean blocked, boolean acceptedDrop) {
        return entry != null && survival && !fake && rightTool && !blocked && acceptedDrop ? entry.xp() : 0;
    }

    /**
     * A position may credit at most once per database world and dimension, independent of actor,
     * skill, or process. Does not claim natural generation for unobserved first use on old worlds.
     */
    static UUID anchoredBlockReceipt(String dimension, long position) {
        return UUID.nameUUIDFromBytes(("skillwork:block:v1:" + dimension + ":" + position)
                .getBytes(StandardCharsets.UTF_8));
    }

    static UUID fishingReceipt(UUID fish) {
        return UUID.nameUUIDFromBytes(("skillwork:fish:v1:" + fish).getBytes(StandardCharsets.UTF_8));
    }

    private static Entry mining(int xp) { return new Entry(XpStore.Skill.MINING, xp, Tool.PICKAXE); }
    private static Entry wood(int xp) { return new Entry(XpStore.Skill.WOODCUTTING, xp, Tool.AXE); }
    private static Entry dig(int xp) { return new Entry(XpStore.Skill.EXCAVATION, xp, Tool.SHOVEL); }
    private static Entry plant(int xp) { return new Entry(XpStore.Skill.HERBALISM, xp, Tool.HAND_OR_TOOL); }

    private GatheringCatalog() { }
}
