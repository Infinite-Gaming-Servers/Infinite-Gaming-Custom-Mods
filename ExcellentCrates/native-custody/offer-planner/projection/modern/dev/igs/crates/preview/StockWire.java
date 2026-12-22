package dev.igs.crates.preview;
import java.util.Objects;
import net.minecraft.nbt.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
/** Stock 1.21.1 item codec, under the observed server registry; retains item components. */
public final class StockWire {
    private final HolderLookup.Provider registry;
    public StockWire(HolderLookup.Provider registry){this.registry=Objects.requireNonNull(registry);}
    static NbtAccounter budget(){return NbtAccounter.create(1024*1024L);}
    CompoundTag encode(ItemStack value){return (CompoundTag)ItemStack.CODEC.encodeStart(registry.createSerializationContext(NbtOps.INSTANCE),value).result().orElse(null);}
    CompoundTag plain(String id,int n){var t=new CompoundTag();t.putString("id",id);t.putInt("count",n);return ItemStack.parse(registry,t).map(this::encode).orElse(null);}
    boolean canonical(CompoundTag raw){var t=raw.copy();t.remove("Slot");return ItemStack.parse(registry,t).filter(v->!v.isEmpty()&&v.getCount()<=v.getMaxStackSize()&&t.equals(encode(v))).isPresent();}
}
