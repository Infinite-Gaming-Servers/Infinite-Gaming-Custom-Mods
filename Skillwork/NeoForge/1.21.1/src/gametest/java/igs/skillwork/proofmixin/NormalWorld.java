// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.proofmixin;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.presets.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
@Mixin(GameTestServer.class)
abstract class NormalWorld {
 @ModifyArg(method="lambda$create$1",at=@At(value="INVOKE",target="Lnet/minecraft/core/Registry;getHolderOrThrow(Lnet/minecraft/resources/ResourceKey;)Lnet/minecraft/core/Holder$Reference;"),index=0,require=1)
 private static ResourceKey<WorldPreset> preset(ResourceKey<WorldPreset> key){
    if(key!=WorldPresets.FLAT)throw new IllegalStateException("Unexpected test world preset");
    return "1".equals(System.getenv("SK_NATIVE_TIMBER_FIXTURE")) ? WorldPresets.NORMAL : key;
 }
}
