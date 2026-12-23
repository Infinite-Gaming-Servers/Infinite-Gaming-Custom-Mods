package dev.igs.crates.preview;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.SharedConstants;
import net.minecraft.commands.*;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.*;
import net.minecraft.nbt.Tag;
import net.minecraft.core.NonNullList;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.world.inventory.MenuType;
import io.netty.buffer.Unpooled;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import dev.igs.crates.DetachedEventsProof;
import dev.igs.crates.admission.ForgeAdmissionProof;

public final class DetachedBrowserProof {
    private static final String CONFIG="""
        Milestones: {Enabled: true}
        Rewards:
          Rarities:
            common: {Name: Common, Weight: 3}
            rare: {Name: Rare, Weight: 1}
            unused: {Name: Unused, Weight: 99}
        """;
    private static final String KEY="Name: Harvest Key\nVirtual: true\n";
    private static final String HEAD="""
        Name: Harvest Crate
        Permission_Required: false
        Preview: {Enabled: true, Id: default}
        Animation: {Enabled: false, Id: default}
        OpeningCooldown: {Enabled: true, Value: 45}
        OpeningLimits: {Amount: 9}
        Block: {Positions: []}
        Post-Open: {Commands: []}
        CostOptions:
          price:
            Enabled: true
            Name: Harvest Cost
            Entries:
              standard: {Type: key, Key: harvest, Amount: 2}
        Rewards:
          List:
        """;
    private static final String M="""
        Milestones:
          Repeatable: true
          List:
            first: {Openings: 5, Reward_Id: gold}
            later: {Openings: 20, Reward_Id: diamond}
        """;
    private static void ck(String label,boolean yes){if(!yes)throw new AssertionError(label);System.out.println("PASS N "+label);}
    private static String row(String id,String rar,int w,String item,int count){
        return "    "+id+":\n      Type: ITEM\n      Rarity: "+rar+"\n      Weight: "+w+"\n      ItemsData:\n        '0':\n"
         +"          Provider: vanilla\n          Data:\n            DataVersion: 4556\n            Value: '{count:"+count+",id:\"minecraft:"+item+"\"}'\n";
    }
    private static final String BASE=HEAD+row("gold","common",1,"gold_ingot",2)+row("iron","common",3,"iron_ingot",3)+row("diamond","rare",10,"diamond",4);
    private static UpstreamCatalogue one(RegistryAccess r,String source,String key){
        return UpstreamCatalogue.parse(CONFIG,Map.of("harvest",key),Map.of("harvest",source));
    }
    private static boolean refuses(Runnable a,String category){
        try{a.run();return false;}catch(IllegalArgumentException valid){return valid.getMessage().equals("Unsupported ExcellentCrates input: "+category);}
    }
    private static List<String> lore(ItemStack stack){return stack.getOrCreateTagElement("display").getList("Lore",Tag.TAG_STRING).stream().map(n->Objects.requireNonNull(Component.Serializer.fromJson(n.getAsString())).getString()).toList();}
    private static boolean completion(CommandDispatcher<CommandSourceStack>d,String x,CommandSourceStack s,String need){
        return d.getCompletionSuggestions(d.parse(x,s)).join().getList().stream().anyMatch(i->need.equals(i.getText()));
    }
    private static boolean denied(CommandDispatcher<CommandSourceStack>d,String text,CommandSourceStack source){
        try{return d.execute(text,source)==0;}catch(CommandSyntaxException denied){return true;}
    }
    static final class Feedback implements CommandSource {
        final List<String> seen=new ArrayList<>();
        @Override public void sendSystemMessage(Component c){seen.add(c.getString());}
        @Override public boolean acceptsSuccess(){return true;}
        @Override public boolean acceptsFailure(){return true;}
        @Override public boolean shouldInformAdmins(){return false;}
        CommandSourceStack source(int role){
            return new CommandSourceStack(this,Vec3.ZERO,Vec2.ZERO,null,role,"detached-review",Component.literal("detached-review"),null,null);
        }
    }
    private static String custom(String setting,String extra){
        String line="      Custom_Preview: ";
        String insertion=(setting==null?"":line+setting+"\n")+extra;
        return BASE.replace("    gold:\n","    gold:\n"+insertion)+M;
    }
    // Exercise the released-loader registry/containers, without signing in or invoking a crate opening.
    private static void customChecks(RegistryAccess nativeRegistry) {
        String icon="      PreviewData:\n        Provider: vanilla\n        Data:\n          DataVersion: 4556\n          Value: '{count:3,id:\"minecraft:emerald\"}'\n";
        var src=custom("true",icon);
        var c=one(nativeRegistry,src,KEY).crate("harvest").orElseThrow();
        var reward=c.odds().get(0).reward();
        ck("CP01 explicit custom item selects exact emerald item and count",reward.preview().item().equals("minecraft:emerald")&&reward.preview().count()==3);
        ck("CP02 actual reward remains separately identified as two gold despite three-emerald icon",reward.contents().get(0).item().equals("minecraft:gold_ingot")&&reward.contents().get(0).count()==2);
        var inv=new Inventory(null);inv.setItem(0,new ItemStack(Items.IRON_INGOT,9));
        var ui=new PreviewMenu(13,inv,null,p->false,c,PreviewMenu.View.REWARDS);
        var milestone=new PreviewMenu(14,inv,null,p->false,c,PreviewMenu.View.MILESTONES);
        ck("CP03 native reward slot uses display item, preserves preview odds",ui.getSlot(0).getItem().getItem()==Items.EMERALD&&ui.getSlot(0).getItem().getCount()==3&&lore(ui.getSlot(0).getItem()).contains("Configured odds: 18.750000%"));
        ck("CP04 native milestone threshold uses upstream custom icon without promising it as a reward",milestone.getSlot(0).getItem().getItem()==Items.EMERALD&&lore(milestone.getSlot(0).getItem()).contains("Configured display icon, not a grant.")&&lore(milestone.getSlot(0).getItem()).contains("Configured threshold: 5 openings"));
        ck("CP05 milestone actual content retained independently of UI icon",c.milestones().endpoints().get(0).contents().equals(reward.contents())&&c.milestones().endpoints().get(0).preview().equals(reward.preview()));
        ck("CP06 unrelated native reward, milestone, price and odds unchanged",ui.getSlot(1).getItem().getItem()==Items.IRON_INGOT&&milestone.getSlot(1).getItem().getItem()==Items.DIAMOND&&c.prices().get(0).entries().get(0).amount()==2&&c.odds().get(0).chance()==.1875);
        ck("CP07 explicit false chooses first content even if valid distinct icon configured",one(nativeRegistry,custom("false",icon),KEY).crate("harvest").orElseThrow().odds().get(0).reward().preview().equals(reward.contents().get(0)));
        ck("CP08 missing switch defaults to false as in upstream loadAdditional",one(nativeRegistry,custom(null,icon),KEY).crate("harvest").orElseThrow().odds().get(0).reward().preview().equals(reward.contents().get(0)));
        ck("CP09 missing enabled icon refuses instead of presenting invented item",refuses(()->one(nativeRegistry,custom("true",""),KEY),"CUSTOM_PREVIEW_MISSING"));
        ck("CP10 wrong data version on explicit icon refuses",refuses(()->one(nativeRegistry,custom("true",icon.replace("4556","3955")),KEY),"ITEM_DATA_VERSION"));
        ck("CP11 disabled but unrepresentable icon provider not silently discarded",refuses(()->one(nativeRegistry,custom("false",icon.replace("vanilla","missing")),KEY),"ITEM_PROVIDER"));
        ck("CP12 custom display cannot hide malformed real contents",refuses(()->one(nativeRegistry,src.replace("minecraft:gold_ingot","minecraft:unlisted"),KEY),"NATIVE_ITEM"));
        ck("CP13 quoted nonboolean switch cannot silently select a different icon",refuses(()->one(nativeRegistry,custom("'true'",icon),KEY),"BOOLEAN"));
        ck("CP14 native display stacks are independent from milestone and underlying catalogue",ui.getSlot(0).getItem()!=milestone.getSlot(0).getItem()&&reward.preview().nativeStack()!=ui.getSlot(0).getItem());
        ui.getSlot(0).getItem().shrink(1);
        ck("CP15 divergent native UI copy does not alter second view, personal inventory, or real reward plan",milestone.getSlot(0).getItem().getCount()==3&&inv.getItem(0).getItem()==Items.IRON_INGOT&&inv.getItem(0).getCount()==9&&reward.contents().get(0).nativeStack().getCount()==2&&reward.preview().nativeStack().getCount()==3);
    }
    private static String additional(String id,String item,int n){
        return "        '"+id+"':\n          Provider: vanilla\n          Data:\n            DataVersion: 4556\n            Value: '{count:"+n+",id:\"minecraft:"+item+"\"}'\n";
    }
    private static void priceChecks(RegistryAccess nativeRegistry){
        int start=BASE.indexOf("CostOptions:"),end=BASE.indexOf("Rewards:",start);
        String v="    Enabled: true\n    Name: Twin Keys\n    Entries:\n      0: {Type: key, Key: harvest, Amount: 2}\n      1: {Type: key, Key: frost, Amount: 3}\n";
        String second="  solo:\n    Enabled: true\n    Name: Frost Pass\n    Icon: {Provider: vanilla, Data: {DataVersion: 4556, Value: '{count:2,id:\"minecraft:diamond\"}'}}\n    Entries:\n      cost: {Type: key, Key: frost, Amount: 6}\n";
        String both="CostOptions:\n  twin:\n"+v+second;
        java.util.function.Function<String,UpstreamCatalogue.Crate> parse=mid->UpstreamCatalogue.parse(CONFIG,
            Map.of("harvest",KEY,"frost","Name: Frost Key\nVirtual: true\n"),Map.of("harvest",BASE.substring(0,start)+mid+BASE.substring(end)+M)).crate("harvest").orElseThrow();
        var c=parse.apply(both);
        var inv=new Inventory(null);inv.setItem(0,new ItemStack(Items.IRON_INGOT,7));
        var ui=new PreviewMenu(23,inv,null,p->false,c,PreviewMenu.View.PRICES);
        var main=new PreviewMenu(24,inv,null,p->false,c,PreviewMenu.View.REWARDS);
        ck("PO01 two independent alternatives retain distinct IDs instead of merging prices",c.prices().stream().map(UpstreamCatalogue.Price::id).toList().equals(List.of("twin","solo")));
        ck("PO02 conjunctive entries retain separate quantities and linked key IDs",c.prices().get(0).entries().stream().map(x->x.key().id()+":"+x.amount()).toList().equals(List.of("harvest:2","frost:3")));
        ck("PO03 native option slots show configured names and icon or neutral paper",ui.currentView()==PreviewMenu.View.PRICES&&ui.getSlot(0).getItem().getItem()==Items.PAPER&&ui.getSlot(1).getItem().getItem()==Items.DIAMOND&&ui.getSlot(1).getItem().getCount()==2&&ui.getSlot(1).getItem().getHoverName().getString().equals("Frost Pass"));
        ck("PO04 native detail distinguishes AND within option from OR across slots",lore(ui.getSlot(0).getItem()).equals(List.of("All entries in this option are required:","2 x Harvest Key [harvest]","3 x Frost Key [frost]","Read-only. No balance check or payment."))&&lore(ui.getSlot(49).getItem()).contains("Each slot is a separate payment alternative."));
        ck("PO05 existing reward preview shows price navigation and never calls multiple options free",main.getSlot(48).getItem().getHoverName().getString().equals("View configured payment options")&&lore(main.getSlot(49).getItem()).contains("Configured payment options: 2 (see price details)")&&main.getSlot(0).getItem().getItem()==Items.GOLD_INGOT);
        var subset=parse.apply(both.replace("solo:\n    Enabled: true","solo:\n    Enabled: false"));
        ck("PO06 fully validated disabled alternative absent from visible prices",subset.prices().size()==1&&subset.prices().get(0).id().equals("twin"));
        ck("PO07 all disabled options cannot be mislabelled as free",refuses(()->parse.apply(both.replace("Enabled: true","Enabled: false")),"NO_ENABLED_PRICE"));
        ck("PO08 unresolvable key anywhere in alternative refuses entire preview",refuses(()->parse.apply(both.replace("Key: frost, Amount: 6","Key: absent, Amount: 6")),"UNRESOLVED_KEY"));
        ck("PO09 duplicate key in one option is refused, not counted twice or merged",refuses(()->parse.apply(both.replace("Key: frost, Amount: 3","Key: harvest, Amount: 3")),"DUPLICATE_PRICE_KEY"));
        ck("PO10 currency alternative is never dropped or presented as a virtual key",refuses(()->parse.apply(both.replace("cost: {Type: key","cost: {Type: currency")),"CURRENCY_OR_ITEM_COST"));
        ck("PO11 invalid unused icon refuses closed rather than representing partial pricing",refuses(()->parse.apply(both.replace("Enabled: true\n    Name: Frost Pass","Enabled: false\n    Name: Frost Pass").replace("Provider: vanilla","Provider: external")),"ITEM_PROVIDER"));
        ck("PO12 oversize alternative list fails as a whole without truncation",refuses(()->parse.apply("CostOptions:\n"+java.util.stream.IntStream.range(0,10).mapToObj(i->"  p"+i+":\n"+v).collect(java.util.stream.Collectors.joining())),"COST_OPTIONS_BOUNDS"));
        var free=parse.apply("CostOptions: {}\n");
        var freeUi=new PreviewMenu(25,inv,null,p->false,free,PreviewMenu.View.PRICES);
        ck("PO13 real empty option set has no price menu and retains clear free label",freeUi.currentView()==PreviewMenu.View.REWARDS&&freeUi.getSlot(48).getItem().isEmpty()&&lore(freeUi.getSlot(49).getItem()).contains("Configured cost: none"));
        for(ClickType click:ClickType.values())ui.clicked(1,0,click,null);
        ck("PO14 detached cost view cannot take price icon or alter player inventory",ui.quickMoveStack(null,1).isEmpty()&&ui.getCarried().isEmpty()&&inv.getItem(0).getCount()==7&&ui.getSlot(1).getItem().getCount()==2);
        ck("PO15 empty entry list cannot turn a named option into an apparently free price",refuses(()->parse.apply("CostOptions:\n  x: {Enabled: true, Name: Discount, Entries: {}}\n"),"COST_ENTRIES_BOUNDS"));
        ck("PO16 milestone action shown inside prices targets milestones, not rewards",ui.getSlot(50).getItem().getHoverName().getString().equals("Show configured milestones")&&PreviewMenu.navigationTarget(c,PreviewMenu.View.PRICES,50)==PreviewMenu.View.MILESTONES);
        ck("PO17 price button opens prices from milestones and returns to rewards from price view",PreviewMenu.navigationTarget(c,PreviewMenu.View.MILESTONES,48)==PreviewMenu.View.PRICES&&PreviewMenu.navigationTarget(c,PreviewMenu.View.PRICES,48)==PreviewMenu.View.REWARDS);
        ck("PO18 reward slots are not navigational and absent cost button cannot expose prices",PreviewMenu.navigationTarget(c,PreviewMenu.View.PRICES,1)==PreviewMenu.View.PRICES&&PreviewMenu.navigationTarget(free,PreviewMenu.View.REWARDS,48)==PreviewMenu.View.REWARDS);
    }
    private static void bundleChecks(RegistryAccess nativeRegistry) {
        var first=row("gold","common",1,"gold_ingot",2);String two=additional("1","iron_ingot",4);
        String three=additional("2","diamond",5);String bundle=BASE.replace(first,first+two+three)+M;
        var cfg=one(nativeRegistry,bundle,KEY).crate("harvest").orElseThrow();
        var rr=cfg.odds().get(0).reward();var content=rr.contents();
        ck("BP01 sequential bundle keeps distinct ordered identifiers and amounts",content.stream().map(UpstreamCatalogue.Picture::item).toList().equals(List.of("minecraft:gold_ingot","minecraft:iron_ingot","minecraft:diamond"))&&content.stream().map(UpstreamCatalogue.Picture::count).toList().equals(List.of(2,4,5)));
        ck("BP02 ordinary bundle preview remains first content and retains one reward weight",rr.preview().equals(content.get(0))&&cfg.odds().size()==3&&cfg.odds().get(0).chance()==.1875);
        var inv=new Inventory(null);
        var rewards=new PreviewMenu(9,inv,null,p->false,cfg,PreviewMenu.View.REWARDS);
        var m=new PreviewMenu(10,inv,null,p->false,cfg,PreviewMenu.View.MILESTONES);
        var lines=List.of("Configured bundle: 3 stacks","2 x minecraft:gold_ingot","4 x minecraft:iron_ingot","5 x minecraft:diamond");
        ck("BP03 actual reward slot preserves bundled contents as ordered literal lore",java.util.Collections.indexOfSubList(lore(rewards.getSlot(0).getItem()),lines)>=0&&rewards.getSlot(0).getItem().getItem()==Items.GOLD_INGOT);
        ck("BP04 actual milestone slot preserves same ordered bundle without treating contents as multiple milestones",cfg.milestones().endpoints().size()==2&&cfg.milestones().endpoints().get(0).contents().equals(content)&&java.util.Collections.indexOfSubList(lore(m.getSlot(0).getItem()),lines)>=0);
        String icon="      PreviewData:\n        Provider: vanilla\n        Data:\n          DataVersion: 4556\n          Value: '{count:7,id:\"minecraft:emerald\"}'\n";
        String customBundle=bundle.replace("    gold:\n","    gold:\n      Custom_Preview: true\n"+icon);
        var customCfg=one(nativeRegistry,customBundle,KEY).crate("harvest").orElseThrow();
        var customUi=new PreviewMenu(11,inv,null,p->false,customCfg,PreviewMenu.View.REWARDS);
        ck("BP05 custom icon overrides first stack only for display; bundle unchanged",customUi.getSlot(0).getItem().getItem()==Items.EMERALD&&customUi.getSlot(0).getItem().getCount()==7&&customCfg.odds().get(0).reward().contents().equals(content)&&java.util.Collections.indexOfSubList(lore(customUi.getSlot(0).getItem()),lines)>=0);
        int split=first.indexOf("        '0':");
        var rev=BASE.replace(first,first.substring(0,split)+three+first.substring(split)+two);
        var alternate=one(nativeRegistry,rev,KEY).crate("harvest").orElseThrow().odds().get(0).reward();
        ck("BP06 reordered input uses upstream observed encounter order instead of sorting by numeric key",alternate.preview().item().equals("minecraft:diamond")&&alternate.contents().get(1).item().equals("minecraft:gold_ingot"));
        ck("BP07 corrupt later stack cannot be masked by valid custom icon",refuses(()->one(nativeRegistry,customBundle.replace("minecraft:iron_ingot","minecraft:unlisted"),KEY),"NATIVE_ITEM"));
        ck("BP08 sparse noncanonical position keys refused rather than guessed",refuses(()->one(nativeRegistry,bundle.replace("        '1':","        '3':"),KEY),"ITEM_BUNDLE_INDEX"));
        ck("BP09 repeated descriptor retained as a distinct content row without coalescing",one(nativeRegistry,BASE.replace(first,first+additional("1","gold_ingot",2)),KEY).crate("harvest").orElseThrow().odds().get(0).reward().contents().equals(List.of(content.get(0),content.get(0))));
        var many=new StringBuilder(first);for(int i=1;i<27;i++)many.append(additional(""+i,"iron_ingot",i));
        ck("BP10 twenty-seven bounded stacks all retained",one(nativeRegistry,BASE.replace(first,many),KEY).crate("harvest").orElseThrow().odds().get(0).reward().contents().size()==27);
        ck("BP11 twenty-eighth stack refuses complete source instead of partial listing",refuses(()->one(nativeRegistry,BASE.replace(first,many.toString()+additional("27","diamond",1)),KEY),"ITEM_BUNDLE_BOUNDS"));
        boolean immutable=false;try{content.add(content.get(0));}catch(UnsupportedOperationException good){immutable=true;}
        ck("BP12 retained bundle is immutable and no menu grants items to inventory",immutable&&inv.isEmpty()&&rewards.quickMoveStack(null,0).isEmpty()&&rewards.getCarried().isEmpty());
    }
    public static void main(String[] args)throws Exception{
        runFixture(Path.of(args[0]),args);
    }
    public static void runFixture(Path fixtureRoot,String[] args)throws Exception{
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
        var nativeRegistry=RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var table=UpstreamCatalogue.parse(CONFIG,Map.of("harvest",KEY),
            Map.of("harvest",BASE+M,"no_details_canary",BASE));
        var approved=table.crate("harvest").orElseThrow();
        ck("exact official Forge legacy stock ItemStack and Java17/DataVersion 3465 used, with no detached world or EULA",
            SharedConstants.getCurrentVersion().getDataVersion().getVersion()==3465&&Runtime.version().feature()==17
            &&ItemStack.class.getProtectionDomain().getCodeSource().getLocation().toString().endsWith("server-1.20.1-20230612.114412-srg.jar")
            &&Files.notExists(Path.of("eula.txt"))&&Files.notExists(Path.of("world")));
        ck("native official registry resolves exact safe item metadata and independent item instances",approved.odds().get(0).reward().contents().get(0).nativeStack().getItem()==Items.GOLD_INGOT
            &&approved.odds().get(approved.odds().size()-1).reward().contents().get(0).nativeStack().getCount()==4
            &&approved.odds().get(approved.odds().size()-1).reward().contents().get(0).nativeStack()!=approved.odds().get(approved.odds().size()-1).reward().contents().get(0).nativeStack());
        ck("same shared rarity model and configured cost/limits visible; no unused rarity chance",
            approved.prices().get(0).entries().get(0).amount()==2&&approved.cooldownSeconds()==45&&approved.openingLimit()==9
            &&approved.odds().stream().map(UpstreamCatalogue.Odds::chance).toList().equals(List.of(.1875,.5625,.25)));
        ck("same approved native milestone thresholds, explicit repeat flag and no fallback for other crates",
            approved.milestones().repeats()&&approved.milestones().endpoints().stream().map(UpstreamCatalogue.Milestone::threshold).toList().equals(List.of(5,20))
            &&!table.crate("no_details_canary").orElseThrow().milestones().visible());
        var physicalRow=one(nativeRegistry,BASE.replace("Amount: 2}","Amount: 1}"),"Name: Physical\nVirtual: false\nItemData: {Provider: vanilla, Data: {DataVersion: 4556, Value: '{count:1,id:\"minecraft:tripwire_hook\"}'}}\n")
            .crate("harvest").orElseThrow();
        ck("imported physical fee stays outside the virtual payment planner",
            physicalRow.prices().get(0).entries().get(0).key().physical() && ConfiguredOffer.from(physicalRow).isEmpty());
        ck("unsupported physical key and actual item/currency costs never become zero-cost authoring",
            refuses(()->one(nativeRegistry,BASE,KEY.replace("true","false")),"PHYSICAL_KEY")
            &&refuses(()->one(nativeRegistry,BASE.replace("Type: key","Type: item"),KEY),"CURRENCY_OR_ITEM_COST")
            &&refuses(()->one(nativeRegistry,BASE.replace("Type: key","Type: currency"),KEY),"CURRENCY_OR_ITEM_COST"));
        ck("unsupported animations and material crate positions are not advertised as available features",
            refuses(()->one(nativeRegistry,BASE.replace("Animation: {Enabled: false","Animation: {Enabled: true"),KEY),"ANIMATION")
            &&refuses(()->one(nativeRegistry,BASE.replace("Positions: []","Positions: [world]"),KEY),"UNSUPPORTED_LIST"));
        ck("unsupported post-open shell-like commands, reward command types and source permission plugins are refused",
            refuses(()->one(nativeRegistry,BASE.replace("Commands: []","Commands: [echo]"),KEY),"UNSUPPORTED_LIST")
            &&refuses(()->one(nativeRegistry,BASE.replace("Type: ITEM","Type: COMMAND"),KEY),"REWARD_TYPE")
            &&refuses(()->one(nativeRegistry,BASE.replace("Permission_Required: false","Permission_Required: true"),KEY),"PERMISSION_PROVIDER"));
        ck("dangling rarity, zero weight and foreign source version fail closed before display",
            refuses(()->one(nativeRegistry,BASE.replace("Rarity: common","Rarity: absent"),KEY),"UNRESOLVED_RARITY")
            &&refuses(()->one(nativeRegistry,BASE.replace("Weight: 1","Weight: 0"),KEY),"WEIGHT")
            &&refuses(()->one(nativeRegistry,BASE.replace("DataVersion: 4556","DataVersion: 3955"),KEY),"ITEM_DATA_VERSION"));
        customChecks(nativeRegistry);
        bundleChecks(nativeRegistry);
        ContentsGridCases.run(HEAD.replace("Amount: 2}","Amount: 1}"),s->one(nativeRegistry,s,KEY).crate("harvest").orElseThrow(),
            (inv,crate,origin)->new PreviewMenu(19,inv,null,p->false,crate,origin),DetachedBrowserProof::lore);
        priceChecks(nativeRegistry);
        CatalogueOddsContract.run((settings,source)->{
            var row=UpstreamCatalogue.parse(settings,Map.of(),Map.of("sample",source)).crate("sample").orElseThrow();
            var invProbe=new Inventory(null);
            var ui=new PreviewMenu(29,invProbe,null,p->false,row,PreviewMenu.View.REWARDS);
            var visible=new ArrayList<CatalogueOddsContract.Visible>();
            for(int i=0;i<row.odds().size();i++){
                var option=row.odds().get(i);
                var label=lore(ui.getSlot(i).getItem()).stream().filter(line->line.startsWith("Configured odds: ")).findFirst().orElseThrow();
                visible.add(new CatalogueOddsContract.Visible(option.reward().id(),option.chance(),label));
            }
            return visible;
        });
        var inv=new Inventory(null);var reserved=new ItemStack(Items.EMERALD,6);inv.setItem(0,reserved.copy());
        var rewards=new PreviewMenu(7,inv,null,p->true,approved,PreviewMenu.View.REWARDS);
        var milestones=new PreviewMenu(8,inv,null,p->true,approved,PreviewMenu.View.MILESTONES);
        ck("detached real ChestMenu and native item components build own read-only configured odds and milestone icons without fabricating a player",
            rewards.getRowCount()==6&&lore(rewards.getSlot(0).getItem()).contains("Configured odds: 18.750000%")
            &&lore(rewards.getSlot(49).getItem()).contains("Configured cost: 2 virtual key(s) of Harvest Key")
            &&milestones.getSlot(0).getItem().getItem()==Items.GOLD_INGOT&&milestones.getSlot(1).getItem().getItem()==Items.DIAMOND
            &&milestones.currentView()==PreviewMenu.View.MILESTONES);
        for(var action:ClickType.values())for(int slot:new int[]{0,45,50,53,54,81,-999})rewards.clicked(slot,0,action,null);
        ck("absent player can neither make native menu valid nor click, take, or move a reward into personal slots",
            !rewards.stillValid(null)&&!milestones.stillValid(null)&&rewards.previewPage()==0&&rewards.getCarried().isEmpty()
            &&rewards.quickMoveStack(null,0).isEmpty()&&ItemStack.matches(reserved,inv.getItem(0))&&rewards.getSlot(0).getItem().getCount()==2);
        var normal=new Feedback();var staffFeedback=new Feedback();
        var user=normal.source(0);var staff=staffFeedback.source(2);var allowed=new AtomicBoolean(true);var liveStaff=new AtomicBoolean(true);
        var tableNow=new AtomicReference<>(table);var redirects=new int[] {0,0};
        var d=new CommandDispatcher<CommandSourceStack>();
        ck("read-only command kernel mounts on vacant root and has only preview, milestones, list and status",
            ForgePreview.register(d,x->allowed.get(),x->x.hasPermission(2)&&liveStaff.get(),tableNow::get,(x,r)->{redirects[0]++;return 1;},(x,r)->{redirects[1]++;return 1;})
            &&d.getRoot().getChild("igscrates").getChildren().size()==1);
        ck("ordinary permitted callback receives published preview and milestones only, not unknown crate or inactive milestone",
            d.execute("igscrates browse preview harvest",user)==1&&d.execute("igscrates browse preview unknown",user)==0
            &&d.execute("igscrates browse milestones harvest",user)==1&&d.execute("igscrates browse milestones no_details_canary",user)==0
            &&Arrays.equals(redirects,new int[]{1,1}));
        ck("raw milestone completion excludes crates with no published milestones",
            completion(d,"igscrates browse milestones har",user,"harvest")&&!completion(d,"igscrates browse milestones no",user,"no_details_canary"));
        ck("ordinary level zero source sees no staff command or data; staff aggregate reveals no private crate identifiers",
            !completion(d,"igscrates browse sta",user,"status")&&denied(d,"igscrates browse status",user)
            &&completion(d,"igscrates browse sta",staff,"status")&&d.execute("igscrates browse status",staff)==1
            &&staffFeedback.seen.equals(List.of("Approved crate previews: 2. Configured milestone views: 1. " + ("enabled".equals(System.getenv("IGS_CRATES_PLAY")) ? "Ledger play enabled. Use /igscrates play inbox." : "Openings disabled."))));
        var stale=d.parse("igscrates browse status",staff);var hint=d.parse("igscrates browse sta",staff);
        liveStaff.set(false);
        ck("fresh permission loss invalidates captured level-2 source at execute and hinted status, without leaking viewer scoped counts",
            d.execute(stale)==0&&d.getCompletionSuggestions(hint).join().getList().stream().noneMatch(x->x.getText().equals("status"))
            &&staffFeedback.seen.size()==1);
        var pre=d.parse("igscrates browse preview harvest",user);
        allowed.set(false);
        ck("revoked current viewer loses existing parse/callback and raw tab completion",d.execute(pre)==0
            &&!completion(d,"igscrates browse preview har",user,"harvest")&&Arrays.equals(redirects,new int[]{1,1}));
        allowed.set(true);liveStaff.set(true);tableNow.set(UpstreamCatalogue.empty());
        ck("empty replacement snapshot is used immediately without stale preview or milestone disclose",
            d.execute("igscrates browse preview harvest",user)==0&&d.execute("igscrates browse status",staff)==1
            &&staffFeedback.seen.get(staffFeedback.seen.size()-1).equals("Approved crate previews: 0. Configured milestone views: 0. " + ("enabled".equals(System.getenv("IGS_CRATES_PLAY")) ? "Ledger play enabled. Use /igscrates play inbox." : "Openings disabled.")));
        tableNow.set(table);
        ck("duplicate registration, open, grant or claim commands are refused in the exact command kernel",
            !ForgePreview.register(d,x->true,x->true,()->table,(s,r)->7,(s,r)->8)
            &&denied(d,"igscrates browse open harvest",staff)&&denied(d,"igscrates grant harvest",staff)&&denied(d,"igscrates browse claim harvest",staff));
        var redirect=new CommandDispatcher<CommandSourceStack>();var branch=redirect.register(LiteralArgumentBuilder.<CommandSourceStack>literal("foreign")
            .then(LiteralArgumentBuilder.<CommandSourceStack>literal("alias_target").executes(x->13)));
        var foreign=redirect.register(LiteralArgumentBuilder.<CommandSourceStack>literal("igscrates").redirect(branch));
        ck("foreign redirect and foreign argument node entirely untouched, no workaround namespace",
            !ForgePreview.register(redirect,x->true,x->true,()->table,(s,r)->0,(s,r)->0)&&foreign.getRedirect()==branch&&foreign.getChild("browse")==null
            &&redirect.execute("igscrates alias_target",user)==13&&redirect.getRoot().getChild("crates")==null);
        var arg=new CommandDispatcher<CommandSourceStack>();var node=RequiredArgumentBuilder.<CommandSourceStack,String>argument("igscrates",StringArgumentType.word()).executes(x->14).build();
        arg.getRoot().addChild(node);
        ck("foreign argument node cannot be merged or replaced",!ForgePreview.register(arg,x->true,x->true,()->table,(s,r)->0,(s,r)->0)
            &&arg.getRoot().getChild("igscrates")==node&&node.getChild("browse")==null&&arg.execute("foreign",user)==14);
        var delivery = new Inventory(null);
        for (int slot=0;slot<35;slot++) delivery.setItem(slot,new ItemStack(Items.IRON_INGOT,3));
        String bundle="minecraft:diamond/2,minecraft:emerald/5";
        ck("delivery refuses partial bundle without modifying any slot",
            !ForgePreview.grant(delivery,bundle)&&delivery.getItem(35).isEmpty()&&delivery.getItem(0).getCount()==3);
        delivery.setItem(34,ItemStack.EMPTY);
        ck("delivery inserts exact stacks only into empty slots",
            ForgePreview.grant(delivery,bundle)&&delivery.getItem(34).getItem()==Items.DIAMOND
                &&delivery.getItem(34).getCount()==2&&delivery.getItem(35).getItem()==Items.EMERALD
                &&delivery.getItem(35).getCount()==5&&delivery.getItem(33).getCount()==3);
        delivery.setItem(1,ItemStack.EMPTY);
        var serial=java.util.UUID.randomUUID();
        ck("physical key retains server serial and native hook type",
            ForgePreview.grant(delivery,"voucher/normal/"+serial)&&delivery.getItem(1).getItem()==Items.TRIPWIRE_HOOK
                &&delivery.getItem(1).getHoverName().getString().equals("IGS Key normal "+serial));
        var nativeCopy=fixtureRoot.resolve("reviewed-copy");
        Files.createDirectories(nativeCopy.resolve("keys"));Files.createDirectory(nativeCopy.resolve("crates"));
        Files.writeString(nativeCopy.resolve("config.yml"),CONFIG);Files.writeString(nativeCopy.resolve("keys/harvest.yml"),KEY);
        var p=nativeCopy.resolve("crates/harvest.yml");Files.writeString(p,BASE+M);
        ck("real file read takes only validated copied authoring source and leaves exact bytes unchanged",
            UpstreamCatalogue.read(nativeCopy).crate("harvest").orElseThrow().milestones().visible()&&Files.readString(p).equals(BASE+M));
        DetachedEventsProof.run(nativeRegistry,staffFeedback.source(4));
        Files.delete(p);Files.createSymbolicLink(p,nativeCopy.resolve("config.yml"));
        boolean blocked=false;try{UpstreamCatalogue.read(nativeCopy);}catch(java.io.IOException refused){blocked=true;}
        ck("symlinked authoring config cannot reach unrelated source files",blocked);
        var buf=new FriendlyByteBuf(Unpooled.buffer());
        try{
            var packet=new ClientboundOpenScreenPacket(15,MenuType.GENERIC_9x6,Component.literal("Configured preview"));
            packet.write(buf);var decoded=new ClientboundOpenScreenPacket(buf);
            ck("stock Forge 1.20.1 actual native menu type, id and title have a vanilla wire roundtrip with no client patch",
                decoded.getContainerId()==15&&decoded.getType()==MenuType.GENERIC_9x6&&decoded.getTitle().getString().equals("Configured preview"));
            buf.clear();
            var items=NonNullList.withSize(54,ItemStack.EMPTY);
            items.set(0,rewards.getSlot(0).getItem().copy());items.set(49,rewards.getSlot(49).getItem().copy());
            var cap=new ClientboundContainerSetContentPacket(15,3,items,ItemStack.EMPTY);
            cap.write(buf);var decodedContent=new ClientboundContainerSetContentPacket(buf);
            ck("actual stock Forge inventory packet keeps exact legacy NBT item/count, bounded display lore, and empty cursor",
                decodedContent.getContainerId()==15&&decodedContent.getStateId()==3&&decodedContent.getItems().size()==54
                &&decodedContent.getItems().get(0).getItem()==Items.GOLD_INGOT&&decodedContent.getItems().get(0).getCount()==2
                &&lore(decodedContent.getItems().get(49)).contains("Configured cost: 2 virtual key(s) of Harvest Key")&&decodedContent.getCarriedItem().isEmpty());
        }finally{buf.release();}
        ForgeAdmissionProof.run(fixtureRoot,Path.of(args[1]));
    }
}
