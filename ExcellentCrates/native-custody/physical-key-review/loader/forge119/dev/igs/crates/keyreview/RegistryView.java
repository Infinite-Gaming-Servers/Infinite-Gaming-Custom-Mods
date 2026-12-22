package dev.igs.crates.keyreview;
import net.minecraft.resources.ResourceLocation;
/** Membership, not default-entry lookup; never treat an unknown material as air or substitute another. */
final class RegistryView {
    static final boolean COMPONENTS=false;
    // Exact legacy stock registry on Minecraft 1.19.2; the modern class is unavailable.
    @SuppressWarnings("deprecation")
    static boolean exists(String id){var key=ResourceLocation.tryParse(id);return key!=null&&net.minecraft.core.Registry.ITEM.containsKey(key);}
    private RegistryView(){}
}
