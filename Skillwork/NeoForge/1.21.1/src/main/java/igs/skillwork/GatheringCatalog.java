// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Selected ordinary payouts from pinned mcMMO Experience_Values, no bonus/drop modifications. */
final class GatheringCatalog {
    enum Tool { PICKAXE, AXE, SHOVEL, HAND_OR_TOOL }
    record Entry(XpStore.Skill skill, int xp, Tool tool) { }

    static Entry block(String resource) {
        return switch (resource) {
            case "minecraft:coal_ore" -> mining(400);
            case "minecraft:deepslate_coal_ore" -> mining(700);
            case "minecraft:copper_ore" -> mining(500);
            case "minecraft:deepslate_copper_ore" -> mining(750);
            case "minecraft:gold_ore" -> mining(1300);
            case "minecraft:deepslate_gold_ore" -> mining(1900);
            case "minecraft:iron_ore" -> mining(900);
            case "minecraft:deepslate_iron_ore" -> mining(1300);
            case "minecraft:diamond_ore" -> mining(2400);
            case "minecraft:deepslate_diamond_ore" -> mining(3600);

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

            case "minecraft:clay", "minecraft:dirt", "minecraft:coarse_dirt", "minecraft:podzol",
                    "minecraft:grass_block", "minecraft:gravel", "minecraft:mycelium", "minecraft:sand",
                    "minecraft:red_sand", "minecraft:snow_block", "minecraft:soul_sand",
                    "minecraft:soul_soil" -> dig(40);
            case "minecraft:rooted_dirt" -> dig(60);
            case "minecraft:mud" -> dig(80);
            case "minecraft:muddy_mangrove_roots" -> dig(90);
            case "minecraft:snow" -> dig(20);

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
