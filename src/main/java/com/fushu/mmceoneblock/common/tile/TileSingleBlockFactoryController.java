package com.fushu.mmceoneblock.common.tile;

import com.fushu.mmceguiext.api.gui.IMachineGuiStyleProvider;
import com.fushu.mmceguiext.api.machine.IMultiMachineComponentProvider;
import com.fushu.mmceoneblock.MMCEOneBlock;
import com.fushu.mmceoneblock.common.block.BlockSingleBlockMachineController;
import com.fushu.mmceoneblock.common.config.MachineDefinition;
import com.fushu.mmceoneblock.common.registry.MachineRegistry;
import github.kasuminova.mmce.common.tile.base.MachineCombinationComponent;
import hellfirepvp.modularmachinery.common.block.BlockController;
import hellfirepvp.modularmachinery.common.crafting.ActiveMachineRecipe;
import hellfirepvp.modularmachinery.common.crafting.helper.ProcessingComponent;
import hellfirepvp.modularmachinery.common.crafting.helper.RecipeCraftingContext;
import hellfirepvp.modularmachinery.common.machine.DynamicMachine;
import hellfirepvp.modularmachinery.common.machine.MachineComponent;
import hellfirepvp.modularmachinery.common.machine.RecipeThread;
import hellfirepvp.modularmachinery.common.machine.TaggedPositionBlockArray;
import hellfirepvp.modularmachinery.common.tiles.TileFactoryController;
import hellfirepvp.modularmachinery.common.tiles.base.MachineComponentTile;
import hellfirepvp.modularmachinery.common.util.BlockArray;
import hellfirepvp.modularmachinery.common.util.IBlockStateDescriptor;
import hellfirepvp.modularmachinery.common.util.IOInventory;
import mekanism.api.gas.IGasHandler;
import mekanism.api.gas.ITubeConnection;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fml.common.Optional;
import net.minecraftforge.items.CapabilityItemHandler;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Collection;
import java.util.Collections;
import java.util.Locale;
import java.util.Map;

