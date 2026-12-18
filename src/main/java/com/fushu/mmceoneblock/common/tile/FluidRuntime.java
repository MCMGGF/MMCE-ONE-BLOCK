package com.fushu.mmceoneblock.common.tile;

import com.fushu.mmceoneblock.common.config.MachineComponentDefinition;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.FluidStack;

import javax.annotation.Nullable;

/** Fluid tank for one component, exposed to MMCE recipes and to Forge fluid pipes. */
final class FluidRuntime extends ComponentRuntime {
    final SyncingFluidTank tank;

    FluidRuntime(OneBlockComponentContext context, MachineComponentDefinition definition, long groupId) {
        super(context, definition, groupId);
        tank = new SyncingFluidTank(configuredCapacity(definition, 1000), context::notifyContentsChanged);
    }

    /** Trims contents that exceed capacity, e.g. after the config lowered it. */
    void clampContents() {
        FluidStack fluid = tank.getFluid();
        if (fluid != null && fluid.amount > tank.getCapacity()) {
            FluidStack clamped = fluid.copy();
            clamped.amount = tank.getCapacity();
            tank.setFluid(clamped);
        }
    }

    @Override
    NBTTagCompound writeToTag() {
        return tank.writeToNBT(baseTag());
    }

    @Nullable
    @Override
    NBTTagCompound readFromTag(NBTTagCompound tag) {
        tank.readFromNBT(tag);
        clampContents();
        return null;
    }

    @Override
    ComponentSnapshot snapshot() {
        FluidStack fluid = tank.getFluid();
        int amount = fluid == null ? 0 : Math.max(0, fluid.amount);
        String name = fluid == null || fluid.getFluid() == null ? "" : fluid.getFluid().getName();
        String localized = fluid == null || fluid.getFluid() == null ? "" : fluid.getLocalizedName();
        return new ComponentSnapshot(id, kind, ioType, amount, tank.getCapacity(), name, localized, 0, 0, 0L);
    }
}
