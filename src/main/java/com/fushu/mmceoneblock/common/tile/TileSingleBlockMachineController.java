package com.fushu.mmceoneblock.common.tile;

import com.fushu.mmceoneblock.common.config.MachineDefinition;
import hellfirepvp.modularmachinery.common.block.BlockController;
import hellfirepvp.modularmachinery.common.crafting.ActiveMachineRecipe;
import hellfirepvp.modularmachinery.common.crafting.helper.RecipeCraftingContext;
import hellfirepvp.modularmachinery.common.machine.DynamicMachine;
import hellfirepvp.modularmachinery.common.machine.RecipeThread;
import hellfirepvp.modularmachinery.common.machine.TaggedPositionBlockArray;
import hellfirepvp.modularmachinery.common.tiles.TileMachineController;
import hellfirepvp.modularmachinery.common.util.IOInventory;
import mekanism.api.gas.IGasHandler;
import mekanism.api.gas.ITubeConnection;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fml.common.Optional;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * The normal (non-factory) one-block controller tile.
 *
 * <p>Shared one-block behaviour comes from {@link OneBlockControllerTile}; what remains here is
 * structure checking against a synthetic single-block pattern, single-thread accounting, and the
 * overrides that touch MMCE's inherited protected fields.</p>
 */
@Optional.InterfaceList({
    @Optional.Interface(modid = "mekanism", iface = "mekanism.api.gas.IGasHandler"),
    @Optional.Interface(modid = "mekanism", iface = "mekanism.api.gas.ITubeConnection")
})
public class TileSingleBlockMachineController extends TileMachineController
    implements OneBlockControllerTile, IGasHandler, ITubeConnection {

    private final OneBlockControllerRuntime runtime;

    public TileSingleBlockMachineController() {
        super();
        runtime = new OneBlockControllerRuntime(this);
    }

    public TileSingleBlockMachineController(@Nullable IBlockState state, @Nullable String definitionId) {
        this();
        runtime.setDefinitionId(definitionId);
        if (state != null && state.getBlock() instanceof BlockController) {
            controllerRotation = state.getValue(BlockController.FACING);
        }
    }

    @Override
    public OneBlockControllerRuntime oneBlockRuntime() {
        return runtime;
    }

    @Override
    protected void checkRotation() {
        if (world == null || pos == null || !world.isBlockLoaded(pos)) {
            return;
        }
        IBlockState state = world.getBlockState(pos);
        if (state.getBlock() instanceof BlockController) {
            controllerRotation = state.getValue(BlockController.FACING);
        }
        if (controllerRotation == null) {
            controllerRotation = EnumFacing.NORTH;
        }
    }

    @Override
    protected boolean checkStructure() {
        if (!canCheckStructure()) {
            return true;
        }
        lastStructureCheckTick = ticksExisted;
        checkRotation();

        MachineDefinition definition = getDefinition();
        DynamicMachine machine = definition == null
            ? null
            : runtime.resolveBackingMachine(definition, "machine");
        if (machine == null || (machine.isRequiresBlueprint() && !machine.equals(getBlueprintMachine()))) {
            resetMachine(true);
            return true;
        }
        if (!world.isBlockLoaded(pos)) {
            return false;
        }
        if (isStructureFormed()
            && machine.equals(foundMachine)
            && foundPattern != null
            && foundPattern.matches(world, pos, true, foundReplacements)) {
            return true;
        }

        prevMachine = foundMachine;
        foundMachine = machine;
        parentMachine = machine;
        foundPattern = createSyntheticPattern();
        foundReplacements = new DynamicMachine.ModifierReplacementMap();
        foundDynamicPatterns.clear();
        runtime.syncDefinition(definition);
        onStructureFormed();
        return true;
    }

    /** A one-block pattern: the controller position alone, so the structure is always "complete". */
    public TaggedPositionBlockArray createSyntheticPattern() {
        return runtime.createSyntheticPattern(world, pos);
    }

    @Override
    public void updateComponents() {
        super.updateComponents();
        runtime.updateOneBlockCustomData(true);
    }

    @Override
    public RecipeCraftingContext createContext(ActiveMachineRecipe activeRecipe) {
        return super.createContext(activeRecipe);
    }

    @Nullable
    @Override
    public ResourceLocation getMachineControllerGuiStyle() {
        return runtime.resolveGuiStyle(getDefinition());
    }

    @Override
    public void readCustomNBT(NBTTagCompound compound) {
        super.readCustomNBT(compound);
        runtime.readPayload(compound);
    }

    @Override
    public void writeCustomNBT(NBTTagCompound compound) {
        super.writeCustomNBT(compound);
        runtime.writePayload(compound);
    }

    @Override
    public boolean hasCapability(@Nonnull Capability<?> capability, @Nullable EnumFacing facing) {
        if (isManagedOneBlockCapability(capability)) {
            return runtime.hasCapability(capability, facing);
        }
        return super.hasCapability(capability, facing);
    }

    @Nullable
    @Override
    public <T> T getCapability(@Nonnull Capability<T> capability, @Nullable EnumFacing facing) {
        if (isManagedOneBlockCapability(capability)) {
            return runtime.getCapability(capability, facing);
        }
        return super.getCapability(capability, facing);
    }

    @Override
    @Optional.Method(modid = "mekanism")
    public boolean canTubeConnect(EnumFacing side) {
        return runtime.canTubeConnect(side);
    }

    @Override
    @Optional.Method(modid = "mekanism")
    public int receiveGas(EnumFacing side, mekanism.api.gas.GasStack stack, boolean doTransfer) {
        return runtime.receiveGas(side, stack, doTransfer);
    }

    @Override
    @Optional.Method(modid = "mekanism")
    public mekanism.api.gas.GasStack drawGas(EnumFacing side, int amount, boolean doTransfer) {
        return runtime.drawGas(side, amount, doTransfer);
    }

    @Override
    @Optional.Method(modid = "mekanism")
    public boolean canReceiveGas(EnumFacing side, mekanism.api.gas.Gas type) {
        return runtime.canReceiveGas(side, type);
    }

    @Override
    @Optional.Method(modid = "mekanism")
    public boolean canDrawGas(EnumFacing side, mekanism.api.gas.Gas type) {
        return runtime.canDrawGas(side, type);
    }

    @Nonnull
    @Override
    @Optional.Method(modid = "mekanism")
    public mekanism.api.gas.GasTankInfo[] getTankInfo() {
        return runtime.getTankInfo();
    }

    @Override
    public void invalidate() {
        runtime.clearTransientComponentCache();
        super.invalidate();
    }

    @Override
    public void onChunkUnload() {
        runtime.clearTransientComponentCache();
        super.onChunkUnload();
    }

    @Override
    public IOInventory getInventory() {
        return inventory;
    }

    @Override
    public void setInventory(IOInventory inv) {
        inventory = inv;
    }

    @Override
    public int getTicksExisted() {
        return ticksExisted;
    }

    @Override
    public void markStorageDirty() {
        markNoUpdateSync();
    }

    @Override
    public void markStorageForUpdate() {
        markForUpdateSync();
    }

    @Override
    public int getActiveRuntimeThreadCount() {
        int active = 0;
        for (RecipeThread thread : getRecipeThreadList()) {
            if (thread != null && thread.getActiveRecipe() != null) {
                active++;
            }
        }
        return active;
    }

    /** Normal controllers run a single recipe at a time. */
    @Override
    public int getRuntimeThreadCapacity() {
        return getDefinition() == null ? 0 : 1;
    }

    @Override
    public void markDirty() {
        super.markDirty();
    }

    @Override
    public NBTTagCompound getCustomDataTag() {
        return customData;
    }

    @Override
    public void setCustomDataTag(NBTTagCompound tag) {
        customData = tag;
    }
}
