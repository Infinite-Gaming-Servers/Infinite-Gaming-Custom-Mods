package dev.igs.crates.preview;
import net.minecraft.nbt.*;
import net.minecraft.world.item.ItemStack;
/** Stock Forge 1.19.2 / 1.20.1 legacy item NBT, with full tag metadata. */
public final class StockWire {
    public StockWire(){}
    static NbtAccounter budget(){return new NbtAccounter(1024*1024L);}
    CompoundTag encode(ItemStack value){return value.save(new CompoundTag());}
    CompoundTag plain(String id,int n){var tag=new CompoundTag();tag.putString("id",id);tag.putByte("Count",(byte)n);return encode(ItemStack.of(tag));}
    boolean canonical(CompoundTag raw){var tag=raw.copy();tag.remove("Slot");var v=ItemStack.of(tag);return !v.isEmpty()&&v.getCount()<=v.getMaxStackSize()&&tag.equals(encode(v));}
}
