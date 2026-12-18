package com.fushu.mmceoneblock.common.tile;

import com.fushu.mmceoneblock.common.config.MachineComponentDefinition;
import github.kasuminova.mmce.common.util.MultiGasTank;
import mekanism.api.gas.GasStack;
import net.minecraft.nbt.NBTTagCompound;

import javax.annotation.Nullable;

/**
 * Gas tank for one component.
 *
 * <p>Backed by MMCE's {@code MultiGasTank} with a single slot. Mekanism is a soft dependency,
 * so this class is only ever reached through paths guarded by the component kind.</p>
 */
final class GasRuntime extends ComponentRuntime {
    final MultiGasTank tank;

    GasRuntime(OneBlockComponentContext context, MachineComponentDefinition definition, long groupId) {
        super(context, definition, groupId);
        tank = new MultiGasTank(configuredCapacity(definition, 1000), 1);
        tank.setOnSlotChanged(slot -> context.notifyContentsChanged());
    }

    /** Trims contents that exceed capacity, e.g. after the config lowered it. */
    void clampContents() {
        GasStack gas = tank.getGasInSlot(0);
        if (gas != null && gas.amount > tank.getCapacity()) {
            GasStack clamped = gas.copy();
            clamped.amount = tank.getCapacity();
            tank.setGasInSlot(0, clamped);
        }
    }

    @Override
    NBTTagCompound writeToTag() {
        NBTTagCompound tag = baseTag();
        tank.writeToNBT(tag, "gas");
        return tag;
    }

    @Nullable
    @Override
    NBTTagCompound readFromTag(NBTTagCompound tag) {
        tank.readFromNBT(tag, "gas");
        clampContents();
        return null;
    }

    @Override
    ComponentSnapshot snapshot() {
        GasStack gas = tank.getGasInSlot(0);
        int amount = gas == null ? 0 : Math.max(0, gas.amount);
        String name = gas == null || gas.getGas() == null ? "" : gas.getGas().getName();
        String localized = gas == null || gas.getGas() == null ? "" : gas.getGas().getLocalizedName();
        return new ComponentSnapshot(id, kind, ioType, amount, tank.getCapacity(), name, localized, 0, 0, 0L);
    }
}
