package com.fushu.mmceoneblock.common.tile;

import com.fushu.mmceoneblock.MMCEOneBlock;
import com.fushu.mmceoneblock.common.config.MachineComponentDefinition;
import com.fushu.mmceoneblock.common.config.MachineDefinition;
import com.fushu.mmceoneblock.common.registry.MachineRegistry;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import github.kasuminova.mmce.common.util.IExtendedGasHandler;
import github.kasuminova.mmce.common.util.MultiGasTank;
import hellfirepvp.modularmachinery.common.crafting.ComponentType;
import hellfirepvp.modularmachinery.common.crafting.helper.ProcessingComponent;
import hellfirepvp.modularmachinery.common.crafting.helper.RecipeCraftingContext;
import hellfirepvp.modularmachinery.common.lib.ComponentTypesMM;
import hellfirepvp.modularmachinery.common.machine.IOType;
import hellfirepvp.modularmachinery.common.machine.MachineComponent;
import hellfirepvp.modularmachinery.common.machine.RecipeThread;
import hellfirepvp.modularmachinery.common.tiles.base.MachineComponentTile;
import hellfirepvp.modularmachinery.common.tiles.base.TileEntitySynchronized;
import hellfirepvp.modularmachinery.common.util.IEnergyHandlerAsync;
import hellfirepvp.modularmachinery.common.util.IOInventory;
import mekanism.api.gas.Gas;
import mekanism.api.gas.GasStack;
import mekanism.api.gas.GasTankInfo;
import mekanism.api.gas.IGasHandler;
import mekanism.api.gas.ITubeConnection;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.Optional;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.items.IItemHandlerModifiable;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

@Optional.InterfaceList({
    @Optional.Interface(modid = "mekanism", iface = "mekanism.api.gas.IGasHandler"),
    @Optional.Interface(modid = "mekanism", iface = "mekanism.api.gas.ITubeConnection")
})
public final class MachineComponentStorage implements IGasHandler, ITubeConnection {

    public interface Host extends MachineComponentTile {
        MachineDefinition getDefinition();
        String getDefinitionId();
        void setDefinitionId(String id);
        long getUniqueGroupID();
        long getMachineComponentGroupId();
        void markNoUpdateSync();
        void markStorageDirty();
        void markStorageForUpdate();
        NBTTagCompound getCustomDataTag();
        void setCustomDataTag(NBTTagCompound tag);
        IOInventory getInventory();
        void setInventory(IOInventory inv);
        Map<Long, Map<TileEntity, ProcessingComponent<?>>> getFoundComponents();
        RecipeThread[] getRecipeThreadList();
        void clearTransientComponentCache();
        int getTicksExisted();
        boolean isStructureFormed();
        boolean isWorking();
        int getActiveRuntimeThreadCount();
        int getRuntimeThreadCapacity();
    }

    private static final AtomicLong GROUP_IDS = new AtomicLong(1L);
    public static final int BLUEPRINT = 0;

    private final Host host;
    private final long componentGroupId = GROUP_IDS.getAndIncrement();
    private final SyncingFluidTank fluidTank;
    private final MultiGasTank gasTank = new MultiGasTank(1000, 1);
    private final InternalEnergyHandler energyHandler = new InternalEnergyHandler(1000L);

    private String definitionId = "";
    private String inventorySignature = "";
    private String componentSignature = "";
    private String runtimeComponentLogSignature = "";
    private List<MachineComponent<?>> cachedComponents = Collections.emptyList();
    private ResourceLocation lastMissingMachine = null;
    private long lastRuntimeStateFingerprint = Long.MIN_VALUE;

    public MachineComponentStorage(Host host) {
        this.host = host;
        this.fluidTank = new SyncingFluidTank(1000, this);
        this.gasTank.setOnSlotChanged(slot -> onGasTankContentsChanged());
    }

    // ==================== Definition Access ====================

