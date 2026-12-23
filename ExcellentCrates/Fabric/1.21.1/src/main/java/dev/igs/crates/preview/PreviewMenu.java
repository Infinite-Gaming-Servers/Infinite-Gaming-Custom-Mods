package dev.igs.crates.preview;

import java.util.*;
import java.util.function.Predicate;
import net.minecraft.*;

import static dev.igs.crates.preview.UpstreamCatalogue.*;

/** One immutable, owner-bound public catalogue view using the vanilla 9x6 screen. No content can be taken. */
final class PreviewMenu extends class_1707 {
    static final int PAGE=45, PREV=45, PRICES=48, INFO=49, VIEW=50, NEXT=53;
    enum View {REWARDS,MILESTONES}
    private final class_1277 surface;
    private final class_1657 owner;
    private final Predicate<class_1657> current;
    private final Crate crate;
    private final Optional<ConfiguredOffer.QuoteBasis> basis;
    private final class_7225.class_7874 registries;
    private int page;
    private View view;
    private Reward details;
    private boolean showingPrices;
    PreviewMenu(int syncId,class_1661 inventory,class_1657 owner,Predicate<class_1657> current,Crate crate,class_7225.class_7874 r){
        this(syncId,inventory,owner,current,crate,r,View.REWARDS);
    }
    PreviewMenu(int syncId,class_1661 inventory,class_1657 owner,Predicate<class_1657> current,Crate crate,class_7225.class_7874 r,View view){
        this(syncId,inventory,new class_1277(54),owner,current,crate,r,view);
    }
    private PreviewMenu(int id,class_1661 inventory,class_1277 contents,class_1657 owner,Predicate<class_1657> current,Crate crate,class_7225.class_7874 r,View initial){
        super(class_3917.field_17327,id,inventory,contents,6);
        surface=contents;this.owner=owner;this.current=current;this.crate=crate;this.basis=ConfiguredOffer.from(crate);registries=r;
        view=initial==View.MILESTONES&&crate.milestones().visible()?View.MILESTONES:View.REWARDS;redraw();
    }
    static class_1799 describe(class_1799 item,String title,List<String> lore){
        if(title!=null)item.method_57379(class_9334.field_49631,class_2561.method_43470(title));
        item.method_57379(class_9334.field_49632,new class_9290(lore.stream().<class_2561>map(class_2561::method_43470).toList()));return item;
    }
    private int size(){return view==View.REWARDS?crate.odds().size():crate.milestones().endpoints().size();}
    private void redraw(){
        surface.method_5448();
        if(showingPrices){
            drawPrices();
            return;
        }
        if(details!=null){
            int index=0;
            for(var part:details.items()){
                surface.method_5447(index,describe(part.nativeStack(registries),null,List.of("Item "+(index+1)+" of "+details.items().size(),
                    "Configured quantity: "+part.count(),"Preview only. Cannot be collected.")));index++;
            }
            surface.method_5447(INFO,describe(new class_1799(class_1802.field_8407),"Reward contents: "+details.id(),
                    List.of("All "+details.items().size()+" configured stack(s).","No key is spent and no item is granted.")));
            surface.method_5447(PREV,describe(new class_1799(class_1802.field_8107),"Back to "+(view==View.MILESTONES?"milestones":"rewards"),List.of()));return;
        }
        int start=page*PAGE;
        for(int slot=0;slot<PAGE&&start+slot<size();slot++){
            if(view==View.MILESTONES){
                var row=crate.milestones().endpoints().get(start+slot);
                var lore=new ArrayList<>(List.of("Configured threshold: "+row.threshold()+" openings",
                    "Configured reward content only.","No personal progress, cost or claim."));
                if(row.reward().details())lore.add("Click to inspect "+row.reward().items().size()+" configured stack(s).");
                surface.method_5447(slot,describe(row.reward().icon().nativeStack(registries),null,lore));
            }else{
                var row=crate.odds().get(start+slot);
                var lore=new ArrayList<>(List.of("Configured tier: "+row.reward().tier(),
                    "Configured odds: "+String.format(Locale.ROOT,"%.6f%%",100*row.chance()),
                    "Preview only. No reward or key is transferred."));
                lore.add("Reward ID: "+row.reward().id());
                if(row.reward().details())lore.add("Click to inspect "+row.reward().items().size()+" configured stack(s).");
                basis.ifPresent(b->b.describe(row.reward().id()).ifPresent(o->{
                    lore.add("Price: 1 virtual key ("+b.key()+")");
                }));
                surface.method_5447(slot,describe(row.reward().icon().nativeStack(registries),null,lore));
            }
        }
        var lore=new ArrayList<String>();
        if(view==View.MILESTONES){
            lore.add("Thresholds are exact configured opening counts.");
            lore.add(crate.milestones().repeats()?
                "Configured cycle repeats at "+crate.milestones().finalThreshold()+" openings.":"Configured cycle does not repeat.");
            lore.add("No personal progress or claim is shown.");
        }else{
            if(crate.prices().size()==1&&crate.prices().getFirst().entries().size()==1){
                var cost=crate.prices().getFirst().entries().getFirst();
                lore.add("Configured cost: "+cost.amount()+(cost.key().physical()?" physical key of ":" virtual key(s) of ")+cost.key().name());
            }else if(!crate.prices().isEmpty()){
                lore.add("Configured payment options: "+crate.prices().size());
            }else if(crate.itemFee().isPresent()){
                var fee=crate.itemFee().orElseThrow();
                lore.add("Configured cost: "+fee.amount()+" x "+fee.unit().item()+" ["+fee.currency()+"]");
            }else lore.add("Configured cost: none");
            if(crate.cooldownSeconds()>0)lore.add("Configured cooldown: "+crate.cooldownSeconds()+"s");
            if(crate.openingLimit()>0)lore.add("Configured opening limit: "+crate.openingLimit());
            lore.add("No player balance, availability, or opening.");
        }
        lore.add("Page "+(page+1)+" / "+((size()+PAGE-1)/PAGE));
        surface.method_5447(INFO,describe(new class_1799(class_1802.field_8407),
            view==View.MILESTONES?"Configured crate milestones":"Configured crate preview",lore));
        if(crate.milestones().visible())surface.method_5447(VIEW,describe(new class_1799(class_1802.field_8407),
            view==View.MILESTONES?"Show configured reward odds":"Show configured milestones",List.of()));
        if(!crate.prices().isEmpty())surface.method_5447(PRICES,describe(new class_1799(class_1802.field_8407),
            "View configured payment options",List.of()));
        if(page>0)surface.method_5447(PREV,describe(new class_1799(class_1802.field_8107),"Previous page",List.of()));
        if(start+PAGE<size())surface.method_5447(NEXT,describe(new class_1799(class_1802.field_8107),"Next page",List.of()));
    }
    private void drawPrices(){
        int slot=0;
        for(var option:crate.prices()){
            var lore=new ArrayList<String>();
            lore.add("All entries in this option are required:");
            for(var entry:option.entries())lore.add(entry.amount()+" x "+(entry.key().physical()?"physical ":"")+entry.key().name()+" ["+entry.key().id()+"]");
            var icon=option.icon().map(p->p.nativeStack(registries)).orElseGet(()->new class_1799(class_1802.field_8407));
            surface.method_5447(slot++,describe(icon,option.name(),lore));
        }
        surface.method_5447(INFO,describe(new class_1799(class_1802.field_8407),"Configured payment options",
            List.of("Each slot is a separate payment alternative.","Preview only. No balance is checked and no payment is taken.")));
        surface.method_5447(PRICES,describe(new class_1799(class_1802.field_8107),
            "Back to "+(view==View.MILESTONES?"milestones":"rewards"),List.of()));
    }
    @Override public boolean method_7597(class_1657 p){return p==owner&&current.test(p);}
    @Override public class_1799 method_7601(class_1657 p,int i){return class_1799.field_8037;}
    @Override public void method_7593(int slot,int button,class_1713 how,class_1657 p){
        // Never call the mutating vanilla handler, including for the player's bottom inventory or cursor.
        if(!method_7597(p)||button!=0||how!=class_1713.field_7790)return;
        if(showingPrices){
            if(slot==PRICES){showingPrices=false;redraw();method_7623();}
            return;
        }
        if(details!=null){if(slot==PREV){details=null;redraw();method_7623();}return;}
        int absolute=page*PAGE+slot;
        if(slot>=0&&slot<PAGE&&absolute<size()){
            Reward r=view==View.MILESTONES?crate.milestones().endpoints().get(absolute).reward():crate.odds().get(absolute).reward();
            if(r.details()){details=r;redraw();method_7623();}return;
        }
        if(slot==PRICES&&!crate.prices().isEmpty()){
            showingPrices=true;redraw();method_7623();
        }else if(slot==VIEW&&crate.milestones().visible()){
            view=view==View.REWARDS?View.MILESTONES:View.REWARDS;page=0;redraw();method_7623();
        }else if(slot==NEXT&&(page+1)*PAGE<size()){page++;redraw();method_7623();}
        else if(slot==PREV&&page>0){page--;redraw();method_7623();}
    }
    int previewPage(){return page;}
    View currentView(){return view;}
}
