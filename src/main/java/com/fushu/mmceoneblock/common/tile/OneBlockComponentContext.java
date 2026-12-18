package com.fushu.mmceoneblock.common.tile;

import hellfirepvp.modularmachinery.common.util.IOInventory;

import javax.annotation.Nullable;

/**
 * The slice of {@link OneBlockResourceState} that individual component runtimes need.
 *
 * <p>Runtimes used to be inner classes of the resource state, which meant every runtime
 * implicitly captured the whole state object. They now take this interface instead, so each
 * runtime can be a top-level class that is testable on its own and only sees the inventory
 * plus the change/lock hooks it actually uses.</p>
 */
interface OneBlockComponentContext {
    /** The controller inventory backing item components, or {@code null} before the first rebuild. */
    @Nullable
    IOInventory getInventory();

    /** Marks the owning tile dirty and pushes a client sync when contents change. */
    void notifyContentsChanged();

    /**
     * The monitor guarding all mutable runtime state.
     *
     * <p>Energy accounting must read-modify-write under the same lock the resource state uses
     * for NBT and rebuilds, otherwise a recipe thread could observe a half-applied transfer.</p>
     */
    Object stateLock();
}
