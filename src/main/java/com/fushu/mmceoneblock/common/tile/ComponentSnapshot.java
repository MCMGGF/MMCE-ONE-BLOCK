package com.fushu.mmceoneblock.common.tile;

import hellfirepvp.modularmachinery.common.machine.IOType;

/**
 * An immutable read of one component's contents, taken under the resource state lock.
 *
 * <p>Snapshots exist so GUI/customData publishing never touches live tanks: the synchronizer
 * takes a batch of these and formats them without holding the lock.</p>
 */
final class ComponentSnapshot {
    final String id;
    final String kind;
    final IOType ioType;
    final long amount;
    final long capacity;
    final String name;
    final String localizedName;
    final int slots;
    final int occupiedSlots;
    final long itemCount;

    ComponentSnapshot(String id,
                      String kind,
                      IOType ioType,
                      long amount,
                      long capacity,
                      String name,
                      String localizedName,
                      int slots,
                      int occupiedSlots,
                      long itemCount) {
        this.id = id;
        this.kind = kind;
        this.ioType = ioType;
        this.amount = amount;
        this.capacity = capacity;
        this.name = name == null ? "" : name;
        this.localizedName = localizedName == null ? "" : localizedName;
        this.slots = slots;
        this.occupiedSlots = occupiedSlots;
        this.itemCount = itemCount;
    }

    /** Fill fraction clamped to 0..1; zero when the component has no capacity. */
    float ratio() {
        return capacity <= 0L
            ? 0.0F
            : Math.max(0.0F, Math.min(1.0F, amount / (float) capacity));
    }
}