    public void setDefinitionId(@Nullable String id) {
        String normalized = normalizePath(id);
        if (!normalized.equals(this.definitionId)) {
            this.definitionId = normalized;
            this.inventorySignature = "";
            this.componentSignature = "";
            this.runtimeComponentLogSignature = "";
            this.cachedComponents = Collections.emptyList();
            this.lastRuntimeStateFingerprint = Long.MIN_VALUE;
        }
    }

    public String getDefinitionId() {
        return this.definitionId;
    }

    public long getGroupId() {
        return this.componentGroupId;
    }

    public void clearTransientComponentCache() {
        this.componentSignature = "";
        this.cachedComponents = Collections.emptyList();
    }

    // ==================== Component Building ====================

    @Nonnull
    public Collection<MachineComponent<?>> provideMachineComponents() {
        MachineDefinition definition = host.getDefinition();
        if (definition == null) {
            return Collections.emptyList();
        }
        syncDefinition(definition);
        return this.cachedComponents;
    }

    public int getItemInputSlotCount() {
        MachineDefinition definition = host.getDefinition();
        return definition == null ? 0 : collectItemSlots(definition).inputSlots.length;
    }

    public boolean isItemInputInventorySlot(int slot) {
        MachineDefinition definition = host.getDefinition();
        return definition != null && containsSlot(collectItemSlots(definition).inputSlots, slot);
    }

    public void syncDefinition(MachineDefinition definition) {
        String signature = buildInventorySignature(definition);
        if (!signature.equals(this.inventorySignature)) {
            rebuildInventory(definition, signature);
        }
        int fluidCapacity = clampInt(findCapacity(definition, "fluid", 1000L));
        int gasCapacity = clampInt(findCapacity(definition, "gas", 1000L));
        long energyCapacity = Math.max(1L, findCapacity(definition, "energy", 1000L));
        this.fluidTank.setCapacity(fluidCapacity);
        this.gasTank.setCapacity(gasCapacity);
        this.energyHandler.setCapacity(energyCapacity);
        updateOneBlockCustomData(false);
        String componentSignature = buildComponentSignature(definition, signature, fluidCapacity, gasCapacity, energyCapacity);
        if (!componentSignature.equals(this.componentSignature)) {
            this.cachedComponents = buildComponents(definition);
            this.componentSignature = componentSignature;
        }
    }

    private void rebuildInventory(MachineDefinition definition, String signature) {
        InventorySlots slots = collectItemSlots(definition);
        IOInventory next = new IOInventory((TileEntitySynchronized) host, slots.inputSlots, slots.outputSlots);
        next.setMiscSlots(BLUEPRINT);
        next.setStackLimit(1, BLUEPRINT);
        IOInventory current = host.getInventory();
        int copySlots = Math.min(current == null ? 0 : current.getSlots(), next.getSlots());
        if (current != null) {
            for (int i = 0; i < copySlots; i++) {
                ItemStack stack = current.getStackInSlot(i);
                if (!stack.isEmpty()) {
                    next.setStackInSlot(i, stack);
                }
            }
        }
        next.setListener(slot -> host.markNoUpdateSync());
        host.setInventory(next);
        this.inventorySignature = signature;
    }

    private List<MachineComponent<?>> buildComponents(MachineDefinition definition) {
        List<MachineComponent<?>> components = new ArrayList<MachineComponent<?>>();
        long baseGroupId = host.getUniqueGroupID();
        int index = 0;
        for (MachineComponentDefinition component : definition.getComponents()) {
            if (component == null || !component.isEnabled()) {
                continue;
            }
            String kind = componentKind(component);
            IOType ioType = componentIo(component);
            long groupId = baseGroupId + index++;
            if ("item".equals(kind)) {
                components.add(new ItemMachineComponent(ioType, groupId));
            } else if ("fluid".equals(kind)) {
                components.add(new FluidMachineComponent(ioType, groupId));
            } else if ("gas".equals(kind)) {
                components.add(new GasMachineComponent(ioType, groupId));
            } else if ("energy".equals(kind)) {
                components.add(new EnergyMachineComponent(ioType, groupId));
            }
        }
        return components.isEmpty()
            ? Collections.<MachineComponent<?>>emptyList()
            : Collections.unmodifiableList(components);
    }

