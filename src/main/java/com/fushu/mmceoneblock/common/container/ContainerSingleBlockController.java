package com.fushu.mmceoneblock.common.container;

import com.fushu.mmceguiext.api.gui.PlayerInventoryDescriptor;
import com.fushu.mmceguiext.api.gui.SlotGroupDescriptor;
import com.fushu.mmceguiext.api.gui.SlotLayoutProvider;
import com.fushu.mmceoneblock.common.tile.TileSingleBlockMachineController;
import hellfirepvp.modularmachinery.common.container.ContainerController;
import hellfirepvp.modularmachinery.common.item.ItemBlueprint;
import hellfirepvp.modularmachinery.common.tiles.TileMachineController;
import hellfirepvp.modularmachinery.common.tiles.base.TileMultiblockMachineController;
import hellfirepvp.modularmachinery.common.util.IOInventory;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.SlotItemHandler;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;

public class ContainerSingleBlockController extends ContainerController implements SlotLayoutProvider {
    private static final int PLAYER_SLOT_COUNT = 36;
    private static final int INTERNAL_SLOT_START_X = 8;
    private static final int INTERNAL_SLOT_START_Y = 17;
    private static final int INTERNAL_SLOT_COLUMNS = 5;
    private static final int OUTPUT_SLOT_START_Y = 66;
    private static final int SLOT_SPACING = 18;
    private static final int PLAYER_INVENTORY_X = 8;
    private static final int PLAYER_INVENTORY_Y = 131;
    private static final int PLAYER_HOTBAR_Y = 189;
    private static final int SLOT_SIZE = 18;
    private static final int BLUEPRINT_SLOT_X = 151;
    private static final int BLUEPRINT_SLOT_Y = 8;

    private final int inputInternalSlotCount;

    public ContainerSingleBlockController(TileMachineController owner, EntityPlayer opening) {
        super(owner, opening);
        this.inputInternalSlotCount = inputInternalSlotCount(owner);
        addInternalItemSlots(owner);
    }

    @Override
    @Nonnull
    public ItemStack transferStackInSlot(@Nonnull EntityPlayer playerIn, int index) {
        if (index < 0 || index >= this.inventorySlots.size()) {
            return ItemStack.EMPTY;
        }

        ItemStack result = ItemStack.EMPTY;
        Slot slot = this.inventorySlots.get(index);

        if (slot == null || !slot.getHasStack()) {
            return ItemStack.EMPTY;
        }

        ItemStack stackInSlot = slot.getStack();
        result = stackInSlot.copy();

        MergeRange target = transferTarget(
            index,
            stackInSlot.getItem() instanceof ItemBlueprint,
            this.inventorySlots.size(),
            this.inputInternalSlotCount
        );
        if (!target.isValid() || !this.mergeItemStack(stackInSlot, target.start, target.end, target.reverse)) {
            return ItemStack.EMPTY;
        }

        if (stackInSlot.getCount() == 0) {
            slot.putStack(ItemStack.EMPTY);
        } else {
            slot.onSlotChanged();
        }

        if (stackInSlot.getCount() == result.getCount()) {
            return ItemStack.EMPTY;
        }

        slot.onTake(playerIn, stackInSlot);
        return result;
    }

    private void addInternalItemSlots(TileMachineController owner) {
        IOInventory validationHandler = owner.getInventory();
        IItemHandler itemHandler = validationHandler.asGUIAccess();
        int totalSlots = itemHandler.getSlots();
        if (totalSlots <= 1) {
            return;
        }

        for (int slotIndex = 1; slotIndex < totalSlots; slotIndex++) {
            int offset = slotIndex - 1;
            int x = internalSlotX(offset, this.inputInternalSlotCount);
            int y = internalSlotY(offset, this.inputInternalSlotCount);
            addSlotToContainer(new SlotInternalItem(
                itemHandler,
                validationHandler,
                slotIndex,
                x,
                y,
                isItemInputInventorySlot(owner, slotIndex)
            ));
        }
    }

    public static int playerSlotCount() {
        return PLAYER_SLOT_COUNT;
    }

    public static int controllerSlotStart() {
        return blueprintSlotIndex();
    }

    public static int blueprintSlotIndex() {
        return PLAYER_SLOT_COUNT + TileMultiblockMachineController.BLUEPRINT_SLOT;
    }

    public static int firstInternalSlotIndex() {
        return blueprintSlotIndex() + 1;
    }

    public static boolean isBlueprintSlotIndex(int index) {
        return index == blueprintSlotIndex();
    }

    public static boolean isInternalSlotIndex(int index, int slotCount) {
        return index >= firstInternalSlotIndex() && index < slotCount;
    }

    static boolean isInternalItemValid(@Nonnull ItemStack stack) {
        return isInternalItemValid(stack.getItem());
    }

    static boolean isInternalItemValid(@Nonnull Item item) {
        return !(item instanceof ItemBlueprint);
    }

    static int internalSlotX(int offset) {
        return internalSlotX(offset, Integer.MAX_VALUE);
    }

    static int internalSlotY(int offset) {
        return internalSlotY(offset, Integer.MAX_VALUE);
    }

    static int internalSlotX(int offset, int inputInternalSlotCount) {
        int localOffset = localInternalSlotOffset(offset, inputInternalSlotCount);
        return INTERNAL_SLOT_START_X + (localOffset % INTERNAL_SLOT_COLUMNS) * SLOT_SPACING;
    }

