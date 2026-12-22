// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.mixin;
import java.util.UUID;
import igs.skillwork.TameOrigin;
import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(value=class_1321.class,remap=false)
abstract class TamePersistMixin implements TameOrigin {
    @Unique private UUID skillwork$natural;
    @Unique private static final String SKILLWORK_NATURAL="SkillworkNaturalTameV1";
    @Override public UUID skillwork$naturalId(){return skillwork$natural;}
    @Override public void skillwork$naturalId(UUID id){skillwork$natural=id;}
    @Inject(method="method_5652(Lnet/minecraft/class_2487;)V",at=@At("RETURN"),require=1,remap=false)
    private void skillwork$save(class_2487 data,CallbackInfo ci){
        var self=(class_1321)(Object)this;
        if(skillwork$natural!=null&&skillwork$natural.equals(self.method_5667())&&!self.method_6181()&&self.method_6139()==null)
            data.method_25927(SKILLWORK_NATURAL,skillwork$natural);
    }
    @Inject(method="method_5749(Lnet/minecraft/class_2487;)V",at=@At("RETURN"),require=1,remap=false)
    private void skillwork$load(class_2487 data,CallbackInfo ci){
        var self=(class_1321)(Object)this;skillwork$natural=null;
        if((self.getClass()==class_1451.class||self.getClass()==class_1453.class)&&!self.method_6181()&&self.method_6139()==null
           &&data.method_25928(SKILLWORK_NATURAL)){
            var stamped=data.method_25926(SKILLWORK_NATURAL);
            if(stamped.equals(self.method_5667()))skillwork$natural=stamped;
        }
    }
}