    // ==================== Runtime Components ====================

    public void ensureRuntimeComponentsReady() {
        MachineDefinition definition = host.getDefinition();
        Map<Long, Map<TileEntity, ProcessingComponent<?>>> foundComponents = host.getFoundComponents();
        if (definition == null || foundComponents == null) {
            return;
        }
        int added = addRuntimeComponentsTo(foundComponents);
        if (added <= 0) {
            return;
        }
        String logSignature = host.getDefinitionId() + "|" + this.componentSignature + "|" + host.getMachineComponentGroupId();
        if (!logSignature.equals(this.runtimeComponentLogSignature)) {
            MMCEOneBlock.log.info("One-block machine '{}' attached {} runtime component(s) to MMCE recipe group {}.",
                host.getDefinitionId(), Integer.valueOf(added), Long.valueOf(host.getMachineComponentGroupId()));
            this.runtimeComponentLogSignature = logSignature;
        }
        syncRecipeContexts();
    }

    int addRuntimeComponentsTo(Map<Long, Map<TileEntity, ProcessingComponent<?>>> target) {
        Collection<MachineComponent<?>> components = provideMachineComponents();
        if (components.isEmpty() || targetContainsRuntimeComponents(target, components)) {
            return 0;
        }
        removeRuntimeComponents(target);

        long groupId = host.getMachineComponentGroupId();
        if (groupId < 0L) {
            groupId = 0L;
        }
        Map<TileEntity, ProcessingComponent<?>> group = target.get(Long.valueOf(groupId));
        if (group == null) {
            group = new ConcurrentHashMap<TileEntity, ProcessingComponent<?>>();
            target.put(Long.valueOf(groupId), group);
        }

        int added = 0;
        int keyIndex = group.size();
        for (MachineComponent<?> component : components) {
            group.put(
                new VirtualComponentTile(host, keyIndex++),
                new ProcessingComponent(component, component.getContainerProvider(), null)
            );
            added++;
        }
        return added;
    }

    private void removeRuntimeComponents(Map<Long, Map<TileEntity, ProcessingComponent<?>>> target) {
        for (Map<TileEntity, ProcessingComponent<?>> group : target.values()) {
            group.keySet().removeIf(tile -> tile instanceof VirtualComponentTile
                && ((VirtualComponentTile) tile).isDelegate(host));
        }
        target.entrySet().removeIf(entry -> entry.getValue().isEmpty());
    }

    private static boolean targetContainsRuntimeComponents(Map<Long, Map<TileEntity, ProcessingComponent<?>>> target,
                                                            Collection<MachineComponent<?>> components) {
        Set<MachineComponent<?>> missing = new HashSet<MachineComponent<?>>(components);
        for (Map<TileEntity, ProcessingComponent<?>> group : target.values()) {
            for (ProcessingComponent<?> processingComponent : group.values()) {
                missing.remove(processingComponent.component());
            }
        }
        return missing.isEmpty();
    }

    private void syncRecipeContexts() {
        for (RecipeThread thread : host.getRecipeThreadList()) {
            if (thread != null && thread.getContext() != null) {
                thread.getContext().updateComponents(host.getFoundComponents());
            }
        }
    }

    // ==================== NBT Payload ====================

    public void readOneBlockPayload(NBTTagCompound compound) {
        setDefinitionId(compound.getString("definitionId"));
        MachineDefinition definition = host.getDefinition();
        if (definition != null) {
            syncDefinition(definition);
        }
        if (compound.hasKey("oneBlockFluid")) {
            this.fluidTank.readFromNBT(compound.getCompoundTag("oneBlockFluid"));
        }
        if (compound.hasKey("oneBlockGas")) {
            this.gasTank.readFromNBT(compound, "oneBlockGas");
        }
        this.energyHandler.loadCurrentEnergy(compound.getLong("oneBlockEnergy"));
        updateOneBlockCustomData(false);
    }

