package dev.igs.crates.keyreview;
import net.minecraft.resources.ResourceLocation;
/** Membership, not default-entry lookup; never treat an unknown material as air or substitute another. */
final class RegistryView {
    static final boolean COMPONENTS=true;
    static boolean exists(String id){var key=ResourceLocation.tryParse(id);return key!=null&&net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(key);}
    private RegistryView(){}
}
