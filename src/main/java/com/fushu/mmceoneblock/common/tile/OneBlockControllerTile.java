package com.fushu.mmceoneblock.common.tile;

import com.fushu.mmceguiext.api.gui.IMachineGuiStyleProvider;
import com.fushu.mmceguiext.api.machine.IMultiMachineComponentProvider;
import com.fushu.mmceoneblock.common.config.MachineDefinition;
import com.fushu.mmceoneblock.common.registry.MachineRegistry;
import hellfirepvp.modularmachinery.common.machine.MachineComponent;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Collection;

/**
 * Behaviour shared by the normal and factory one-block controller tiles.
 *
 * <p>The two tiles cannot share a superclass because they must extend MMCE's
 * {@code TileMachineController} and {@code TileFactoryController} respectively. Everything that
 * only needs the {@link OneBlockControllerRuntime} therefore lives here as a default method, so
 * the concrete tiles are left with just the parts that genuinely differ: structure checking,
 * thread accounting, GUI style choice, and anything that touches inherited protected fields or
 * calls {@code super}.</p>
 *
 * <p>Mekanism gas delegation is deliberately <em>not</em> defaulted here. Those methods carry
 * {@code @Optional.Method} annotations that Forge strips when Mekanism is absent, and that
 * stripping only works on concrete class methods.</p>
 */
public interface OneBlockControllerTile
    extends MachineComponentStorage.Host, IMultiMachineComponentProvider, IMachineGuiStyleProvider {

    /** The runtime this tile delegates all one-block behaviour to. */
    OneBlockControllerRuntime oneBlockRuntime();

    /** Inherited from {@code TileEntity}; needed to resolve the definition from the placed block. */
    World getWorld();

    /** Inherited from {@code TileEntity}; needed to resolve the definition from the placed block. */
    BlockPos getPos();

    @Override
    default void setDefinitionId(@Nullable String definitionId) {
        oneBlockRuntime().setDefinitionId(definitionId);
    }

    @Override
    default String getDefinitionId() {
        return oneBlockRuntime().getDefinitionId(getWorld(), getPos());
    }

    @Nullable
    @Override
    default MachineDefinition getDefinition() {
        String id = getDefinitionId();
        return id.isEmpty() ? null : MachineRegistry.getDefinition(id);
    }

    /** Reads the definition id straight off the placed block, ignoring any cached id. */
    @Nullable
    default MachineDefinition resolveDefinitionFromBlock() {
        return oneBlockRuntime().resolveDefinitionFromBlock(getWorld(), getPos());
    }

    @Nonnull
    @Override
    default Collection<MachineComponent<?>> provideMachineComponents() {
        return oneBlockRuntime().provideMachineComponents();
    }

    /**
     * One-block controllers publish their components as a collection, never as a single
     * component, so this is always {@code null}.
     */
    @Nullable
    @Override
    default MachineComponent<?> provideComponent() {
        return null;
    }

    @Override
    default long getUniqueGroupID() {
        return oneBlockRuntime().getGroupId();
    }

    @Override
    default long getMachineComponentGroupId() {
        return oneBlockRuntime().getGroupId();
    }

    /** Number of configured item input slots; drives container slot layout. */
    default int getItemInputSlotCount() {
        return oneBlockRuntime().getItemInputSlotCount();
    }

    /** Whether {@code slot} is a configured item input, i.e. accepts manual insertion. */
    default boolean isItemInputInventorySlot(int slot) {
        return oneBlockRuntime().isItemInputInventorySlot(slot);
    }

    @Override
    default void clearTransientComponentCache() {
        oneBlockRuntime().clearTransientComponentCache();
    }

    /** Reads only the one-block payload, without the MMCE parent's NBT. Used by tests. */
    default void readOneBlockPayload(NBTTagCompound compound) {
        oneBlockRuntime().readPayload(compound);
    }

    /** Writes only the one-block payload, without the MMCE parent's NBT. Used by tests. */
    default void writeOneBlockPayload(NBTTagCompound compound) {
        oneBlockRuntime().writePayload(compound);
    }

    /** True when {@code capability} is one this tile answers from configured components. */
    default boolean isManagedOneBlockCapability(net.minecraftforge.common.capabilities.Capability<?> capability) {
        return oneBlockRuntime().isManagedCapability(capability);
    }
}
