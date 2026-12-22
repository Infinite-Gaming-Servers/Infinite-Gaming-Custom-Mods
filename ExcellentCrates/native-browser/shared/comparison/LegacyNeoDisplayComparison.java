package dev.igs.crates.preview;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.component.ItemLore;
import net.neoforged.fml.loading.LoadingModList;
/** Use with the old and corrected Neo modules separately for an actual detached-menu comparison. */
public final class LegacyNeoDisplayComparison {
    public static void main(String[] args){
        LoadingModList.of(List.of(),List.of(),List.of(),List.of(),Map.of());
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
        var registry=RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var settings=CatalogueOddsContract.conf("low","3","high","253");
        var items=List.of(new CatalogueOddsContract.Input("grain","low","1"),new CatalogueOddsContract.Input("other","low","781249"),
            new CatalogueOddsContract.Input("main","high","1"));
        var c=UpstreamCatalogue.parse(settings,Map.of(),Map.of("sample",CatalogueOddsContract.crate(items)),registry).crate("sample").orElseThrow();
        var menu=new PreviewMenu(30,new Inventory(null),null,p->false,c,registry,PreviewMenu.View.REWARDS);
        var nativeLore=menu.getSlot(0).getItem().getOrDefault(DataComponents.LORE,ItemLore.EMPTY).lines().stream().map(Component::getString).toList();
        var line=nativeLore.stream().filter(x->x.startsWith("Configured odds: ")).findFirst().orElseThrow();
        System.out.println("OBSERVED "+Double.toHexString(c.odds().get(0).chance())+" / "+line);
        if(args.length!=2||!line.equals("Configured odds: "+args[0]+"%")||!Double.toHexString(c.odds().get(0).chance()).equals(args[1]))throw new AssertionError(line);
    }
}
