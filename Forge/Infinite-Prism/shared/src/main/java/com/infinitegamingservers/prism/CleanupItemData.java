package com.infinitegamingservers.prism;

import net.minecraft.world.item.ItemStack;

final class CleanupItemData {
    static boolean isCustomized(ItemStack stack) {
        return stack.hasTag();
    }
}
