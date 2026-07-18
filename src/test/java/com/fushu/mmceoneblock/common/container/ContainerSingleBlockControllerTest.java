package com.fushu.mmceoneblock.common.container;

import com.fushu.mmceguiext.api.gui.PlayerInventoryDescriptor;
import com.fushu.mmceguiext.api.gui.SlotGroupDescriptor;
import com.fushu.mmceguiext.api.gui.SlotLayoutProvider;
import com.fushu.mmceoneblock.common.network.GuiHandler;
import hellfirepvp.modularmachinery.common.item.ItemBlueprint;
import hellfirepvp.modularmachinery.common.tiles.base.TileMultiblockMachineController;
import net.minecraft.item.Item;
import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public final class ContainerSingleBlockControllerTest {
    @Test
    public void slotBoundariesMatchMmceControllerLayout() {
        assertEquals(36, ContainerSingleBlockController.playerSlotCount());
        assertEquals(
            36 + TileMultiblockMachineController.BLUEPRINT_SLOT,
            ContainerSingleBlockController.controllerSlotStart()
        );
        assertEquals(37, ContainerSingleBlockController.firstInternalSlotIndex());
    }

    @Test
    public void blueprintSlotIsPinnedBeforeInternalSlots() {
        int slotCount = ContainerSingleBlockController.firstInternalSlotIndex() + 3;

        assertEquals(36, ContainerSingleBlockController.blueprintSlotIndex());
        assertEquals(ContainerSingleBlockController.blueprintSlotIndex(), ContainerSingleBlockController.controllerSlotStart());
        assertTrue(ContainerSingleBlockController.isBlueprintSlotIndex(ContainerSingleBlockController.blueprintSlotIndex()));
        assertFalse(ContainerSingleBlockController.isBlueprintSlotIndex(ContainerSingleBlockController.blueprintSlotIndex() - 1));
        assertFalse(ContainerSingleBlockController.isBlueprintSlotIndex(ContainerSingleBlockController.firstInternalSlotIndex()));
        assertFalse(ContainerSingleBlockController.isInternalSlotIndex(ContainerSingleBlockController.blueprintSlotIndex(), slotCount));
        assertTrue(ContainerSingleBlockController.isInternalSlotIndex(ContainerSingleBlockController.firstInternalSlotIndex(), slotCount));
        assertTrue(ContainerSingleBlockController.isInternalSlotIndex(slotCount - 1, slotCount));
        assertFalse(ContainerSingleBlockController.isInternalSlotIndex(slotCount, slotCount));
    }

    @Test
    public void internalSlotsRejectBlueprintStacks() {
        assertFalse(ContainerSingleBlockController.isInternalItemValid(new ItemBlueprint()));
        assertTrue(ContainerSingleBlockController.isInternalItemValid(new Item()));
    }

    @Test
    public void internalSlotsUseStableFiveColumnGroups() {
        assertEquals(8, ContainerSingleBlockController.internalSlotX(0));
        assertEquals(17, ContainerSingleBlockController.internalSlotY(0));
        assertEquals(80, ContainerSingleBlockController.internalSlotX(4));
        assertEquals(17, ContainerSingleBlockController.internalSlotY(4));
        assertEquals(8, ContainerSingleBlockController.internalSlotX(5));
        assertEquals(35, ContainerSingleBlockController.internalSlotY(5));
        assertEquals(62, ContainerSingleBlockController.internalSlotX(8, 9));
        assertEquals(35, ContainerSingleBlockController.internalSlotY(8, 9));
        assertEquals(8, ContainerSingleBlockController.internalSlotX(9, 9));
        assertEquals(66, ContainerSingleBlockController.internalSlotY(9, 9));
        assertEquals(62, ContainerSingleBlockController.internalSlotX(17, 9));
        assertEquals(84, ContainerSingleBlockController.internalSlotY(17, 9));
    }

    @Test
    public void guiIdIsStableAndBlockUsesConstant() throws IOException {
        assertEquals(1, GuiHandler.GUI_SINGLE_BLOCK_CONTROLLER);

        String blockSource = new String(
            Files.readAllBytes(Paths.get(
                "src",
                "main",
                "java",
                "com",
                "fushu",
                "mmceoneblock",
                "common",
                "block",
                "BlockSingleBlockMachineController.java"
            )),
            StandardCharsets.UTF_8
        );
        assertTrue(blockSource.contains("GuiHandler.GUI_SINGLE_BLOCK_CONTROLLER"));
        assertFalse(blockSource.contains("ordinal()"));
    }

    @Test
    public void shiftClickRoutesPlayerItemsToInternalSlots() {
        ContainerSingleBlockController.MergeRange range = ContainerSingleBlockController.transferTarget(
            0,
            false,
            ContainerSingleBlockController.firstInternalSlotIndex() + 18,
            9
        );

        assertEquals(ContainerSingleBlockController.firstInternalSlotIndex(), range.getStart());
        assertEquals(ContainerSingleBlockController.firstInternalSlotIndex() + 9, range.getEnd());
        assertFalse(range.isReverse());
    }

    @Test
    public void shiftClickRoutesPlayerBlueprintsToBlueprintSlotOnly() {
        ContainerSingleBlockController.MergeRange range = ContainerSingleBlockController.transferTarget(
            35,
            true,
            ContainerSingleBlockController.firstInternalSlotIndex() + 18,
            9
        );

        assertEquals(ContainerSingleBlockController.controllerSlotStart(), range.getStart());
        assertEquals(ContainerSingleBlockController.controllerSlotStart() + 1, range.getEnd());
        assertFalse(range.isReverse());
    }

    @Test
    public void shiftClickRoutesControllerSlotsBackToPlayerInventory() {
        ContainerSingleBlockController.MergeRange range = ContainerSingleBlockController.transferTarget(
            ContainerSingleBlockController.firstInternalSlotIndex(),
            false,
            ContainerSingleBlockController.firstInternalSlotIndex() + 18,
            9
        );

        assertEquals(0, range.getStart());
        assertEquals(ContainerSingleBlockController.playerSlotCount(), range.getEnd());
        assertFalse(range.isReverse());
    }

    @Test
    public void shiftClickRejectsPlayerItemsWhenNoInternalSlotsExist() {
        ContainerSingleBlockController.MergeRange range = ContainerSingleBlockController.transferTarget(
            0,
            false,
            ContainerSingleBlockController.firstInternalSlotIndex() + 9,
            0
        );

        assertEquals(-1, range.getStart());
        assertEquals(-1, range.getEnd());
    }

    @Test
    public void shiftClickRejectsOutOfRangeSlotIndex() {
        ContainerSingleBlockController.MergeRange range = ContainerSingleBlockController.transferTarget(
            ContainerSingleBlockController.firstInternalSlotIndex() + 3,
            false,
            ContainerSingleBlockController.firstInternalSlotIndex() + 3,
            3
        );

        assertEquals(-1, range.getStart());
        assertEquals(-1, range.getEnd());
    }

    @Test
    public void implementsSlotLayoutProviderInterface() {
        assertTrue(SlotLayoutProvider.class.isAssignableFrom(ContainerSingleBlockController.class));
    }

    @Test
    public void slotLayoutProviderReturnsPlayerInventoryDescriptor() {
        PlayerInventoryDescriptor desc = new PlayerInventoryDescriptor(8, 131, 8, 189, true);
        assertEquals(8, desc.x);
        assertEquals(131, desc.y);
        assertEquals(8, desc.hotbarX);
        assertEquals(189, desc.hotbarY);
        assertTrue(desc.enabled.booleanValue());
    }

    @Test
    public void slotLayoutProviderSlotGroupsContainExpectedIds() {
        SlotGroupDescriptor input = new SlotGroupDescriptor("input", 8, 17, 2, 5, 18, 18, "playerInventory", true);
        SlotGroupDescriptor output = new SlotGroupDescriptor("output", 8, 66, 2, 5, 18, 18, "playerInventory", true);
        SlotGroupDescriptor blueprint = new SlotGroupDescriptor("blueprint", 151, 8, 1, 1, 18, 18, "playerInventory", true);

        assertEquals("input", input.id);
        assertEquals(8, input.x);
        assertEquals(17, input.y);
        assertEquals(2, input.rows);
        assertEquals(5, input.cols);
        assertEquals(Integer.valueOf(18), input.slotWidth);
        assertEquals(Integer.valueOf(18), input.slotHeight);

        assertEquals("output", output.id);
        assertEquals(8, output.x);
        assertEquals(66, output.y);

        assertEquals("blueprint", blueprint.id);
        assertEquals(151, blueprint.x);
        assertEquals(8, blueprint.y);
        assertEquals(1, blueprint.rows);
        assertEquals(1, blueprint.cols);
    }

    @Test
    public void factoryGuiIdIsStable() {
        assertEquals(2, GuiHandler.GUI_SINGLE_BLOCK_FACTORY_CONTROLLER);
        assertFalse(GuiHandler.GUI_SINGLE_BLOCK_FACTORY_CONTROLLER == GuiHandler.GUI_SINGLE_BLOCK_CONTROLLER);
    }
}
