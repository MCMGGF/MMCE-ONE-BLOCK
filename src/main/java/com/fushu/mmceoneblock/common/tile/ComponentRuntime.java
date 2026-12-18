package com.fushu.mmceoneblock.common.tile;

import com.fushu.mmceoneblock.common.config.MachineComponentDefinition;
import hellfirepvp.modularmachinery.common.machine.IOType;
import net.minecraft.nbt.NBTTagCompound;

import javax.annotation.Nullable;

/**
 * One configured component's live storage.
 *
 * <p>Each declared component id owns exactly one runtime and one MMCE machine component, so
 * reordering the component list in JSON restores contents by id rather than by position.</p>
 */
abstract class ComponentRuntime {
    final OneBlockComponentContext context;
    final String id;
    final String kind;
    final IOType ioType;
    final long groupId;

    ComponentRuntime(OneBlockComponentContext context, MachineComponentDefinition definition, long groupId) {
        this.context = context;
        this.id = definition.getId();
        this.kind = OneBlockResourceState.componentKind(definition);
        this.ioType = OneBlockResourceState.componentIo(definition);
        this.groupId = groupId;
    }

    /** Serialises current contents, including the type/io discriminators from {@link #baseTag()}. */
    abstract NBTTagCompound writeToTag();

    /**
     * Restores contents from {@code tag}.
     *
     * @return leftover data that did not fit this runtime (for example items beyond the
     *     configured slot count), or {@code null} when everything was consumed. Leftovers are
     *     parked in the unclaimed payload so shrinking a component does not destroy contents.
     */
    @Nullable
    abstract NBTTagCompound readFromTag(NBTTagCompound tag);

    /** Immutable read of current contents for GUI/customData publishing. */
    abstract ComponentSnapshot snapshot();

    /**
     * Starts a tag carrying the discriminators the loader matches on.
     *
     * <p>{@code type} is compared against the configured kind on load; a mismatch means the
     * component changed type and the stored data is parked as unclaimed instead of applied.</p>
     */
    NBTTagCompound baseTag() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("type", kind);
        tag.setString("io", ioType == IOType.OUTPUT ? "output" : "input");
        return tag;
    }

    /** Capacity from explicit config, then the raw JSON, then {@code fallback}; clamped to int range. */
    static int configuredCapacity(MachineComponentDefinition component, int fallback) {
        long configured = component.getCapacity() == null
            ? OneBlockResourceState.getLong(component.getRaw(), "capacity", fallback)
            : component.getCapacity().longValue();
        return (int) Math.max(1L, Math.min(Integer.MAX_VALUE, configured));
    }
}
