package com.infinitegamingservers.prism;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;

final class CleanupItemData {
    static boolean isCustomized(ItemStack stack) {
        var customItemName = stack.getComponentsPatch().get(DataComponents.ITEM_NAME);
        return stack.has(DataComponents.CUSTOM_NAME) || stack.has(DataComponents.CUSTOM_DATA)
            || stack.has(DataComponents.CUSTOM_MODEL_DATA) || stack.has(DataComponents.PROFILE)
            || customItemName != null && customItemName.isPresent();
    }
}
