package com.fushu.mmceoneblock.common.tile;

import com.fushu.mmceoneblock.common.config.MachineComponentDefinition;
import net.minecraft.nbt.NBTTagCompound;

import javax.annotation.Nullable;

/** Energy buffer for one component, exposed to MMCE recipes and to Forge energy cables. */
final class EnergyRuntime extends ComponentRuntime {
    final InternalEnergyHandler handler;

    EnergyRuntime(OneBlockComponentContext context, MachineComponentDefinition definition, long groupId) {
        super(context, definition, groupId);
        // Energy capacity stays a long here; only the Forge capability view saturates to int.
        long configured = definition.getCapacity() == null
            ? OneBlockResourceState.getLong(definition.getRaw(), "capacity", 1000L)
            : definition.getCapacity().longValue();
        handler = new InternalEnergyHandler(context, Math.max(1L, configured));
    }

    @Override
    NBTTagCompound writeToTag() {
        NBTTagCompound tag = baseTag();
        tag.setLong("energy", handler.getCurrentEnergy());
        return tag;
    }

    @Nullable
    @Override
    NBTTagCompound readFromTag(NBTTagCompound tag) {
        handler.loadCurrentEnergy(tag.getLong("energy"));
        return null;
    }

    @Override
    ComponentSnapshot snapshot() {
        return new ComponentSnapshot(
            id, kind, ioType, handler.getCurrentEnergy(), handler.getMaxEnergy(), "", "", 0, 0, 0L
        );
    }
}
