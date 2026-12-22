package dev.igs.crates.keyreview;
import java.nio.file.Path;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.nbt.*;
import net.minecraft.world.item.*;
import dev.igs.crates.preview.NativeOfferSource;
public final class NativeCheck{
  public static void main(String[] args)throws Exception{
    net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(),java.util.List.of(),java.util.List.of(),java.util.List.of(),java.util.Map.of());
    SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
    var registry=net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY);
    var two=new ItemStack(Items.TRIPWIRE_HOOK,2);
    var encoded=(CompoundTag)two.save(registry);
    var decoded=ItemStack.parse(registry,encoded).orElseThrow();
    KeyCases.check("KY01","unissued vanilla hook is present and survives the native full-stack roundtrip, without issuer metadata",RegistryView.exists("minecraft:tripwire_hook")&&decoded.getItem()==Items.TRIPWIRE_HOOK&&decoded.getCount()==2&&encoded.getAllKeys().equals(java.util.Set.of("id","count"))&&encoded.contains("count",Tag.TAG_INT));
    KeyCases.check("KY02","exact stock registry membership of upstream trial-key fallback agrees with this Minecraft version",RegistryView.exists("minecraft:trial_key")==true);
    KeyCases.run(Path.of(args[0]),root->NativeOfferSource.read(root,"gold",registry),true);
  }
}
