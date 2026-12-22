package dev.igs.crates.preview;
import java.nio.file.*;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.*;
import net.minecraft.network.chat.Component;
public final class CurrencyRun{
 public static void main(String[] args)throws Exception{
  net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(),java.util.List.of(),java.util.List.of(),java.util.List.of(),java.util.Map.of());
  SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
  var reg=net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY);var wire=new StockWire(reg);
  var marked=new ItemStack(Items.IRON_INGOT,8);marked.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,Component.literal("Decorated iron"));
  CurrencyCases.run(args[0],Path.of(args[1]),wire,(p,id)->ItemCurrencySource.read(p,id,reg).orElseThrow(),marked);
 }
}