@Optional.InterfaceList({
    @Optional.Interface(modid = "mekanism", iface = "mekanism.api.gas.IGasHandler"),
    @Optional.Interface(modid = "mekanism", iface = "mekanism.api.gas.ITubeConnection")
})
public class TileSingleBlockFactoryController extends TileFactoryController
    implements MachineComponentStorage.Host, MachineComponentTile, MachineCombinationComponent,
    IMultiMachineComponentProvider, IMachineGuiStyleProvider, IGasHandler, ITubeConnection {

    private static final int BLUEPRINT = BLUEPRINT_SLOT;

    private final MachineComponentStorage storage;
    private ResourceLocation lastMissingMachine = null;

    public TileSingleBlockFactoryController() {
        super();
        this.storage = new MachineComponentStorage(this);
    }

    public TileSingleBlockFactoryController(@Nullable IBlockState state, @Nullable String definitionId) {
        this();
        storage.setDefinitionId(definitionId);
        if (state != null && state.getBlock() instanceof BlockController) {
            this.controllerRotation = state.getValue(BlockController.FACING);
        }
    }

    @Override
    public void setDefinitionId(@Nullable String definitionId) {
        storage.setDefinitionId(definitionId);
    }

    @Override
    public String getDefinitionId() {
        String fromStorage = storage.getDefinitionId();
        if (!fromStorage.isEmpty()) {
            return fromStorage;
        }
        return resolveDefinitionFromBlock();
    }

    private String resolveDefinitionFromBlock() {
        if (this.world == null || this.pos == null || !this.world.isBlockLoaded(this.pos)) {
            return "";
        }
        if (!(this.world.getBlockState(this.pos).getBlock() instanceof BlockSingleBlockMachineController)) {
            return "";
        }
        BlockSingleBlockMachineController block =
            (BlockSingleBlockMachineController) this.world.getBlockState(this.pos).getBlock();
        MachineDefinition definition = block.getDefinition();
        if (definition != null && !definition.getId().equals(storage.getDefinitionId())) {
            setDefinitionId(definition.getId());
            return definition.getId();
        }
        return definition == null ? "" : definition.getId();
    }

    @Nullable
    @Override
    public MachineDefinition getDefinition() {
        String id = getDefinitionId();
        return id.isEmpty() ? null : MachineRegistry.getDefinition(id);
    }

    // ==================== Structure ====================

    @Override
    protected boolean canCheckStructure() {
        return getDefinition() != null;
    }

    @Override
    protected boolean checkStructure() {
        if (!canCheckStructure()) {
            return true;
        }
        this.lastStructureCheckTick = this.ticksExisted;
        checkRotation();

        MachineDefinition definition = getDefinition();
        if (definition == null) {
            resetMachine(true);
            return true;
        }

        DynamicMachine machine = hellfirepvp.modularmachinery.common.machine.MachineRegistry
            .getRegistry()
            .getMachine(definition.getMachine());
        if (machine == null) {
            if (!definition.getMachine().equals(this.lastMissingMachine)) {
                MMCEOneBlock.log.warn("One-block factory '{}' points to unknown MMCE machine '{}'.",
                    definition.getId(), definition.getMachine());
                this.lastMissingMachine = definition.getMachine();
            }
            resetMachine(true);
            return true;
        }
        this.lastMissingMachine = null;

        if (machine.isRequiresBlueprint() && !machine.equals(getBlueprintMachine())) {
            resetMachine(true);
            return true;
        }

        if (!getWorld().isBlockLoaded(getPos())) {
            return false;
        }

        if (isStructureFormed()
            && machine.equals(this.foundMachine)
            && this.foundPattern != null
            && this.foundPattern.matches(getWorld(), getPos(), true, this.foundReplacements)) {
            return true;
        }

        this.prevMachine = this.foundMachine;
        this.foundMachine = machine;
        this.parentMachine = machine;
        this.foundPattern = createSyntheticPattern();
        this.foundReplacements = new DynamicMachine.ModifierReplacementMap();
        this.foundDynamicPatterns.clear();
        storage.syncDefinition(definition);
        onStructureFormed();
        storage.ensureRuntimeComponentsReady();
        return true;
    }

    private TaggedPositionBlockArray createSyntheticPattern() {
        TaggedPositionBlockArray pattern = new TaggedPositionBlockArray();
        IBlockState state = getWorld().getBlockState(getPos());
        BlockArray.BlockInformation info = new BlockArray.BlockInformation(Collections.singletonList(
            IBlockStateDescriptor.of(state.getBlock())
        ));
        pattern.addBlock(BlockPos.ORIGIN, info);
        pattern.flushTileBlocksCache();
        return pattern;
    }

    // ==================== Components ====================

    @Override
    protected void updateComponents() {
        super.updateComponents();
        storage.ensureRuntimeComponentsReady();
        storage.updateOneBlockCustomData(true);
    }

    @Override
    public RecipeCraftingContext createContext(ActiveMachineRecipe activeRecipe) {
        storage.ensureRuntimeComponentsReady();
        return super.createContext(activeRecipe);
    }

    @Nullable
    @Override
    public MachineComponent<?> provideComponent() {
        Collection<MachineComponent<?>> components = storage.provideMachineComponents();
        return components.isEmpty() ? null : components.iterator().next();
    }

    @Nonnull
    @Override
    public Collection<MachineComponent<?>> provideComponents() {
        return storage.provideMachineComponents();
    }

    @Nonnull
    @Override
    public Collection<MachineComponent<?>> provideMachineComponents() {
        return storage.provideMachineComponents();
    }

    @Override
    public long getUniqueGroupID() {
        return storage.getGroupId();
    }

    @Override
    public long getMachineComponentGroupId() {
        return storage.getGroupId();
    }

    // ==================== Factory Thread Semantics ====================

    @Override
    public int getMaxThreads() {
        MachineDefinition definition = getDefinition();
        if (definition == null) {
            return isStructureFormed() ? super.getMaxThreads() : 0;
        }
        DynamicMachine machine = hellfirepvp.modularmachinery.common.machine.MachineRegistry
            .getRegistry()
            .getMachine(definition.getMachine());
        if (machine == null) {
            return isStructureFormed() ? super.getMaxThreads() : 0;
        }
        return Math.max(0, machine.getMaxThreads() + getExtraThreadCount());
    }

    // ==================== NBT ====================

    @Override
    public void readCustomNBT(NBTTagCompound compound) {
        super.readCustomNBT(compound);
        storage.readOneBlockPayload(compound);
    }

    @Override
    public void writeCustomNBT(NBTTagCompound compound) {
        super.writeCustomNBT(compound);
        storage.writeOneBlockPayload(compound);
    }

    // ==================== Capabilities ====================

    @Override
    public boolean hasCapability(@Nonnull Capability<?> capability, @Nullable EnumFacing facing) {
        if (capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) {
            return storage.hasEnabledComponentKind("item");
        }
        if (capability == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) {
            return storage.hasEnabledComponentKind("fluid");
        }
        if (capability == CapabilityEnergy.ENERGY) {
            return storage.hasEnabledComponentKind("energy");
        }
        return super.hasCapability(capability, facing);
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public <T> T getCapability(@Nonnull Capability<T> capability, @Nullable EnumFacing facing) {
        if (capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY && storage.hasEnabledComponentKind("item")) {
            return (T) storage.getItemHandler();
        }
        if (capability == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY && storage.hasEnabledComponentKind("fluid")) {
            return (T) storage.getFluidTank();
        }
        if (capability == CapabilityEnergy.ENERGY && storage.hasEnabledComponentKind("energy")) {
            return (T) storage.getEnergyHandler();
        }
        return super.getCapability(capability, facing);
    }

    // ==================== Gas Handler Delegation ====================

    @Override
    @Optional.Method(modid = "mekanism")
    public boolean canTubeConnect(EnumFacing side) {
        return storage.canTubeConnect(side);
    }

    @Override
    @Optional.Method(modid = "mekanism")
    public int receiveGas(EnumFacing side, mekanism.api.gas.GasStack stack, boolean doTransfer) {
        return storage.receiveGas(side, stack, doTransfer);
    }

    @Override
    @Optional.Method(modid = "mekanism")
    public mekanism.api.gas.GasStack drawGas(EnumFacing side, int amount, boolean doTransfer) {
        return storage.drawGas(side, amount, doTransfer);
    }

    @Override
    @Optional.Method(modid = "mekanism")
    public boolean canReceiveGas(EnumFacing side, mekanism.api.gas.Gas type) {
        return storage.canReceiveGas(side, type);
    }

    @Override
    @Optional.Method(modid = "mekanism")
    public boolean canDrawGas(EnumFacing side, mekanism.api.gas.Gas type) {
        return storage.canDrawGas(side, type);
    }

    @Nonnull
    @Override
    @Optional.Method(modid = "mekanism")
    public mekanism.api.gas.GasTankInfo[] getTankInfo() {
        return storage.getTankInfo();
    }

    // ==================== GUI Style ====================

    @Nullable
    @Override
    public ResourceLocation getMachineControllerGuiStyle() {
        MachineDefinition definition = getDefinition();
        if (definition == null) {
            return null;
        }
        String factoryGuiStyle = definition.getFactoryGuiStyle();
        if (factoryGuiStyle != null && !factoryGuiStyle.trim().isEmpty()) {
            try {
                return new ResourceLocation(factoryGuiStyle.trim().toLowerCase(Locale.ROOT));
            } catch (Exception ex) {
                // fall through to default
            }
        }
        if (definition.getGuiStyle() == null || definition.getGuiStyle().trim().isEmpty()) {
            return null;
        }
        try {
            return new ResourceLocation(definition.getGuiStyle().trim().toLowerCase(Locale.ROOT));
        } catch (Exception ex) {
            return null;
        }
    }

    // ==================== Host Interface ====================

    @Override
    public IOInventory getInventory() {
        return this.inventory;
    }

    @Override
    public void setInventory(IOInventory inv) {
        this.inventory = inv;
    }

    @Override
    public Map<Long, Map<TileEntity, ProcessingComponent<?>>> getFoundComponents() {
        return this.foundComponents;
    }

    @Override
    public int getTicksExisted() {
        return this.ticksExisted;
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
        return getActiveRecipeList().length;
    }

    @Override
    public int getRuntimeThreadCapacity() {
        return getMaxThreads();
    }

    @Override
    public void markDirty() {
        super.markDirty();
    }

    @Override
    public void clearTransientComponentCache() {
        storage.clearTransientComponentCache();
    }

    @Override
    public NBTTagCompound getCustomDataTag() {
        return this.customData;
    }

    @Override
    public void setCustomDataTag(NBTTagCompound tag) {
        this.customData = tag;
    }

    @Override
    public void invalidate() {
        storage.clearTransientComponentCache();
        super.invalidate();
    }

    @Override
    public void onChunkUnload() {
        storage.clearTransientComponentCache();
        super.onChunkUnload();
    }

    @Override
    public RecipeThread[] getRecipeThreadList() {
        return super.getRecipeThreadList();
    }
}
