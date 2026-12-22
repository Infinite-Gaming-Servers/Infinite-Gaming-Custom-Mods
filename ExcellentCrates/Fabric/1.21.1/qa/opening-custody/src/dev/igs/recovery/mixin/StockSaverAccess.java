package dev.igs.recovery.mixin;
import java.util.*;
import net.minecraft.class_29;
import net.minecraft.class_3222;
import net.minecraft.class_3324;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(value=class_3324.class,remap=false)
public interface StockSaverAccess {
    @Invoker(value="method_14577",remap=false)
    void igs$fixtureSave(class_3222 p);
    @Accessor(value="field_14358",remap=false)
    class_29 igs$fixtureSaveHandler();
    @Accessor(value="field_14354",remap=false)
    Map<UUID,class_3222> igs$fixturePlayerMap();
    @Accessor(value="field_14351",remap=false)
    List<class_3222> igs$fixturePlayerList();
}
