package dev.igs.crates.keyreview;
import net.minecraft.resources.ResourceLocation;
/** Membership, not default-entry lookup; never treat an unknown material as air or substitute another. */
final class RegistryView {
    static final boolean COMPONENTS=false;
    // Inspect the vanilla global registry in this detached 1.20.1 stock JVM.
    @SuppressWarnings("deprecation")
    static boolean exists(String id){var key=ResourceLocation.tryParse(id);return key!=null&&net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(key);}
    private RegistryView(){}
}
