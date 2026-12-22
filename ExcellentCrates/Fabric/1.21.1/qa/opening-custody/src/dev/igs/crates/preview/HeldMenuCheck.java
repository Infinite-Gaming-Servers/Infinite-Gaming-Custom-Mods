package dev.igs.crates.preview;

import java.nio.file.Path;
import java.util.*;
import net.minecraft.*;
import static dev.igs.recovery.WeightedOpeningGameTest.checkNew;
import net.fabricmc.loader.api.FabricLoader;

/** Only the GameTest invokes this. Opening handlers do not exist in the server mod. */
public final class HeldMenuCheck {
    private HeldMenuCheck(){}
    /** Package-local deterministic simulation access: no public production API accepts this supplier. */
    public static Optional<OfferJournal.HeldDraw> draw(java.sql.Connection c,UUID owner,UUID attempt,OfferJournal.Identity identity,ConfiguredOffer.QuoteBasis basis,OfferJournal.StockBasis stock,java.util.function.DoubleSupplier random)throws java.sql.SQLException{
        return OfferJournal.selectHeld(c,owner,attempt,identity,basis,stock,random);
    }
    private static List<String> lines(class_1799 s){return s.method_57825(class_9334.field_49632,class_9290.field_49340).comp_2400().stream().map(class_2561::getString).toList();}
    public static ConfiguredOffer.QuoteBasis inspect(Path dir,class_3222 owner,boolean representable)throws Exception{
        var reg=owner.method_51469().method_8503().method_30611();
        var table=UpstreamCatalogue.read(dir,reg);var row=table.crate("orchard").orElseThrow();
        var basis=ConfiguredOffer.from(row);var menu=new PreviewMenu(5,owner.method_31548(),owner,who->who==owner,row,reg);
        var a=menu.method_7611(0).method_7677();var b=menu.method_7611(1).method_7677();
        if(!representable){
            checkNew("HO01 a legitimate unsupported two-key price still has a configured preview but no one-key price offer",
                basis.isEmpty()&&lines(a).stream().noneMatch(s->s.startsWith("Price: 1"))&&lines(menu.method_7611(49).method_7677()).stream().anyMatch(s->s.contains("2 virtual key")));
            return null;
        }
        checkNew("HO02 two identical native emerald stacks expose distinct configured reward IDs",a.method_7909()==b.method_7909()&&a.method_7947()==b.method_7947()&&lines(a).contains("Reward ID: gold")&&lines(b).contains("Reward ID: green"));
        checkNew("HO03 both preview slots expose the actual price key ID rather than another similarly named key",lines(a).contains("Price: 1 virtual key (orchard_key)")&&lines(b).contains("Price: 1 virtual key (orchard_key)"));
        menu.method_7593(0,0,class_1713.field_7790,owner);menu.method_7593(1,0,class_1713.field_7790,owner);
        checkNew("HO04 looking at two different outcomes cannot transfer either stack or populate the cursor",
            menu.method_34255().method_7960()&&owner.method_31548().method_5438(0).method_7960()&&menu.method_7611(0).method_7677().method_7947()==2);
        var url=FabricLoader.getInstance().getModContainer("igs_crates").orElseThrow().getOrigin().getPaths().getFirst().toRealPath();
        checkNew("HO05 the actual native menu, trusted roll type and SQL store resolve from the same packaged mod file",
            java.util.stream.Stream.of(PreviewMenu.class,ConfiguredOffer.ServerRoll.class,OfferJournal.class).allMatch(x->{try{return Path.of(x.getProtectionDomain().getCodeSource().getLocation().toURI()).toRealPath().equals(url);}catch(Exception ex){return false;}}));
        return basis.orElseThrow();
    }
}
