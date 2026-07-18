package com.fushu.mmceoneblock.common.network;

import com.fushu.mmceoneblock.common.container.ContainerSingleBlockController;
import com.fushu.mmceoneblock.common.container.ContainerSingleBlockFactoryController;
import hellfirepvp.modularmachinery.common.tiles.TileFactoryController;
import hellfirepvp.modularmachinery.common.tiles.TileMachineController;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.network.IGuiHandler;

import javax.annotation.Nullable;
import java.lang.reflect.Method;

public class GuiHandler implements IGuiHandler {
    public static final int GUI_SINGLE_BLOCK_CONTROLLER = 1;
    public static final int GUI_SINGLE_BLOCK_FACTORY_CONTROLLER = 2;

    @Override
    public Object getServerGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        if (!canOpen(player, world, x, y, z)) {
            return null;
        }
        TileEntity tile = world.getTileEntity(new BlockPos(x, y, z));

        if (id == GUI_SINGLE_BLOCK_FACTORY_CONTROLLER) {
            return tile instanceof TileFactoryController
                ? createFactoryContainer((TileFactoryController) tile, player)
                : null;
        }
        if (id == GUI_SINGLE_BLOCK_CONTROLLER) {
            return tile instanceof TileMachineController
                ? new ContainerSingleBlockController((TileMachineController) tile, player)
                : null;
        }
        return null;
    }

    @Override
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        if (!canOpen(player, world, x, y, z)) {
            return null;
        }
        TileEntity tile = world.getTileEntity(new BlockPos(x, y, z));

        if (id == GUI_SINGLE_BLOCK_FACTORY_CONTROLLER) {
            if (!(tile instanceof TileFactoryController)) {
                return null;
            }
            ContainerSingleBlockFactoryController container = createFactoryContainer((TileFactoryController) tile, player);
            Object gui = createFactoryClientGui(container);
            return gui != null ? gui : container;
        }
        if (id == GUI_SINGLE_BLOCK_CONTROLLER) {
            if (!(tile instanceof TileMachineController)) {
                return null;
            }
            ContainerSingleBlockController container = new ContainerSingleBlockController((TileMachineController) tile, player);
            Object gui = createClientGui(container);
            return gui != null ? gui : container;
        }
        return null;
    }

    private boolean canOpen(EntityPlayer player, World world, int x, int y, int z) {
        if (player == null || world == null) {
            return false;
        }
        BlockPos pos = new BlockPos(x, y, z);
        return world.isBlockLoaded(pos)
            && player.world == world
            && player.getDistanceSqToCenter(pos) <= 64.0D;
    }

    private static ContainerSingleBlockFactoryController createFactoryContainer(TileFactoryController owner, EntityPlayer opening) {
        return new ContainerSingleBlockFactoryController(owner, opening);
    }

    @Nullable
    private Object createClientGui(ContainerSingleBlockController container) {
        try {
            Class<?> bridgeClass = Class.forName("com.fushu.mmceoneblock.client.ClientGuiBridge");
            Method method = bridgeClass.getMethod("createSingleBlockControllerGui", ContainerSingleBlockController.class);
            return method.invoke(null, container);
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return null;
        }
    }

    @Nullable
    private Object createFactoryClientGui(ContainerSingleBlockFactoryController container) {
        try {
            Class<?> bridgeClass = Class.forName("com.fushu.mmceoneblock.client.ClientGuiBridge");
            Method method = bridgeClass.getMethod("createSingleBlockFactoryControllerGui", ContainerSingleBlockFactoryController.class);
            return method.invoke(null, container);
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return null;
        }
    }
}
