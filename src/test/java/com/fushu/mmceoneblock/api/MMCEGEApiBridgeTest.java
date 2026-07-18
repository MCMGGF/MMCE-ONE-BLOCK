package com.fushu.mmceoneblock.api;

import org.junit.Test;

import java.lang.reflect.Method;
import java.util.Collection;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public final class MMCEGEApiBridgeTest {
    @Test
    public void publishesMmcegeComponentProviderApiBeforeLocalPackValidation() throws Exception {
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        Class<?> provider = loader.loadClass("com.fushu.mmceguiext.api.machine.IMultiMachineComponentProvider");

        Method provide = provider.getMethod("provideMachineComponents");
        Method group = provider.getMethod("getMachineComponentGroupId");

        assertEquals(Collection.class, provide.getReturnType());
        assertEquals(Long.TYPE, group.getReturnType());
    }

    @Test
    public void exposesGuiStyleRegistrationMethods() throws Exception {
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        Class<?> api = loader.loadClass("com.fushu.mmceguiext.api.gui.MachineGuiStyleApi");
        Class<?> resourceLocation = loader.loadClass("net.minecraft.util.ResourceLocation");
        Class<?> controllerStyle = loader.loadClass(
            "com.fushu.mmceguiext.client.config.MachineGuiStyleManager$ControllerStyle"
        );

        assertNotNull(api.getMethod("newControllerStyle"));
        assertNotNull(api.getMethod("resolveMachineControllerStyle", resourceLocation));
        assertNotNull(api.getMethod("resolveFactoryControllerStyle", resourceLocation));
        assertNotNull(api.getMethod("registerMachineControllerStyle", resourceLocation, controllerStyle));
        assertNotNull(api.getMethod("registerFactoryControllerStyle", resourceLocation, controllerStyle));
        assertNotNull(api.getMethod("clearExternalStyles"));
    }

    @Test
    public void keepsApiContractStableAcrossExampleUpdates() throws Exception {
        Class<?> provider = Thread.currentThread()
            .getContextClassLoader()
            .loadClass("com.fushu.mmceguiext.api.machine.IMultiMachineComponentProvider");

        assertNotNull(provider.getMethod("provideComponents"));
    }

    @Test
    public void exposesControllerGuiStyleProviderApi() throws Exception {
        Class<?> provider = Thread.currentThread()
            .getContextClassLoader()
            .loadClass("com.fushu.mmceguiext.api.gui.IMachineGuiStyleProvider");

        assertNotNull(provider.getMethod("getMachineControllerGuiStyle"));
    }

    @Test
    public void exposesResizableControllerGuiConstructorForSingleBlockBridge() throws Exception {
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        Class<?> gui = loader.loadClass("com.fushu.mmceguiext.client.gui.GuiMachineControllerResizable");
        Class<?> guiScreen = loader.loadClass("net.minecraft.client.gui.GuiScreen");
        Class<?> container = loader.loadClass("hellfirepvp.modularmachinery.common.container.ContainerController");

        assertTrue(guiScreen.isAssignableFrom(gui));
        assertNotNull(gui.getConstructor(container));
    }

    @Test
    public void exposesSlotLayoutApiContracts() throws Exception {
        ClassLoader loader = Thread.currentThread().getContextClassLoader();

        Class<?> provider = loader.loadClass("com.fushu.mmceguiext.api.gui.SlotLayoutProvider");
        assertNotNull(provider.getMethod("getSlotGroups"));
        assertNotNull(provider.getMethod("getPlayerInventory"));

        Class<?> slotGroup = loader.loadClass("com.fushu.mmceguiext.api.gui.SlotGroupDescriptor");
        assertNotNull(slotGroup.getConstructor(
            String.class, Integer.TYPE, Integer.TYPE, Integer.TYPE, Integer.TYPE,
            Integer.class, Integer.class, String.class, Boolean.class
        ));

        Class<?> playerInv = loader.loadClass("com.fushu.mmceguiext.api.gui.PlayerInventoryDescriptor");
        assertNotNull(playerInv.getConstructor(
            Integer.TYPE, Integer.TYPE, Integer.TYPE, Integer.TYPE, Boolean.class
        ));
    }

    @Test
    public void exposesFactoryResizableGuiConstructor() throws Exception {
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        Class<?> gui = loader.loadClass("com.fushu.mmceguiext.client.gui.GuiFactoryControllerResizable");
        Class<?> guiScreen = loader.loadClass("net.minecraft.client.gui.GuiScreen");
        Class<?> container = loader.loadClass("hellfirepvp.modularmachinery.common.container.ContainerFactoryController");

        assertTrue(guiScreen.isAssignableFrom(gui));
        assertNotNull(gui.getConstructor(container));
    }
}
