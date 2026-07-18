package com.fushu.mmceoneblock.common.container;

import com.fushu.mmceguiext.api.gui.PlayerInventoryDescriptor;
import com.fushu.mmceguiext.api.gui.SlotGroupDescriptor;
import com.fushu.mmceguiext.api.gui.SlotLayoutProvider;
import hellfirepvp.modularmachinery.common.container.ContainerFactoryController;
import hellfirepvp.modularmachinery.common.tiles.TileFactoryController;
import net.minecraft.entity.player.EntityPlayer;

import java.util.ArrayList;
import java.util.List;

public class ContainerSingleBlockFactoryController extends ContainerFactoryController implements SlotLayoutProvider {
    private static final int BLUEPRINT_SLOT_X = 255;
    private static final int BLUEPRINT_SLOT_Y = 8;
    private static final int SLOT_SIZE = 18;
    private static final int PLAYER_INVENTORY_X = 112;
    private static final int PLAYER_INVENTORY_Y = 131;
    private static final int PLAYER_HOTBAR_Y = 189;

    public ContainerSingleBlockFactoryController(TileFactoryController owner, EntityPlayer opening) {
        super(owner, opening);
    }

    @Override
    public List<SlotGroupDescriptor> getSlotGroups() {
        List<SlotGroupDescriptor> groups = new ArrayList<SlotGroupDescriptor>();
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

}
