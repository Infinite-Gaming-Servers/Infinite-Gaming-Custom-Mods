package dev.igs.crates.preview;
import java.util.*;import java.util.function.*;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.*;
import static dev.igs.crates.preview.PreviewMenu.*;
import static dev.igs.crates.preview.UpstreamCatalogue.*;

/** The real detached vanilla screen renders immutable navigation states; no fake login or player world. */
final class ContentsGridCases {
    private ContentsGridCases(){}
    interface Factory{PreviewMenu open(Inventory inventory,Crate crate,Screen origin);}
    static void ok(int n,String name,boolean yes){if(!yes)throw new AssertionError(name);System.out.printf("PASS N GD%02d %s%n",n,name);}
    static String entry(int index,String material,int amount){
        return "        '"+index+"': {Provider: vanilla, Data: {DataVersion: 4556, Value: '{id:\"minecraft:"+material+"\",count:"+amount+"}'}}\n";
    }
    static String row(String id,String custom,String icon,String entries){
        return "    "+id+":\n      Type: ITEM\n      Rarity: common\n      Weight: 1\n"+
            (custom==null?"":"      Custom_Preview: "+custom+"\n")+
            (icon==null?"":"      PreviewData: {Provider: vanilla, Data: {DataVersion: 4556, Value: '{id:\"minecraft:"+icon+"\",count:1}'}}\n")+
            "      ItemsData:\n"+entries;
    }
    static boolean rejects(Supplier<?> read){try{read.get();return false;}catch(IllegalArgumentException normal){return true;}}
    static boolean stack(PreviewMenu m,int slot,Item item,int count){
        var value=m.getSlot(slot).getItem();return value.is(item)&&value.getCount()==count;
    }
    static void run(String head,Function<String,Crate> parse,Factory open,Function<ItemStack,List<String>> lore){
        var rows=new StringBuilder(head);
        for(int i=0;i<45;i++)rows.append(row("r"+i,null,null,entry(0,"gold_ingot",1)));
        var actual=new StringBuilder(entry(2,"music_disc_13",1)+entry(0,"ender_pearl",16)+entry(1,"bread",3));
        for(int i=3;i<27;i++)actual.append(entry(i,"paper",i+1));
        String last=row("chestful","true","amethyst_shard",actual.toString());
        String milestones="Milestones:\n  Repeatable: false\n  List:\n    end: {Openings: 7, Reward_Id: chestful}\n";
        var c=parse.apply(rows+last+milestones);var reward=c.odds().get(45).reward();
        var inv=new Inventory(null);inv.setItem(0,new ItemStack(Items.IRON_INGOT,11));
        var list=Screen.start(View.REWARDS);var second=after(c,list,NEXT);var bundle=after(c,second,0);var m=open.open(inv,c,bundle);
        ok(1,"reward 46 remains a single weighted row with separately configured crystal icon",c.odds().size()==46&&stack(open.open(inv,c,second),0,Items.AMETHYST_SHARD,1)&&reward.contents().size()==27);
        ok(2,"reward path retains the page containing its source row",second.page()==1&&bundle.page()==1&&bundle.detail()==45&&bundle.view()==View.REWARDS);
        ok(3,"non-numeric encounter order survives into native slots, including a numbered registry id",stack(m,0,Items.MUSIC_DISC_13,1)&&stack(m,1,Items.ENDER_PEARL,16)&&stack(m,2,Items.BREAD,3));
        ok(4,"all 27 slots contain independent configured counts with no padding contents",java.util.stream.IntStream.range(3,27).allMatch(i->stack(m,i,Items.PAPER,i+1))&&m.getSlot(27).getItem().isEmpty());
        ok(5,"detail lore names the position and configured amount, not the icon",lore.apply(m.getSlot(1).getItem()).contains("Item 2 of 27")&&lore.apply(m.getSlot(1).getItem()).contains("Configured quantity: 16"));
        ok(6,"back returns to the exact second reward page",after(c,bundle,PREV).equals(second)&&stack(open.open(inv,c,after(c,bundle,PREV)),0,Items.AMETHYST_SHARD,1));
        var milestone=Screen.start(View.MILESTONES);var md=after(c,milestone,0);var mm=open.open(inv,c,md);
        ok(7,"same bundle under a milestone returns to that milestone, not the reward list",md.view()==View.MILESTONES&&stack(mm,2,Items.BREAD,3)&&after(c,md,PREV).equals(milestone)&&stack(open.open(inv,c,milestone),0,Items.AMETHYST_SHARD,1));
        ok(8,"prices, next, alternate view, detail items and bottom slots cannot navigate from detail",List.of(PRICES,NEXT,VIEW,0,INFO,56).stream().allMatch(i->after(c,bundle,i).equals(bundle)));
        var prices=Screen.start(View.PRICES);
        ok(9,"priced row still shows its own configured price and cannot launch a reward detail",after(c,prices,0).equals(prices)&&after(c,second,PRICES).equals(prices));
        for(var kind:ClickType.values()){m.clicked(0,0,kind,null);m.clicked(54,0,kind,null);}
        ok(10,"all real click types with invalid owner and direct quick move leave native inventory and cursor untouched",!m.stillValid(null)&&m.quickMoveStack(null,0).isEmpty()&&m.getCarried().isEmpty()&&inv.getItem(0).getCount()==11&&inv.getItem(0).is(Items.IRON_INGOT));
        m.getSlot(1).getItem().setCount(1);
        ok(11,"altering a detached display stack does not mutate source or another native screen",reward.contents().get(1).count()==16&&stack(open.open(inv,c,bundle),1,Items.ENDER_PEARL,16));
        ok(12,"28th item refused without truncation",rejects(()->parse.apply(head+row("r","true","amethyst_shard",actual+entry(27,"paper",1)))));
        ok(13,"target-native 16-stack limit is enforced on actual contents",rejects(()->parse.apply(head+row("r",null,null,entry(0,"ender_pearl",17)))));
        ok(14,"unknown registry entry never displays air",rejects(()->parse.apply(head+row("r","true","made_up_fixture",entry(0,"gold_ingot",1)))));
        var single=parse.apply(head+row("s","true","gold_ingot",entry(0,"gold_ingot",1)));
        ok(15,"explicit custom single stack, even identical to prize, has detail and is not payable",after(single,list,0).detail()==0&&ConfiguredOffer.from(single).isEmpty());
        var disabled=parse.apply(head+row("s","false","diamond",entry(0,"gold_ingot",1)));
        ok(16,"disabled differing custom icon shows actual first item only and does not widen quote eligibility",after(disabled,list,0).equals(list)&&stack(open.open(inv,disabled,list),0,Items.GOLD_INGOT,1)&&ConfiguredOffer.from(disabled).isEmpty());
        var plain=parse.apply(head+row("s",null,null,entry(0,"gold_ingot",1)));
        ok(17,"original plain single reward remains a one-key offer, not a contents screen",ConfiguredOffer.from(plain).isPresent()&&after(plain,list,0).equals(list));
        ok(18,"bundle and nonstandard display-only single item cannot be projected as single-stack payments",ConfiguredOffer.from(parse.apply(head+last)).isEmpty()&&ConfiguredOffer.from(parse.apply(head+row("s",null,null,entry(0,"bread",2)))).isEmpty());
    }
}