    public void writeOneBlockPayload(NBTTagCompound compound) {
        updateOneBlockCustomData(false);
        compound.setString("definitionId", host.getDefinitionId());
        compound.setTag("oneBlockFluid", this.fluidTank.writeToNBT(new NBTTagCompound()));
        this.gasTank.writeToNBT(compound, "oneBlockGas");
        compound.setLong("oneBlockEnergy", this.energyHandler.getCurrentEnergy());
    }

    public void updateOneBlockCustomData(boolean notifyClient) {
        NBTTagCompound tag = host.getCustomDataTag();
        if (tag == null) host.setCustomDataTag((tag = new NBTTagCompound()));

        boolean hasFluid = hasEnabledComponentKind("fluid");
        int capacity = hasFluid ? Math.max(0, this.fluidTank.getCapacity()) : 0;
        FluidStack fluid = hasFluid ? this.fluidTank.getFluid() : null;
        int amount = fluid == null ? 0 : Math.max(0, fluid.amount);
        float ratio = capacity <= 0 ? 0.0F : Math.max(0.0F, Math.min(1.0F, amount / (float) capacity));

        tag.setInteger("oneblock.fluid.amount", amount);
        tag.setInteger("oneblock.fluid.capacity", capacity);
        tag.setFloat("oneblock.fluid.ratio", ratio);
        if (fluid == null || fluid.getFluid() == null) {
            tag.setString("oneblock.fluid.name", "");
            tag.setString("oneblock.fluid.localizedName", "");
        } else {
            tag.setString("oneblock.fluid.name", fluid.getFluid().getName());
            tag.setString("oneblock.fluid.localizedName", fluid.getLocalizedName());
        }

        boolean hasGas = hasEnabledComponentKind("gas");
        int gasCapacity = hasGas ? Math.max(0, this.gasTank.getCapacity()) : 0;
        GasStack gas = hasGas ? this.gasTank.getGasInSlot(0) : null;
        int gasAmount = gas == null ? 0 : Math.max(0, gas.amount);
        float gasRatio = gasCapacity <= 0 ? 0.0F : Math.max(0.0F, Math.min(1.0F, gasAmount / (float) gasCapacity));

        tag.setInteger("oneblock.gas.amount", gasAmount);
        tag.setInteger("oneblock.gas.capacity", gasCapacity);
        tag.setFloat("oneblock.gas.ratio", gasRatio);
        if (gas == null || gas.getGas() == null) {
            tag.setString("oneblock.gas.name", "");
            tag.setString("oneblock.gas.localizedName", "");
        } else {
            tag.setString("oneblock.gas.name", gas.getGas().getName());
            tag.setString("oneblock.gas.localizedName", gas.getGas().getLocalizedName());
        }

        boolean hasEnergy = hasEnabledComponentKind("energy");
        long energyAmount = hasEnergy ? this.energyHandler.getCurrentEnergy() : 0L;
        long energyCapacity = hasEnergy ? this.energyHandler.getMaxEnergy() : 0L;
        float energyRatio = energyCapacity <= 0L
            ? 0.0F
            : Math.max(0.0F, Math.min(1.0F, energyAmount / (float) energyCapacity));

        tag.setLong("oneblock.energy.amount", energyAmount);
        tag.setLong("oneblock.energy.capacity", energyCapacity);
        tag.setFloat("oneblock.energy.ratio", energyRatio);

        boolean formed = host.isStructureFormed();
        boolean working = host.isWorking();
        int activeThreads = Math.max(0, host.getActiveRuntimeThreadCount());
        int maxThreads = Math.max(0, host.getRuntimeThreadCapacity());

        tag.setBoolean("oneblock.state.formed", formed);
        tag.setBoolean("oneblock.state.working", working);
        tag.setInteger("oneblock.threads.active", activeThreads);
        tag.setInteger("oneblock.threads.max", maxThreads);

        long fingerprint = runtimeStateFingerprint(
            amount, capacity, fluid == null || fluid.getFluid() == null ? "" : fluid.getFluid().getName(),
            gasAmount, gasCapacity, gas == null || gas.getGas() == null ? "" : gas.getGas().getName(),
            energyAmount, energyCapacity, formed, working, activeThreads, maxThreads
        );
        boolean changed = fingerprint != this.lastRuntimeStateFingerprint;
        this.lastRuntimeStateFingerprint = fingerprint;
        if (notifyClient && changed) {
            host.markStorageForUpdate();
        }
    }