    static int internalSlotY(int offset, int inputInternalSlotCount) {
        if (offset >= Math.max(0, inputInternalSlotCount)) {
            int localOffset = offset - Math.max(0, inputInternalSlotCount);
            return OUTPUT_SLOT_START_Y + (localOffset / INTERNAL_SLOT_COLUMNS) * SLOT_SPACING;
        }
        return INTERNAL_SLOT_START_Y + (offset / INTERNAL_SLOT_COLUMNS) * SLOT_SPACING;
    }

    private static int localInternalSlotOffset(int offset, int inputInternalSlotCount) {
        return offset >= Math.max(0, inputInternalSlotCount)
            ? offset - Math.max(0, inputInternalSlotCount)
            : offset;
    }

    static MergeRange transferTarget(int index, boolean blueprint, int slotCount) {
        return transferTarget(index, blueprint, slotCount, Math.max(0, slotCount - firstInternalSlotIndex()));
    }

    static MergeRange transferTarget(int index, boolean blueprint, int slotCount, int inputInternalSlotCount) {
        if (index < 0 || index >= slotCount) {
            return MergeRange.none();
        }
        if (index < PLAYER_SLOT_COUNT) {
            if (blueprint) {
                return new MergeRange(blueprintSlotIndex(), firstInternalSlotIndex(), false);
            }
            int inputEnd = Math.min(slotCount, firstInternalSlotIndex() + Math.max(0, inputInternalSlotCount));
            return isInternalSlotIndex(firstInternalSlotIndex(), inputEnd)
                ? new MergeRange(firstInternalSlotIndex(), inputEnd, false)
                : MergeRange.none();
        }
        return new MergeRange(0, PLAYER_SLOT_COUNT, false);
    }

    static int inputInternalSlotCount(TileMachineController owner) {
        if (owner instanceof TileSingleBlockMachineController) {
            return ((TileSingleBlockMachineController) owner).getItemInputSlotCount();
        }
        return Math.max(0, owner.getInventory().getSlots() - 1);
    }

    static boolean isItemInputInventorySlot(TileMachineController owner, int slotIndex) {
        if (owner instanceof TileSingleBlockMachineController) {
            return ((TileSingleBlockMachineController) owner).isItemInputInventorySlot(slotIndex);
        }
        return slotIndex > TileMultiblockMachineController.BLUEPRINT_SLOT;
    }

    @Override
    public List<SlotGroupDescriptor> getSlotGroups() {
        List<SlotGroupDescriptor> groups = new ArrayList<SlotGroupDescriptor>();
        int totalSlots = getOwner().getInventory().getSlots();
        int internalSlots = totalSlots - 1;
        if (internalSlots <= 0) {
            return groups;
        }
        int inputCount = Math.max(0, Math.min(this.inputInternalSlotCount, internalSlots));
        int outputCount = internalSlots - inputCount;
        int inputRows = (inputCount + INTERNAL_SLOT_COLUMNS - 1) / INTERNAL_SLOT_COLUMNS;
        int outputRows = (outputCount + INTERNAL_SLOT_COLUMNS - 1) / INTERNAL_SLOT_COLUMNS;
        if (inputCount > 0) {
            groups.add(new SlotGroupDescriptor(
                "input", INTERNAL_SLOT_START_X, INTERNAL_SLOT_START_Y,
                inputRows, INTERNAL_SLOT_COLUMNS, SLOT_SIZE, SLOT_SIZE,
                "playerInventory", true
            ));
        }
        if (outputCount > 0) {
            groups.add(new SlotGroupDescriptor(
                "output", INTERNAL_SLOT_START_X, OUTPUT_SLOT_START_Y,
                outputRows, INTERNAL_SLOT_COLUMNS, SLOT_SIZE, SLOT_SIZE,
                "playerInventory", true
            ));
        }
        groups.add(new SlotGroupDescriptor(
            "blueprint", BLUEPRINT_SLOT_X, BLUEPRINT_SLOT_Y,
            1, 1, SLOT_SIZE, SLOT_SIZE, "playerInventory", true
        ));
        return groups;
    }

    @Override
    public PlayerInventoryDescriptor getPlayerInventory() {
        return new PlayerInventoryDescriptor(
            PLAYER_INVENTORY_X, PLAYER_INVENTORY_Y,
            PLAYER_INVENTORY_X, PLAYER_HOTBAR_Y,
            true
        );
    }

    static final class MergeRange {
        private final int start;
        private final int end;
        private final boolean reverse;

        private MergeRange(int start, int end, boolean reverse) {
            this.start = start;
            this.end = end;
            this.reverse = reverse;
        }

        private static MergeRange none() {
            return new MergeRange(-1, -1, false);
        }

        private boolean isValid() {
            return this.start >= 0 && this.end > this.start;
        }

        int getStart() {
            return this.start;
        }

        int getEnd() {
            return this.end;
        }

        boolean isReverse() {
            return this.reverse;
        }
    }

    private static class SlotInternalItem extends SlotItemHandler {
        private final IItemHandler validationHandler;
        private final int index;
        private final boolean acceptsInput;

        private SlotInternalItem(IItemHandler itemHandler,
                                 IItemHandler validationHandler,
                                 int index,
                                 int xPosition,
                                 int yPosition,
                                 boolean acceptsInput) {
            super(itemHandler, index, xPosition, yPosition);
            this.validationHandler = validationHandler;
            this.index = index;
            this.acceptsInput = acceptsInput;
        }

        @Override
        public boolean isItemValid(@Nonnull ItemStack stack) {
            if (!this.acceptsInput || !isInternalItemValid(stack) || stack.isEmpty()) {
                return false;
            }
            ItemStack remaining = this.validationHandler.insertItem(this.index, stack.copy(), true);
            return remaining.getCount() < stack.getCount();
        }
    }
}
