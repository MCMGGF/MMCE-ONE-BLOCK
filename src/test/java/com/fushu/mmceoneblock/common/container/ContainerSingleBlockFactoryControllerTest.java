package com.fushu.mmceoneblock.common.container;

import com.fushu.mmceguiext.api.gui.SlotLayoutProvider;
import com.fushu.mmceoneblock.common.network.GuiHandler;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class ContainerSingleBlockFactoryControllerTest {

    @Test
    public void implementsSlotLayoutProvider() {
        assertTrue(SlotLayoutProvider.class.isAssignableFrom(ContainerSingleBlockFactoryController.class));
    }

    @Test
    public void factoryGuiIdDistinctFromRegular() {
        assertEquals(2, GuiHandler.GUI_SINGLE_BLOCK_FACTORY_CONTROLLER);
        assertFalse(GuiHandler.GUI_SINGLE_BLOCK_FACTORY_CONTROLLER == GuiHandler.GUI_SINGLE_BLOCK_CONTROLLER);
    }

    @Test
    public void factoryContainerExtendsFactoryContainer() {
        assertEquals(
            "hellfirepvp.modularmachinery.common.container.ContainerFactoryController",
            ContainerSingleBlockFactoryController.class.getSuperclass().getName()
        );
    }
}
