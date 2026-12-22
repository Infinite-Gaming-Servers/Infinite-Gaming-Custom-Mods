package dev.igs.crates.preview;
import java.nio.file.Path;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import dev.igs.recovery.OfferMatrix;
public final class OfferRun {
    public static void main(String[] args)throws Exception{
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(),java.util.List.of(),java.util.List.of(),java.util.List.of(),java.util.Map.of());
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
        var registry=net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY);
        OfferMatrix.Reader reader=(p,id)->NativeOfferSource.read(p,id,registry);
        OfferMatrix.run(reader,args[0],Path.of(args[1]));
    }
}
