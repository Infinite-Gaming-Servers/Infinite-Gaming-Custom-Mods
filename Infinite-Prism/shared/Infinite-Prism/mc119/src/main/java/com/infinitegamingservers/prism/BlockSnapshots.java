package com.infinitegamingservers.prism;

import net.minecraft.core.Registry;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

final class BlockSnapshots {
    static BlockState read(String state) throws CommandSyntaxException {
        return NbtUtils.readBlockState(TagParser.parseTag(state));
    }

    static String itemId(ItemStack stack) {
        return Registry.ITEM.getKey(stack.getItem()).toString();
    }

    static String typeId(Entity entity) {
        return Registry.ENTITY_TYPE.getKey(entity.getType()).toString();
    }
}
