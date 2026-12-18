package com.fushu.mmceoneblock.common.tile;

import hellfirepvp.modularmachinery.common.util.IEnergyHandlerAsync;
import net.minecraftforge.energy.IEnergyStorage;

/**
 * Energy buffer for one {@code energy_input}/{@code energy_output} component.
 *
 * <p>Implements both the MMCE async handler (used by recipe threads) and the Forge
 * {@link IEnergyStorage} capability (used by cables). MMCE counts energy in {@code long},
 * Forge in {@code int}, so the Forge methods saturate at {@link Integer#MAX_VALUE} rather
 * than overflowing.</p>
 */
final class InternalEnergyHandler implements IEnergyHandlerAsync, IEnergyStorage {
    private final OneBlockComponentContext context;
    private final long capacity;
    private long energy;

    InternalEnergyHandler(OneBlockComponentContext context, long capacity) {
        this.context = context;
        this.capacity = Math.max(1L, capacity);
    }

    /** Restores a persisted value without firing a change notification. */
    void loadCurrentEnergy(long energy) {
        synchronized (context.stateLock()) {
            this.energy = Math.max(0L, Math.min(capacity, energy));
        }
    }

    @Override
    public long getCurrentEnergy() {
        synchronized (context.stateLock()) {
            return energy;
        }
    }

    @Override
    public void setCurrentEnergy(long energy) {
        boolean changed;
        synchronized (context.stateLock()) {
            long updated = Math.max(0L, Math.min(capacity, energy));
            changed = this.energy != updated;
            if (changed) {
                this.energy = updated;
            }
        }
        if (changed) {
            context.notifyContentsChanged();
        }
    }

    @Override
    public long getMaxEnergy() {
        return capacity;
    }

    @Override
    public boolean extractEnergy(long amount) {
        boolean changed;
        synchronized (context.stateLock()) {
            if (amount < 0L || energy < amount) {
                return false;
            }
            energy -= amount;
            changed = amount > 0L;
        }
        if (changed) {
            context.notifyContentsChanged();
        }
        return true;
    }

    @Override
    public boolean receiveEnergy(long amount) {
        boolean changed;
        synchronized (context.stateLock()) {
            if (amount < 0L || capacity - energy < amount) {
                return false;
            }
            energy += amount;
            changed = amount > 0L;
        }
        if (changed) {
            context.notifyContentsChanged();
        }
        return true;
    }

    @Override
    public int receiveEnergy(int maxReceive, boolean simulate) {
        int accepted;
        synchronized (context.stateLock()) {
            accepted = (int) Math.min(
                Math.max(0, maxReceive),
                Math.min(Integer.MAX_VALUE, capacity - energy)
            );
            if (!simulate && accepted > 0) {
                energy += accepted;
            }
        }
        if (!simulate && accepted > 0) {
            context.notifyContentsChanged();
        }
        return accepted;
    }

    @Override
    public int extractEnergy(int maxExtract, boolean simulate) {
        int extracted;
        synchronized (context.stateLock()) {
            extracted = (int) Math.min(
                Math.max(0, maxExtract),
                Math.min(Integer.MAX_VALUE, energy)
            );
            if (!simulate && extracted > 0) {
                energy -= extracted;
            }
        }
        if (!simulate && extracted > 0) {
            context.notifyContentsChanged();
        }
        return extracted;
    }

    @Override
    public int getEnergyStored() {
        synchronized (context.stateLock()) {
            return (int) Math.min(Integer.MAX_VALUE, energy);
        }
    }

    @Override
    public int getMaxEnergyStored() {
        return (int) Math.min(Integer.MAX_VALUE, capacity);
    }

    @Override
    public boolean canExtract() {
        return true;
    }

    @Override
    public boolean canReceive() {
        return true;
    }
}
