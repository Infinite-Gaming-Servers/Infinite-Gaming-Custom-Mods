// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.proofmixin;
import igs.skillwork.Archaeology;
import igs.skillwork.ArchaeologyProof;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
/** Test-only deterministic chance draws; no fixture can change XP, permission, SQL receipt or native drops. */
@Mixin(value=Archaeology.class,remap=false)
abstract class ArchaeologyRoll {
    @Inject(method="roll()I",at=@At("HEAD"),cancellable=true,require=1,remap=false)
    private static void skillwork$roll(CallbackInfoReturnable<Integer> cb){cb.setReturnValue(ArchaeologyProof.draw());}
}
