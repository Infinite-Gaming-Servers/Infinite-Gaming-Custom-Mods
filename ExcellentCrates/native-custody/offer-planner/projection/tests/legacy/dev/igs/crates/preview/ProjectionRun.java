package dev.igs.crates.preview;
import java.nio.file.Path;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.*;
import net.minecraft.network.chat.Component;
import dev.igs.recovery.OfferMatrix;
public final class ProjectionRun {
    public static void main(String[] args)throws Exception{
        
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
        var w=new StockWire();OfferMatrix.Reader read=NativeOfferSource::read;
        var tagged=new ItemStack(Items.DIAMOND,4);tagged.setHoverName(Component.literal("Not the plain reward"));
        StockCases.run(args[0],Path.of(args[1]),w,read,tagged);
    }
}