    void onFluidTankContentsChanged() {
        host.markStorageDirty();
        updateOneBlockCustomData(true);
    }

    private void onGasTankContentsChanged() {
        host.markStorageDirty();
        updateOneBlockCustomData(true);
    }

    private void onEnergyContentsChanged() {
        host.markStorageDirty();
        updateOneBlockCustomData(true);
    }

    // ==================== Capability Helpers ====================

    public boolean hasEnabledComponentKind(String kind) {
        MachineDefinition definition = host.getDefinition();
        if (definition == null) {
            return false;
        }
        for (MachineComponentDefinition component : definition.getComponents()) {
            if (component != null && component.isEnabled() && kind.equals(componentKind(component))) {
                return true;
            }
        }
        return false;
    }

    @Nullable
    public FluidTank getFluidTank() {
        return hasEnabledComponentKind("fluid") ? this.fluidTank : null;
    }

    @Nullable
    public IEnergyHandlerAsync getEnergyHandler() {
        return hasEnabledComponentKind("energy") ? this.energyHandler : null;
    }

    @Nullable
    public IOInventory getItemHandler() {
        return hasEnabledComponentKind("item") ? host.getInventory() : null;
    }

    // ==================== Gas Handlers ====================

    @Override
    @Optional.Method(modid = "mekanism")
    public boolean canTubeConnect(EnumFacing side) {
        return true;
    }

    @Override
    @Optional.Method(modid = "mekanism")
    public int receiveGas(EnumFacing side, GasStack stack, boolean doTransfer) {
        return this.gasTank.receiveGas(side, stack, doTransfer);
    }

    @Override
    @Optional.Method(modid = "mekanism")
    public GasStack drawGas(EnumFacing side, int amount, boolean doTransfer) {
        return this.gasTank.drawGas(side, amount, doTransfer);
    }

    @Override
    @Optional.Method(modid = "mekanism")
    public boolean canReceiveGas(EnumFacing side, Gas type) {
        return type != null && this.gasTank.canReceiveGas(side, type);
    }

    @Override
    @Optional.Method(modid = "mekanism")
    public boolean canDrawGas(EnumFacing side, Gas type) {
        return type != null && this.gasTank.canDrawGas(side, type);
    }

    @Nonnull
    @Override
    @Optional.Method(modid = "mekanism")
    public GasTankInfo[] getTankInfo() {
        return this.gasTank.getTankInfo();
    }

    // ==================== Slot Helpers ====================

    private InventorySlots collectItemSlots(MachineDefinition definition) {
        List<Integer> inputs = new ArrayList<Integer>();
        List<Integer> outputs = new ArrayList<Integer>();
        int nextSlot = 1;
        for (MachineComponentDefinition component : definition.getComponents()) {
            if (component == null || !component.isEnabled() || !"item".equals(componentKind(component))) {
                continue;
            }
            int count = Math.max(1, getInt(component.getRaw(), "slots", 1));
            IOType ioType = componentIo(component);
            for (int i = 0; i < count; i++) {
                if (ioType == IOType.OUTPUT) {
                    outputs.add(Integer.valueOf(nextSlot));
                } else {
                    inputs.add(Integer.valueOf(nextSlot));
                }
                nextSlot++;
            }
        }
        return new InventorySlots(toIntArray(inputs), toIntArray(outputs));
    }

    private String buildInventorySignature(MachineDefinition definition) {
        InventorySlots slots = collectItemSlots(definition);
        return Arrays.toString(slots.inputSlots) + "|" + Arrays.toString(slots.outputSlots);
    }

