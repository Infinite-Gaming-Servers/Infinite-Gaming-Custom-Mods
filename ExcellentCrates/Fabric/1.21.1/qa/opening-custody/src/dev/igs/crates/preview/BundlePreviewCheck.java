package dev.igs.crates.preview;

import java.nio.file.*;
import java.util.*;
import net.minecraft.*;
import static dev.igs.recovery.WeightedOpeningGameTest.checkNew;

/** Exact native server/menu rendering, synthetic GameTest actor. No item grant, login or price writer. */
public final class BundlePreviewCheck {
    private BundlePreviewCheck(){}
    private static final String HEADER="Name: Garden\nPreview: {Enabled: true, Id: default}\nOpeningCooldown: {Enabled: true, Value: 45}\nOpeningLimits: {Amount: 9}\nCostOptions:\n  fee:\n    Enabled: true\n    Name: Single key\n    Entries:\n      first: {Type: key, Key: normal, Amount: 1}\nRewards:\n  List:\n";
    private static final String SETTINGS="Rewards:\n  Rarities:\n    rare: {Name: Rare, Weight: 1}\nMilestones: {Enabled: true}\n";
    private static String entry(String key,int n){return "{Provider: vanilla, Data: {DataVersion: 4556, Value: '{id:\"minecraft:"+key+"\",count:"+n+"}'}}";}
    private static String row(String id,String flag,String picture,List<String> content){
        var s=new StringBuilder("    "+id+":\n      Type: ITEM\n      Rarity: rare\n      Weight: 1\n");
        if(flag!=null)s.append("      Custom_Preview: ").append(flag).append('\n');
        if(picture!=null)s.append("      PreviewData: ").append(picture).append('\n');
        s.append("      ItemsData:\n");for(int i=0;i<content.size();i++)s.append("        '").append(i).append("': ").append(content.get(i)).append('\n');
        return s.toString();
    }
    private static String path(class_1799 s){return class_7923.field_41178.method_10221(s.method_7909()).toString();}
    private static class_1799 slot(PreviewMenu m,int i){return m.method_7611(i).method_7677();}
    private static boolean is(PreviewMenu m,int slot,String id,int n){return is(slot(m,slot),id,n);}
    private static boolean is(class_1799 x,String id,int n){return !x.method_7960()&&path(x).equals("minecraft:"+id)&&x.method_7947()==n;}
    private static List<String> lore(PreviewMenu m,int s){return slot(m,s).method_57825(class_9334.field_49632,class_9290.field_49340).comp_2400().stream().map(class_2561::getString).toList();}
    private static void click(PreviewMenu m,int s,class_3222 owner){m.method_7593(s,0,class_1713.field_7790,owner);}
    private static void ok(int i,String name,boolean pass){checkNew("BP"+String.format(Locale.ROOT,"%02d",i)+" "+name,pass);}
    private static final class Lab{
        final Path root,crate;final class_3222 owner;final class_7225.class_7874 reg;
        Lab(class_3222 p)throws Exception{
            owner=p;reg=p.method_51469().method_8503().method_30611();
            root=Files.createTempDirectory(Path.of(".").toAbsolutePath().normalize(),"bundle-config-");Files.writeString(root.resolve("config.yml"),SETTINGS);
            var keys=Files.createDirectory(root.resolve("keys"));
            Files.writeString(keys.resolve("normal.yml"),"Name: Normal Key\nVirtual: true\n");
            Files.writeString(keys.resolve("bonus.yml"),"Name: Bonus Key\nVirtual: true\n");
            crate=Files.createDirectory(root.resolve("crates")).resolve("garden.yml");
        }
        UpstreamCatalogue.Crate load(String src)throws Exception{return load(HEADER,src);}
        UpstreamCatalogue.Crate load(String header,String src)throws Exception{
            Files.writeString(crate,header+src);
            return UpstreamCatalogue.read(root,reg).crate("garden").orElseThrow();
        }
        boolean refuses(String src,String why)throws Exception{try{load(src);return false;}catch(IllegalArgumentException e){return ("Unsupported ExcellentCrates input: "+why).equals(e.getMessage());}}
        PreviewMenu open(UpstreamCatalogue.Crate c){return new PreviewMenu(7,owner.method_31548(),owner,actor->actor==owner,c,reg);}
    }
    public static void run(class_3222 owner)throws Exception{
        var l=new Lab(owner);var src=List.of(entry("ender_pearl",16),entry("music_disc_13",1),entry("bread",3));
        var delivery = new class_1661(owner);
        for (int slot=0;slot<35;slot++) delivery.method_5447(slot,new UpstreamCatalogue.Picture("minecraft:iron_ingot",3).nativeStack(l.reg));
        String bundle="minecraft:diamond/2,minecraft:emerald/5";
        if (FabricPreview.grant(delivery,bundle,l.reg)||!delivery.method_5438(35).method_7960())
            throw new AssertionError("Partial delivery");
        delivery.method_5447(34,class_1799.field_8037);
        if (!FabricPreview.grant(delivery,bundle,l.reg)||!is(delivery.method_5438(34),"diamond",2)
                ||!is(delivery.method_5438(35),"emerald",5)||!is(delivery.method_5438(33),"iron_ingot",3))
            throw new AssertionError("Bundle delivery");
        var serial=java.util.UUID.randomUUID();
        delivery.method_5447(1,class_1799.field_8037);
        if (!FabricPreview.grant(delivery,"voucher/normal/"+serial,l.reg)
                ||!is(delivery.method_5438(1),"tripwire_hook",1)
                ||!delivery.method_5438(1).method_7964().getString().equals("IGS Key normal "+serial))
            throw new AssertionError("Physical key");
        var custom=row("pack","true",entry("amethyst_shard",7),src);var crate=l.load(custom);var menu=l.open(crate);
        ok(1,"custom icon uses its independent native material and displayed count",is(menu,0,"amethyst_shard",7));
        ok(2,"bundle stays one weighted row and exposes actual reward identity, never a paid offer",
            crate.odds().size()==1&&crate.odds().getFirst().chance()==1d&&ConfiguredOffer.from(crate).isEmpty()
            &&lore(menu,0).contains("Reward ID: pack")&&lore(menu,0).contains("Click to inspect 3 configured stack(s)."));
        click(menu,0,owner);
        ok(3,"native detail grid preserves source order and per-stack counts, including a numbered registry ID",
            is(menu,0,"ender_pearl",16)&&is(menu,1,"music_disc_13",1)&&is(menu,2,"bread",3)&&slot(menu,3).method_7960());
        ok(4,"custom icon cannot be confused with prize contents",lore(menu,1).contains("Item 2 of 3")&&lore(menu,2).contains("Configured quantity: 3")
            &&java.util.stream.IntStream.range(0,3).noneMatch(i->path(slot(menu,i)).equals("minecraft:amethyst_shard")));
        click(menu,1,owner);
        ok(5,"click and shift-transfer cannot collect the displayed stack, alter the cursor or change native player stock",
            menu.method_7601(owner,1).method_7960()&&menu.method_34255().method_7960()&&owner.method_31548().method_5438(0).method_7960()&&is(menu,1,"music_disc_13",1));
        click(menu,PreviewMenu.PREV,owner);ok(6,"Back returns to the same custom reward",is(menu,0,"amethyst_shard",7)&&menu.previewPage()==0);
        var off=l.open(l.load(row("off","false",entry("amethyst_shard",7),src)));
        ok(7,"explicitly disabled custom icon uses the first real content rather than stored PreviewData",is(off,0,"ender_pearl",16));
        var omitted=l.open(l.load(row("omitted",null,entry("amethyst_shard",7),src)));
        ok(8,"omitted custom-preview switch also uses the first real content",is(omitted,0,"ender_pearl",16));
        var one=l.load(row("basic",null,null,List.of(entry("diamond",4))));
        ok(9,"existing plain single-stack paid-shape remains distinct and unaffected",
            ConfiguredOffer.from(one).orElseThrow().describe("basic").orElseThrow().quantity()==4&&is(l.open(one),0,"diamond",4));
        var alt=l.load(row("one","true",entry("paper",8),List.of(entry("diamond",4))));var altMenu=l.open(alt);click(altMenu,0,owner);
        ok(10,"custom preview of one stack has its own contents view without broadening payment eligibility",
            ConfiguredOffer.from(alt).isEmpty()&&is(altMenu,0,"diamond",4)&&slot(altMenu,1).method_7960());
        ok(11,"missing active custom icon rejects rather than displaying a misleading fallback",l.refuses(row("bad","true",null,src),"MISSING_CUSTOM_PREVIEW"));
        ok(12,"unknown target registry icon is refused instead of substituting air",l.refuses(row("bad","true",entry("nonexistent_fixture_item",1),src),"NATIVE_ITEM"));
        ok(13,"native max-stack of sixteen rejects a seventeen-pearl content",l.refuses(row("bad",null,null,List.of(entry("ender_pearl",17))),"NATIVE_ITEM"));
        ok(14,"component-bearing icons remain unsupported rather than silently stripping metadata",
            l.refuses(row("bad","true",entry("paper",1).replace("count:1}","count:1,components:{}}"),src),"ITEM_META"));
        var strip=new ArrayList<String>();for(int i=1;i<=27;i++)strip.add(entry("paper",i));
        var limit=l.open(l.load(row("max",null,null,strip)));click(limit,0,owner);
        ok(15,"all twenty-seven configured slots remain visible as independent stacks",java.util.stream.IntStream.range(0,27).allMatch(i->is(limit,i,"paper",i+1))&&slot(limit,27).method_7960());
        strip.add(entry("paper",28));ok(16,"twenty-eighth content is refused, not truncated",l.refuses(row("many",null,null,strip),"ITEM_BUNDLE"));
        ok(17,"a gap in upstream numeric order cannot silently choose the wrong default icon",l.refuses(custom.replace("'1':","'9': "),"ITEM_ORDER"));
        var milestone=l.open(l.load(custom+"Milestones:\n  Repeatable: false\n  List:\n    stage:\n      Openings: 5\n      Reward_Id: pack\n"));
        click(milestone,PreviewMenu.VIEW,owner);ok(18,"bundled milestone shows the correct configured icon and exact threshold",is(milestone,0,"amethyst_shard",7)&&lore(milestone,0).contains("Configured threshold: 5 openings"));
        click(milestone,0,owner);click(milestone,PreviewMenu.PREV,owner);
        ok(19,"leaving milestone contents restores milestone navigation, not a reward purchase",milestone.currentView()==PreviewMenu.View.MILESTONES&&lore(milestone,0).contains("Configured threshold: 5 openings"));
        var many=new StringBuilder();for(int i=0;i<45;i++)many.append(row(String.format(Locale.ROOT,"r%02d",i),null,null,List.of(entry("diamond",1))));
        var page=l.open(l.load(many.append(custom.replace("    pack:","    zpack:")).toString()));click(page,PreviewMenu.NEXT,owner);click(page,0,owner);click(page,PreviewMenu.PREV,owner);
        ok(20,"return from a last-page bundle restores page two and its selected row",page.previewPage()==1&&is(page,0,"amethyst_shard",7)&&lore(page,0).contains("Reward ID: zpack"));
        var closed=new PreviewMenu(8,owner.method_31548(),owner,ignored->false,crate,l.reg);click(closed,0,owner);
        ok(21,"closed or mismatched session cannot navigate an old details handler",is(closed,0,"amethyst_shard",7)&&closed.method_34255().method_7960());
        encounterOrder(l,owner);
        paymentOptions(l,owner);
    }
    private static void paymentOptions(Lab lab,class_3222 owner)throws Exception{
        String compound="""
              combined:
                Enabled: true
                Name: Combined keys
                Entries:
                  0: {Type: key, Key: bonus, Amount: 2}
                  1: {Type: key, Key: normal, Amount: 3}
            """;
        var rewards=new StringBuilder();
        for(int i=0;i<46;i++)rewards.append(row("prize"+i,null,null,List.of(entry("diamond",1))));
        rewards.append("Milestones:\n  List:\n    prize: {Openings: 5, Reward_Id: prize45}\n");
        var catalogue=lab.load(HEADER.replace("Rewards:\n",compound+"Rewards:\n"),rewards.toString());
        var menu=lab.open(catalogue);
        click(menu,PreviewMenu.NEXT,owner);
        click(menu,PreviewMenu.PRICES,owner);
        checkNew("Payment preview displays separate alternatives and all required keys",
            lore(menu,0).contains("1 x Normal Key [normal]")&&lore(menu,1).containsAll(List.of("2 x Bonus Key [bonus]","3 x Normal Key [normal]")));
        click(menu,1,owner);
        checkNew("Choosing a displayed price cannot select it or move stock",
            lore(menu,1).contains("2 x Bonus Key [bonus]")&&menu.method_7601(owner,1).method_7960()&&menu.method_34255().method_7960());
        click(menu,PreviewMenu.PRICES,owner);
        checkNew("Payment details return to the original reward page",menu.previewPage()==1&&lore(menu,0).contains("Reward ID: prize45"));
        click(menu,PreviewMenu.VIEW,owner);
        click(menu,PreviewMenu.PRICES,owner);
        click(menu,PreviewMenu.PRICES,owner);
        checkNew("Payment details return to the original milestone",menu.currentView()==PreviewMenu.View.MILESTONES&&lore(menu,0).contains("Configured threshold: 5 openings"));
    }
    /** Keep test values attached to their original keys, independently of their position in the YAML. */
    private static String permute(String base,List<String> contents,int... indices){
        var lines=new StringBuilder(base.substring(0,base.indexOf("      ItemsData:"))).append("      ItemsData:\n");
        for(int i:indices)lines.append("        '").append(i).append("': ").append(contents.get(i)).append('\n');
        return lines.toString();
    }
    private static void order(int n,String msg,boolean pass){checkNew("BO"+String.format(Locale.ROOT,"%02d",n)+" "+msg,pass);}
    private static void encounterOrder(Lab l,class_3222 owner)throws Exception{
        var stock=List.of(entry("diamond",2),entry("iron_ingot",5),entry("emerald",3));
        var row=row("rotated",null,null,stock);
        var rotated=permute(row,stock,2,0,1);
        var c=l.load(rotated);var m=l.open(c);
        order(1,"first encountered key 2 supplies the default icon and count, not key 0",is(m,0,"emerald",3));
        click(m,0,owner);
        order(2,"actual grid follows 2,0,1 with values attached to the correct keys",is(m,0,"emerald",3)&&is(m,1,"diamond",2)&&is(m,2,"iron_ingot",5));
        var custom=permute(row("rotated","true",entry("bread",8),stock),stock,1,2,0);
        var customMenu=l.open(l.load(custom));boolean cover=is(customMenu,0,"bread",8);click(customMenu,0,owner);
        order(3,"independent custom icon does not reorder 1,2,0 contents",cover&&is(customMenu,0,"iron_ingot",5)&&is(customMenu,1,"emerald",3)&&is(customMenu,2,"diamond",2));
        var ms=l.open(l.load(rotated+"Milestones:\n  Repeatable: false\n  List:\n    prize: {Openings: 5, Reward_Id: rotated}\n"));click(ms,PreviewMenu.VIEW,owner);
        boolean milestoneIcon=is(ms,0,"emerald",3);click(ms,0,owner);boolean milestoneContent=is(ms,1,"diamond",2);click(ms,PreviewMenu.PREV,owner);
        order(4,"milestone reference opens the rotated bundle and returns to the same threshold",milestoneIcon&&milestoneContent&&lore(ms,0).contains("Configured threshold: 5 openings"));
        var same=new ArrayList<String>();int[] reversed=new int[27];for(int i=0;i<27;i++){same.add(entry("paper",i+1));reversed[i]=26-i;}
        var full=l.open(l.load(permute(row,same,reversed)));click(full,0,owner);
        order(5,"reverse-order 27-slot bundle preserves all counts without lexicographic or numerical sorting",
            java.util.stream.IntStream.range(0,27).allMatch(i->is(full,i,"paper",27-i))&&slot(full,27).method_7960());
        var unquoted=l.open(l.load(rotated.replace("'2':","2:").replace("'1':","1:")));click(unquoted,0,owner);
        order(6,"mixed integer and string YAML keys keep encounter order after normalization",is(unquoted,0,"emerald",3)&&is(unquoted,1,"diamond",2)&&is(unquoted,2,"iron_ingot",5));
        order(7,"shifted contiguous range with no zero fails closed",l.refuses(rotated.replace("'0':","'3':"),"ITEM_ORDER"));
        order(8,"internal hole in an unsorted section rejects instead of compacting",l.refuses(rotated.replace("'1':","'4':"),"ITEM_ORDER"));
        order(9,"noncanonical zero-padded quoted key cannot stand for the missing canonical key",l.refuses(rotated.replace("'1':","'01':"),"ITEM_ORDER"));
        order(10,"duplicate normalized key across integer/string YAML types cannot hide a stack",l.refuses(rotated.replace("'1':","0:"),"DUPLICATE_INDEX"));
        order(11,"duplicate raw YAML section key rejects before replacing the first item",l.refuses(rotated.replace("'1':","'0':"),"YAML_SHAPE"));
        order(12,"a nonnumeric name cannot enter the numeric key set",l.refuses(rotated.replace("'1':","'last':"),"ITEM_ORDER"));
        var next=l.open(l.load(permute(row,stock,1,0,2)));
        order(13,"a freshly loaded permutation changes its icon but not the existing menu snapshot",is(next,0,"iron_ingot",5)&&is(m,0,"emerald",3)&&is(m,1,"diamond",2));
        order(14,"permuted bundles of otherwise payable plain materials still have no economic projection",ConfiguredOffer.from(c).isEmpty());
        order(15,"unrecognized registry entry in the middle is never skipped to shorten a permuted bundle",
            l.refuses(rotated.replace("minecraft:diamond","minecraft:missing_fixture"),"NATIVE_ITEM"));
    }
}
