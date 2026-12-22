// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.*;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;

public final class ForgeTimberChecks {
    private static int checks;
    static void ck(String n,boolean v){if(!v)throw new AssertionError(n);System.out.println("PASS FORGE120 "+(++checks)+" "+n);}
    public static void main(String[] args){
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
        var p=new BlockPos(-812,75,4092);var q=p.east();var store=new ForgeSiteTrust();
        ck("no generation event denies any coordinate",!store.clean(p.asLong()));
        store.replacing(p.asLong());store.loaded(true,true);
        ck("write before genuine new-chunk load remains tainted",!store.clean(p.asLong())&&store.clean(q.asLong()));
        store.loaded(false,true);store.loaded(true,true);ck("old chunk load permanently closes object",!store.clean(q.asLong()));
        var modded=new ForgeSiteTrust();modded.loaded(true,false);ck("non-stock generator refuses first load",!modded.clean(q.asLong()));
        var unload=new ForgeSiteTrust();unload.loaded(true,true);unload.close();unload.loaded(true,true);
        ck("unloaded chunk cannot regain trust on same object",!unload.clean(q.asLong()));
        var exact=new ForgeSiteTrust();exact.loaded(true,true);for(var i=0;i<4096;i++)exact.replacing(i);exact.replacing(1);
        ck("4096 distinct writes are bounded; repeat is not a new position",exact.clean(-1));
        exact.replacing(4096);ck("excess unique write closes every site",!exact.clean(-1));
        for(var item:List.of(Items.WOODEN_AXE,Items.STONE_AXE,Items.IRON_AXE,Items.GOLDEN_AXE,Items.DIAMOND_AXE,Items.NETHERITE_AXE)){
            var a=new ItemStack(item);a.setDamageValue(3);
            ck("worn stock "+item+" accepted with original durability",ForgeTimber.stockAxe(a)&&a.getDamageValue()==3);
        }
        var terminal=new ItemStack(Items.GOLDEN_AXE);terminal.setDamageValue(terminal.getMaxDamage()-1);
        ck("terminal golden axe not credited",!ForgeTimber.stockAxe(terminal));
        var tag=new ItemStack(Items.IRON_AXE);tag.setHoverName(Component.literal("Changed"));ck("named native axe denied",!ForgeTimber.stockAxe(tag));
        var count=new ItemStack(Items.IRON_AXE,2);ck("stacked axe is not stock",!ForgeTimber.stockAxe(count));
        ck("shovel does not enter timber",!ForgeTimber.stockAxe(new ItemStack(Items.IRON_SHOVEL)));
        ck("empty hand and null are not timber tools",!ForgeTimber.stockAxe(ItemStack.EMPTY)&&!ForgeTimber.stockAxe(null));
        ck("oak and birch are tracked; planks and stripped logs are not",
            ForgeTimber.tracks(net.minecraft.world.level.block.Blocks.OAK_LOG.defaultBlockState())&&ForgeTimber.tracks(net.minecraft.world.level.block.Blocks.BIRCH_LOG.defaultBlockState())
            &&!ForgeTimber.tracks(net.minecraft.world.level.block.Blocks.OAK_PLANKS.defaultBlockState())&&!ForgeTimber.tracks(net.minecraft.world.level.block.Blocks.STRIPPED_OAK_LOG.defaultBlockState()));
        var owner=new UUID(0,21);var a=ForgeTimberCredit.award("minecraft:overworld",p.asLong(),owner,70);
        ck("negative-X position produces the Fabric/NeoForge receipt convention",a.event().equals(UUID.nameUUIDFromBytes(("skillwork:block:v1:minecraft:overworld:"+p.asLong()).getBytes(java.nio.charset.StandardCharsets.UTF_8))));
        ck("stable receipt independent of actor and species",a.event().equals(ForgeTimberCredit.award("minecraft:overworld",p.asLong(),new UUID(1,54),90).event()));
        ck("adjacent site and different dimension do not alias",!a.event().equals(ForgeTimberCredit.award("minecraft:overworld",q.asLong(),owner,70).event())&&
                !a.event().equals(ForgeTimberCredit.award("minecraft:the_nether",p.asLong(),owner,70).event()));
        try{ForgeTimberCredit.award("minecraft:overworld",p.asLong(),owner,400);throw new AssertionError("accepted non-timber amount");}
        catch(IllegalArgumentException ok){ck("no mining amount can enter timber",true);}
        System.out.println("FORGE120 DETACHED TOTAL "+checks);
    }
}
