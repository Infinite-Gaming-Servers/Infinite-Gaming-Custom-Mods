package dev.igs.crates.preview;
import java.nio.file.*;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.*;
import net.minecraft.network.chat.Component;
public final class CurrencyRun{
 public static void main(String[] args)throws Exception{
  
  SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
  var wire=new StockWire();
  var marked=new ItemStack(Items.IRON_INGOT,8);marked.setHoverName(Component.literal("Decorated iron"));
  CurrencyCases.run(args[0],Path.of(args[1]),wire,(p,id)->ItemCurrencySource.read(p,id).orElseThrow(),marked);
 }
}
