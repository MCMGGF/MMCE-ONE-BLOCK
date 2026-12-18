package com.fushu.mmceoneblock.common.tile;

import com.fushu.mmceoneblock.common.config.MachineComponentDefinition;
import hellfirepvp.modularmachinery.common.util.IOInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import javax.annotation.Nullable;

/** Item storage for one component, mapped onto a contiguous slice of the controller inventory. */
final class ItemRuntime extends ComponentRuntime {
    final int[] slots;

    ItemRuntime(OneBlockComponentContext context,
                MachineComponentDefinition definition,
                long groupId,
                @Nullable int[] slots) {
        super(context, definition, groupId);
        this.slots = slots == null ? new int[0] : slots.clone();
    }

    @Override
    NBTTagCompound writeToTag() {
        NBTTagCompound tag = baseTag();
        NBTTagList items = new NBTTagList();
        IOInventory inventory = context.getInventory();
        for (int i = 0; i < slots.length; i++) {
            ItemStack stack = inventory == null ? ItemStack.EMPTY : inventory.getStackInSlot(slots[i]);
            if (!stack.isEmpty()) {
                NBTTagCompound item = new NBTTagCompound();
                // Slots are stored component-local so the payload survives inventory re-layout.
                item.setInteger("slot", i);
                stack.writeToNBT(item);
                items.appendTag(item);
            }
        }
        tag.setTag("items", items);
        return tag;
    }

    @Nullable
    @Override
    NBTTagCompound readFromTag(NBTTagCompound tag) {
        IOInventory inventory = context.getInventory();
        if (inventory == null) {
            return tag;
        }
        for (int slot : slots) {
            inventory.setStackInSlot(slot, ItemStack.EMPTY);
        }
        NBTTagList items = tag.getTagList("items", 10);
        NBTTagList leftovers = new NBTTagList();
        for (int i = 0; i < items.tagCount(); i++) {
            NBTTagCompound itemTag = items.getCompoundTagAt(i);
            int localSlot = itemTag.getInteger("slot");
            if (localSlot < 0 || localSlot >= slots.length) {
                // The component shrank: keep the stack in the unclaimed payload.
                leftovers.appendTag(itemTag.copy());
            } else {
                inventory.setStackInSlot(slots[localSlot], new ItemStack(itemTag));
            }
        }
        if (leftovers.tagCount() <= 0) {
            return null;
        }
        NBTTagCompound out = baseTag();
        out.setTag("items", leftovers);
        return out;
    }

    @Override
    ComponentSnapshot snapshot() {
        int occupied = 0;
        long itemCount = 0L;
        IOInventory inventory = context.getInventory();
        for (int slot : slots) {
            ItemStack stack = inventory == null ? ItemStack.EMPTY : inventory.getStackInSlot(slot);
            if (!stack.isEmpty()) {
                occupied++;
                itemCount += stack.getCount();
            }
        }
        return new ComponentSnapshot(
            id, kind, ioType, itemCount, slots.length, "", "",
            slots.length, occupied, itemCount
        );
    }
}