    private String buildComponentSignature(MachineDefinition definition,
                                            String inventorySignature,
                                            int fluidCapacity,
                                            int gasCapacity,
                                            long energyCapacity) {
        StringBuilder builder = new StringBuilder();
        builder.append(definition.getId())
            .append('|').append(inventorySignature)
            .append('|').append(fluidCapacity)
            .append('|').append(gasCapacity)
            .append('|').append(energyCapacity);
        for (MachineComponentDefinition component : definition.getComponents()) {
            if (component == null || !component.isEnabled()) {
                continue;
            }
            builder.append('|')
                .append(component.getType())
                .append(':')
                .append(componentIo(component));
        }
        return builder.toString();
    }

    private long findCapacity(MachineDefinition definition, String kind, long fallback) {
        long value = fallback;
        for (MachineComponentDefinition component : definition.getComponents()) {
            if (component == null || !component.isEnabled() || !kind.equals(componentKind(component))) {
                continue;
            }
            value = Math.max(value, getLong(component.getRaw(), "capacity", fallback));
        }
        return value;
    }

    // ==================== Kind / IO Helpers ====================

    static String componentKind(MachineComponentDefinition component) {
        String type = normalize(component.getType());
        if (type.endsWith("_input")) {
            type = type.substring(0, type.length() - "_input".length());
        } else if (type.endsWith("_output")) {
            type = type.substring(0, type.length() - "_output".length());
        }
        if ("power".equals(type) || "rf".equals(type) || "fe".equals(type)) {
            return "energy";
        }
        return type;
    }

    static IOType componentIo(MachineComponentDefinition component) {
        String type = normalize(component.getType());
        if (type.endsWith("_output")) {
            return IOType.OUTPUT;
        }
        if (type.endsWith("_input")) {
            return IOType.INPUT;
        }
        String io = normalize(getString(component.getRaw(), "io", "input"));
        return "output".equals(io) || "out".equals(io) ? IOType.OUTPUT : IOType.INPUT;
    }

    // ==================== Static Helpers ====================

    private static int[] toIntArray(List<Integer> values) {
        int[] out = new int[values.size()];
        for (int i = 0; i < values.size(); i++) {
            out[i] = values.get(i).intValue();
        }
        return out;
    }

    private static boolean containsSlot(int[] slots, int slot) {
        if (slots == null) {
            return false;
        }
        for (int candidate : slots) {
            if (candidate == slot) {
                return true;
            }
        }
        return false;
    }

