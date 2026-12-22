package dev.igs.crates.keyreview;
import java.nio.file.Path;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.nbt.*;
import net.minecraft.world.item.*;
import dev.igs.crates.preview.NativeOfferSource;
public final class NativeCheck{
  public static void main(String[] args)throws Exception{
    
    SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
    
    var two=new ItemStack(Items.TRIPWIRE_HOOK,2);
    var encoded=two.save(new CompoundTag());
    var decoded=ItemStack.of(encoded);
    KeyCases.check("KY01","unissued vanilla hook is present and survives the native full-stack roundtrip, without issuer metadata",RegistryView.exists("minecraft:tripwire_hook")&&decoded.getItem()==Items.TRIPWIRE_HOOK&&decoded.getCount()==2&&encoded.getAllKeys().equals(java.util.Set.of("id","Count"))&&encoded.contains("Count",Tag.TAG_BYTE));
    KeyCases.check("KY02","exact stock registry membership of upstream trial-key fallback agrees with this Minecraft version",RegistryView.exists("minecraft:trial_key")==false);
    KeyCases.run(Path.of(args[0]),root->NativeOfferSource.read(root,"gold"),false);
  }
}
