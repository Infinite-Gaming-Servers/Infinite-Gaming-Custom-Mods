package dev.igs.crates.preview;

import java.util.*;
import java.util.function.Predicate;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

import static dev.igs.crates.preview.UpstreamCatalogue.*;

/** One immutable, owner-bound public catalogue view using the vanilla 9x6 screen. No content can be taken. */
final class PreviewMenu extends ChestMenu {
    static final int PAGE=45, PREV=45, PRICES=48, INFO=49, VIEW=50, NEXT=53;
    enum View {REWARDS,MILESTONES,PRICES}
    private final SimpleContainer surface;
    private final Player owner;
    private final Predicate<Player> current;
    private final Crate crate;
    private final HolderLookup.Provider registries;
    private int page;
    private int detail=-1;
    record Screen(View view,int page,int detail) {
        static Screen start(View view){return new Screen(view,0,-1);}
    }
    private View view;
    PreviewMenu(int syncId,Inventory inventory,Player owner,Predicate<Player> current,Crate crate,HolderLookup.Provider r){
        this(syncId,inventory,owner,current,crate,r,View.REWARDS);
    }
    PreviewMenu(int syncId,Inventory inventory,Player owner,Predicate<Player> current,Crate crate,HolderLookup.Provider r,View view){
        this(syncId,inventory,owner,current,crate,r,Screen.start(view));
    }
    PreviewMenu(int syncId,Inventory inventory,Player owner,Predicate<Player> current,Crate crate,HolderLookup.Provider r,Screen origin){
        this(syncId,inventory,new SimpleContainer(54),owner,current,crate,r,origin);
    }
    private PreviewMenu(int id,Inventory inventory,SimpleContainer contents,Player owner,Predicate<Player> current,Crate crate,HolderLookup.Provider r,Screen origin){
        super(MenuType.GENERIC_9x6,id,inventory,contents,6);
        surface=contents;this.owner=owner;this.current=current;this.crate=crate;registries=r;
        View initial=origin.view();
        view=initial==View.PRICES&&!crate.prices().isEmpty()?View.PRICES:initial==View.MILESTONES&&crate.milestones().visible()?View.MILESTONES:View.REWARDS;
        page=origin.page();detail=origin.detail();
        if(page<0||page>=(size()+PAGE-1)/PAGE||detail< -1||detail>=0&&(detail/PAGE!=page||detail>=size()||view==View.PRICES||!at(crate,view,detail).details()))throw new IllegalArgumentException("Invalid read-only page");
        redraw();
    }
    static ItemStack describe(ItemStack item,String title,List<String> lore){
        if(title!=null)item.set(DataComponents.CUSTOM_NAME,Component.literal(title));
        item.set(DataComponents.LORE,new ItemLore(lore.stream().<Component>map(Component::literal).toList()));return item;
    }
    private static List<String> withContents(List<String> lore,List<Picture> contents){
        if(contents.size()==1)return lore;
        var result=new ArrayList<>(lore);
        result.add("Configured bundle: "+contents.size()+" stacks");
        if(contents.size()<=3)for(var stack:contents)result.add(stack.count()+" x "+stack.item());
        return result;
    }
    private int size(){return view==View.PRICES?crate.prices().size():view==View.REWARDS?crate.odds().size():crate.milestones().endpoints().size();}
    private void redraw(){
        surface.clearContent();
        if(detail>=0){
            var row=at(crate,view,detail);int i=0;
            for(var part:row.contents()){
                surface.setItem(i,describe(part.nativeStack(registries),null,List.of("Item "+(i+1)+" of "+row.contents().size(),"Configured quantity: "+part.count(),"Preview only.")));i++;
            }
            surface.setItem(INFO,describe(new ItemStack(Items.PAPER),"Reward contents: "+row.id(),List.of("No key is spent and no item is granted.")));
            surface.setItem(PREV,describe(new ItemStack(Items.ARROW),"Back to "+(view==View.MILESTONES?"milestones":"rewards"),List.of()));
            return;
        }
        int start=page*PAGE;
        for(int slot=0;slot<PAGE&&start+slot<size();slot++){
            if(view==View.PRICES){
                var option=crate.prices().get(start+slot);
                var details=new ArrayList<String>();
                details.add("All entries in this option are required:");
                for(var e:option.entries())details.add(e.amount()+" x "+(e.key().physical()?"physical ":"")+e.key().name()+" ["+e.key().id()+"]");
                details.add("Read-only. No balance check or payment.");
                var icon=option.icon().map(p->p.nativeStack(registries)).orElseGet(()->new ItemStack(Items.PAPER));
                surface.setItem(slot,describe(icon,option.name(),details));
            }else if(view==View.MILESTONES){
                var row=crate.milestones().endpoints().get(start+slot);
                var lore=new ArrayList<>(List.of("Configured threshold: "+row.threshold()+" openings",
                    "Configured display icon, not a grant.",
                    "No personal progress, cost or claim."));
                if(row.reward().details())lore.add("Click to inspect "+row.contents().size()+" configured stack(s).");
                surface.setItem(slot,describe(row.preview().nativeStack(registries),null,withContents(lore,row.contents())));
            }else{
                var row=crate.odds().get(start+slot);
                var lore=new ArrayList<>(List.of("Configured tier: "+row.reward().tier(),
                    "Configured odds: "+String.format(Locale.ROOT,"%.6f%%",100*row.chance()),
                    "Preview only. No reward or key is transferred."));
                lore.add("Reward ID: "+row.reward().id());
                if(row.reward().details())lore.add("Click to inspect "+row.reward().contents().size()+" configured stack(s).");
                surface.setItem(slot,describe(row.reward().preview().nativeStack(registries),null,withContents(lore,row.reward().contents())));
            }
        }
        var lore=new ArrayList<String>();
        if(view==View.PRICES){
            lore.add("Each slot is a separate payment alternative.");
            lore.add("Only one complete option would be needed.");
            lore.add("This browser cannot select, spend, or open.");
        }else if(view==View.MILESTONES){
            lore.add("Thresholds are exact configured opening counts.");
            lore.add(crate.milestones().repeats()?
                "Configured cycle repeats at "+crate.milestones().finalThreshold()+" openings.":"Configured cycle does not repeat.");
            lore.add("No personal progress or claim is shown.");
        }else{
            if(crate.prices().isEmpty())lore.add("Configured cost: none");
            else if(crate.prices().size()==1&&crate.prices().get(0).entries().size()==1){
                var g=crate.prices().get(0).entries().get(0);
                lore.add("Configured cost: "+g.amount()+(g.key().physical()?" physical key of ":" virtual key(s) of ")+g.key().name());
            }else lore.add("Configured payment options: "+crate.prices().size()+" (see price details)");
            if(crate.cooldownSeconds()>0)lore.add("Configured cooldown: "+crate.cooldownSeconds()+"s");
            if(crate.openingLimit()>0)lore.add("Configured opening limit: "+crate.openingLimit());
            lore.add("No player balance, availability, or opening.");
        }
        lore.add("Page "+(page+1)+" / "+((size()+PAGE-1)/PAGE));
        surface.setItem(INFO,describe(new ItemStack(Items.PAPER),
            view==View.PRICES?"Configured payment options":view==View.MILESTONES?"Configured crate milestones":"Configured crate preview",lore));
        if(!crate.prices().isEmpty())surface.setItem(PRICES,describe(new ItemStack(Items.PAPER),
            view==View.PRICES?"Back to reward previews":"View configured payment options",List.of()));
        if(crate.milestones().visible())surface.setItem(VIEW,describe(new ItemStack(Items.PAPER),
            view==View.MILESTONES?"Show configured reward odds":"Show configured milestones",List.of()));
        if(page>0)surface.setItem(PREV,describe(new ItemStack(Items.ARROW),"Previous page",List.of()));
        if(start+PAGE<size())surface.setItem(NEXT,describe(new ItemStack(Items.ARROW),"Next page",List.of()));
    }
    @Override public boolean stillValid(Player p){return p!=null&&p==owner&&current.test(p);}
    @Override public ItemStack quickMoveStack(Player p,int i){return ItemStack.EMPTY;}
    static View navigationTarget(Crate crate,View from,int slot){
        if(slot==PRICES&&!crate.prices().isEmpty())return from==View.PRICES?View.REWARDS:View.PRICES;
        if(slot==VIEW&&crate.milestones().visible())return from==View.MILESTONES?View.REWARDS:View.MILESTONES;
        return from;
    }
    @Override public void clicked(int slot,int button,ClickType how,Player p){
        // Never call the mutating vanilla handler, including for the player's bottom inventory or cursor.
        if(!stillValid(p)||button!=0||how!=ClickType.PICKUP)return;
        var before=new Screen(view,page,detail);var next=after(crate,before,slot);
        if(!next.equals(before)){view=next.view();page=next.page();detail=next.detail();redraw();broadcastChanges();}
    }
    private static Reward at(Crate c,View v,int i){return v==View.MILESTONES?c.milestones().endpoints().get(i).reward():c.odds().get(i).reward();}
    /** Pure navigation, never an inventory operation. Live clicks reach this only through the owner and click checks above. */
    static Screen after(Crate c,Screen old,int slot){
        View v=old.view();int page=old.page();
        if(old.detail()>=0)return slot==PREV?new Screen(v,page,-1):old;
        int n=v==View.PRICES?c.prices().size():v==View.MILESTONES?c.milestones().endpoints().size():c.odds().size();
        if(v!=View.PRICES&&slot>=0&&slot<PAGE&&page*PAGE+slot<n){
            int i=page*PAGE+slot;if(at(c,v,i).details())return new Screen(v,page,i);
        }
        var dest=navigationTarget(c,v,slot);if(dest!=v)return Screen.start(dest);
        if(slot==NEXT&&(page+1)*PAGE<n)return new Screen(v,page+1,-1);
        if(slot==PREV&&page>0)return new Screen(v,page-1,-1);
        return old;
    }
    int previewPage(){return page;}
    View currentView(){return view;}
}