    static int getInt(@Nullable JsonObject object, String key, int fallback) {
        long value = getLong(object, key, fallback);
        if (value > Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        if (value < Integer.MIN_VALUE) {
            return Integer.MIN_VALUE;
        }
        return (int) value;
    }

    static long getLong(@Nullable JsonObject object, String key, long fallback) {
        if (object == null || key == null || !object.has(key) || object.get(key).isJsonNull()) {
            return fallback;
        }
        JsonElement element = object.get(key);
        return element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()
            ? element.getAsLong()
            : fallback;
    }

    static String getString(@Nullable JsonObject object, String key, String fallback) {
        if (object == null || key == null || !object.has(key) || object.get(key).isJsonNull()) {
            return fallback;
        }
        JsonElement element = object.get(key);
        return element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()
            ? element.getAsString()
            : fallback;
    }

    static int clampInt(long value) {
        return (int) Math.max(1L, Math.min(Integer.MAX_VALUE, value));
    }

    static String normalize(@Nullable String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    static String normalizePath(@Nullable String value) {
        return normalize(value).replace('\\', '/');
    }

    private static long runtimeStateFingerprint(int fluidAmount,
                                                int fluidCapacity,
                                                String fluidName,
                                                int gasAmount,
                                                int gasCapacity,
                                                String gasName,
                                                long energyAmount,
                                                long energyCapacity,
                                                boolean formed,
                                                boolean working,
                                                int activeThreads,
                                                int maxThreads) {
        long result = 17L;
        result = 31L * result + fluidAmount;
        result = 31L * result + fluidCapacity;
        result = 31L * result + (fluidName == null ? 0 : fluidName.hashCode());
        result = 31L * result + gasAmount;
        result = 31L * result + gasCapacity;
        result = 31L * result + (gasName == null ? 0 : gasName.hashCode());
        result = 31L * result + energyAmount;
        result = 31L * result + energyCapacity;
        result = 31L * result + (formed ? 1 : 0);
        result = 31L * result + (working ? 1 : 0);
        result = 31L * result + activeThreads;
        result = 31L * result + maxThreads;
        return result;
    }

    // ==================== Inner Component Classes ====================

    private final class ItemMachineComponent extends MachineComponent.ItemBus {
        private final long groupId;

        private ItemMachineComponent(IOType ioType, long groupId) {
            super(ioType);
            this.groupId = groupId;
        }

        @Override
        public IItemHandlerModifiable getContainerProvider() {
            MachineDefinition definition = host.getDefinition();
            InventorySlots slots = definition == null ? new InventorySlots(new int[0], new int[0]) : collectItemSlots(definition);
            return new SlotFilteredItemHandler(host.getInventory(), this.ioType == IOType.OUTPUT ? slots.outputSlots : slots.inputSlots);
        }

        @Override
        public long getGroupID() {
            return this.groupId;
        }
    }

    private final class FluidMachineComponent extends MachineComponent.FluidHatch {
        private final long groupId;

        private FluidMachineComponent(IOType ioType, long groupId) {
            super(ioType);
            this.groupId = groupId;
        }

        @Override
        public FluidTank getContainerProvider() {
            return fluidTank;
        }

        @Override
        public long getGroupID() {
            return this.groupId;
        }
    }

    private final class GasMachineComponent extends MachineComponent<IExtendedGasHandler> {
        private final long groupId;

        private GasMachineComponent(IOType ioType, long groupId) {
            super(ioType);
            this.groupId = groupId;
        }

        @Override
        public ComponentType getComponentType() {
            return ComponentTypesMM.COMPONENT_GAS;
        }

        @Override
        public IExtendedGasHandler getContainerProvider() {
            return gasTank;
        }

        @Override
        public long getGroupID() {
            return this.groupId;
        }
    }

    private final class EnergyMachineComponent extends MachineComponent.EnergyHatch {
        private final long groupId;

        private EnergyMachineComponent(IOType ioType, long groupId) {
            super(ioType);
            this.groupId = groupId;
        }

        @Override
        public IEnergyHandlerAsync getContainerProvider() {
            return energyHandler;
        }

        @Override
        public long getGroupID() {
            return this.groupId;
        }
    }

    // ==================== Internal Energy Handler ====================

    private final class InternalEnergyHandler implements IEnergyHandlerAsync, IEnergyStorage {
        private long energy;
        private long capacity;

        private InternalEnergyHandler(long capacity) {
            this.capacity = Math.max(1L, capacity);
        }

        private void setCapacity(long capacity) {
            this.capacity = Math.max(1L, capacity);
            if (this.energy > this.capacity) {
                this.energy = this.capacity;
            }
        }

        private synchronized void loadCurrentEnergy(long energy) {
            this.energy = Math.max(0L, Math.min(this.capacity, energy));
        }

        @Override
        public synchronized long getCurrentEnergy() {
            return this.energy;
        }

        @Override
        public synchronized void setCurrentEnergy(long energy) {
            long updated = Math.max(0L, Math.min(this.capacity, energy));
            if (this.energy != updated) {
                this.energy = updated;
                onEnergyContentsChanged();
            }
        }

        @Override
        public synchronized long getMaxEnergy() {
            return this.capacity;
        }

        @Override
        public synchronized boolean extractEnergy(long energy) {
            if (energy < 0L || this.energy < energy) {
                return false;
            }
            this.energy -= energy;
            onEnergyContentsChanged();
            return true;
        }

        @Override
        public synchronized boolean receiveEnergy(long energy) {
            if (energy < 0L || this.capacity - this.energy < energy) {
                return false;
            }
            this.energy += energy;
            onEnergyContentsChanged();
            return true;
        }

        @Override
        public synchronized int receiveEnergy(int maxReceive, boolean simulate) {
            int accepted = (int) Math.min(Math.max(0, maxReceive), Math.min(Integer.MAX_VALUE, this.capacity - this.energy));
            if (!simulate && accepted > 0) {
                this.energy += accepted;
                onEnergyContentsChanged();
            }
            return accepted;
        }

        @Override
        public synchronized int extractEnergy(int maxExtract, boolean simulate) {
            int extracted = (int) Math.min(Math.max(0, maxExtract), Math.min(Integer.MAX_VALUE, this.energy));
            if (!simulate && extracted > 0) {
                this.energy -= extracted;
                onEnergyContentsChanged();
            }
            return extracted;
        }

        @Override
        public synchronized int getEnergyStored() {
            return (int) Math.min(Integer.MAX_VALUE, this.energy);
        }

        @Override
        public synchronized int getMaxEnergyStored() {
            return (int) Math.min(Integer.MAX_VALUE, this.capacity);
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

    // ==================== Slot Filter ====================

    private static final class SlotFilteredItemHandler implements IItemHandlerModifiable {
        private final IItemHandlerModifiable backing;
        private final int[] slots;

        private SlotFilteredItemHandler(IItemHandlerModifiable backing, int[] slots) {
            this.backing = backing;
            this.slots = slots == null ? new int[0] : Arrays.copyOf(slots, slots.length);
        }

        @Override
        public void setStackInSlot(int slot, @Nonnull ItemStack stack) {
            int actual = map(slot);
            if (actual >= 0) {
                this.backing.setStackInSlot(actual, stack);
            }
        }

        @Override
        public int getSlots() {
            return this.slots.length;
        }

        @Nonnull
        @Override
        public ItemStack getStackInSlot(int slot) {
            int actual = map(slot);
            return actual < 0 ? ItemStack.EMPTY : this.backing.getStackInSlot(actual);
        }

        @Nonnull
        @Override
        public ItemStack insertItem(int slot, @Nonnull ItemStack stack, boolean simulate) {
            int actual = map(slot);
            return actual < 0 ? stack : this.backing.insertItem(actual, stack, simulate);
        }

        @Nonnull
        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            int actual = map(slot);
            return actual < 0 ? ItemStack.EMPTY : this.backing.extractItem(actual, amount, simulate);
        }

        @Override
        public int getSlotLimit(int slot) {
            int actual = map(slot);
            return actual < 0 ? 0 : this.backing.getSlotLimit(actual);
        }

        private int map(int slot) {
            return slot < 0 || slot >= this.slots.length ? -1 : this.slots[slot];
        }
    }

    // ==================== Value Objects ====================

    private static final class InventorySlots {
        private final int[] inputSlots;
        private final int[] outputSlots;

        private InventorySlots(int[] inputSlots, int[] outputSlots) {
            this.inputSlots = inputSlots;
            this.outputSlots = outputSlots;
        }
    }

    static final class VirtualComponentTile extends TileEntity {
        private final Object delegate;
        private final int index;

        VirtualComponentTile(Object delegate, int index) {
            this.delegate = delegate;
            this.index = index;
            if (delegate instanceof TileEntity) {
                TileEntity te = (TileEntity) delegate;
                this.setWorld(te.getWorld());
                this.setPos(te.getPos());
            }
        }

        boolean isDelegate(Object delegate) {
            return this.delegate == delegate;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) {
                return true;
            }
            if (!(obj instanceof VirtualComponentTile)) {
                return false;
            }
            VirtualComponentTile other = (VirtualComponentTile) obj;
            return this.index == other.index && this.delegate == other.delegate;
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(delegate) * 31 + this.index;
        }
    }
}
