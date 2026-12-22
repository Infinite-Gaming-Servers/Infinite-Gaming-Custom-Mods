package dev.igs.crates.preview;
import java.nio.file.Path;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.*;
import net.minecraft.network.chat.Component;
import dev.igs.recovery.OfferMatrix;
public final class ProjectionRun {
    public static void main(String[] args)throws Exception{
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(),java.util.List.of(),java.util.List.of(),java.util.List.of(),java.util.Map.of());
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
        var reg=net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY);var w=new StockWire(reg);OfferMatrix.Reader read=(p,id)->NativeOfferSource.read(p,id,reg);
        var tagged=new ItemStack(Items.DIAMOND,4);tagged.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,Component.literal("Not the plain reward"));
        StockCases.run(args[0],Path.of(args[1]),w,read,tagged);
    }
}
