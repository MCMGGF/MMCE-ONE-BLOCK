package com.fushu.mmceoneblock.common.tile;

import com.fushu.mmceoneblock.common.config.MachineComponentDefinition;
import com.fushu.mmceoneblock.common.config.MachineDefinition;
import hellfirepvp.modularmachinery.common.machine.IOType;
import hellfirepvp.modularmachinery.common.tiles.base.TileEntitySynchronized;
import hellfirepvp.modularmachinery.common.util.IOInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Owns the live storage for every configured component of one one-block controller.
 *
 * <p>Responsibilities are limited to orchestration: planning inventory slots, creating one
 * {@link ComponentRuntime} per declared component id, and moving data between those runtimes
 * and NBT. The per-kind storage behaviour lives in the individual runtime classes.</p>
 *
 * <p>Every mutable field is guarded by this object's monitor, which is also handed to runtimes
 * through {@link OneBlockComponentContext#stateLock()} so energy accounting and NBT reads
 * cannot interleave.</p>
 */
final class OneBlockResourceState implements OneBlockComponentContext {
    private static final AtomicLong GROUP_IDS = new AtomicLong(1L);

    private final MachineComponentStorage.Host host;
    /** Group ids are cached per component id so a rebuild keeps MMCE component identity stable. */
    private final Map<String, Long> componentGroupIds = new HashMap<String, Long>();
    private final LinkedHashMap<String, ComponentRuntime> runtimes =
        new LinkedHashMap<String, ComponentRuntime>();
    /** Data whose component id no longer exists, or whose type changed; retained, never applied. */
    private NBTTagCompound unclaimedComponentData = new NBTTagCompound();
    @Nullable
    private volatile Runnable changeListener;

    OneBlockResourceState(MachineComponentStorage.Host host) {
        this.host = host;
    }

    synchronized void setChangeListener(@Nullable Runnable listener) {
        this.changeListener = listener;
    }

    @Override
    public Object stateLock() {
        return this;
    }

    @Override
    @Nullable
    public IOInventory getInventory() {
        return host.getInventory();
    }

    @Override
    public void notifyContentsChanged() {
        Runnable listener = changeListener;
        if (listener != null) {
            listener.run();
        } else {
            host.markStorageDirty();
        }
    }

    /**
     * Rebuilds all runtimes for {@code definition}, carrying contents across by component id.
     *
     * @param positionalFallback when true, item stacks are also copied slot-for-slot from the
     *     previous inventory. Used when no id-keyed payload exists to restore from.
     */
    synchronized void rebuild(MachineDefinition definition, boolean positionalFallback) {
        NBTTagCompound carried = mergeCompounds(unclaimedComponentData, writeCurrentComponentData());
        IOInventory previousInventory = host.getInventory();
        ItemStack previousBlueprint = previousInventory == null
            ? ItemStack.EMPTY
            : previousInventory.getStackInSlot(MachineComponentStorage.BLUEPRINT).copy();

        runtimes.clear();
        InventoryPlan inventoryPlan = buildInventoryPlan(definition);
        rebuildInventory(inventoryPlan, previousInventory, previousBlueprint, positionalFallback);
        buildRuntimes(definition, inventoryPlan);
        unclaimedComponentData = new NBTTagCompound();
        loadComponentData(carried, true);
    }

    synchronized void readPayload(NBTTagCompound compound) {
        unclaimedComponentData = compound.hasKey(MachineComponentStorage.UNCLAIMED_COMPONENTS_NBT_KEY)
            ? (NBTTagCompound) compound.getCompoundTag(MachineComponentStorage.UNCLAIMED_COMPONENTS_NBT_KEY).copy()
            : new NBTTagCompound();
        // Unclaimed data is replayed first: a component that came back can reclaim its contents.
        loadComponentData(unclaimedComponentData, false);
        NBTTagCompound current = compound.hasKey(MachineComponentStorage.COMPONENTS_NBT_KEY)
            ? compound.getCompoundTag(MachineComponentStorage.COMPONENTS_NBT_KEY)
            : new NBTTagCompound();
        loadComponentData(current, true);
    }

    synchronized void writePayload(NBTTagCompound compound) {
        compound.setTag(MachineComponentStorage.COMPONENTS_NBT_KEY, writeCurrentComponentData());
        if (unclaimedComponentData.isEmpty()) {
            compound.removeTag(MachineComponentStorage.UNCLAIMED_COMPONENTS_NBT_KEY);
        } else {
            compound.setTag(
                MachineComponentStorage.UNCLAIMED_COMPONENTS_NBT_KEY,
                unclaimedComponentData.copy()
            );
        }
    }

    synchronized boolean isEmpty() {
        return runtimes.isEmpty();
    }

    synchronized List<ComponentRuntime> runtimes() {
        return new ArrayList<ComponentRuntime>(runtimes.values());
    }

    synchronized int getItemInputSlotCount() {
        return collectItemSlots(IOType.INPUT).length;
    }

    synchronized boolean isItemInputInventorySlot(int slot) {
        return containsSlot(collectItemSlots(IOType.INPUT), slot);
    }

    synchronized int[] getItemInputSlots() {
        return collectItemSlots(IOType.INPUT);
    }

    synchronized int[] getItemOutputSlots() {
        return collectItemSlots(IOType.OUTPUT);
    }

    synchronized List<ItemRuntime> itemRuntimes() {
        return runtimesOfType(ItemRuntime.class);
    }

    synchronized List<FluidRuntime> fluidRuntimes() {
        return runtimesOfType(FluidRuntime.class);
    }

    synchronized List<GasRuntime> gasRuntimes() {
        return runtimesOfType(GasRuntime.class);
    }

    synchronized List<EnergyRuntime> energyRuntimes() {
        return runtimesOfType(EnergyRuntime.class);
    }

    synchronized List<ComponentSnapshot> snapshots() {
        List<ComponentSnapshot> out = new ArrayList<ComponentSnapshot>(runtimes.size());
        for (ComponentRuntime runtime : runtimes.values()) {
            out.add(runtime.snapshot());
        }
        return out;
    }

    private synchronized <T extends ComponentRuntime> List<T> runtimesOfType(Class<T> type) {
        List<T> out = new ArrayList<T>();
        for (ComponentRuntime runtime : runtimes.values()) {
            if (type.isInstance(runtime)) {
                out.add(type.cast(runtime));
            }
        }
        return out;
    }

    /** Assigns inventory slot indexes to item components; slot 0 is reserved for the blueprint. */
    private InventoryPlan buildInventoryPlan(MachineDefinition definition) {
        LinkedHashMap<String, int[]> slotsById = new LinkedHashMap<String, int[]>();
        int nextSlot = 1;
        for (MachineComponentDefinition component : definition.getComponents()) {
            if (!isEnabledKind(component, "item")) {
                continue;
            }
            int count = component.getSlots() == null
                ? Math.max(1, getInt(component.getRaw(), "slots", 1))
                : Math.max(1, component.getSlots().intValue());
            int[] slots = new int[count];
            for (int i = 0; i < count; i++) {
                slots[i] = nextSlot++;
            }
            slotsById.put(component.getId(), slots);
        }
        return new InventoryPlan(slotsById);
    }

    private void rebuildInventory(InventoryPlan plan,
                                  @Nullable IOInventory previous,
                                  ItemStack blueprint,
                                  boolean positionalFallback) {
        int[] inputs = collectPlannedSlots(plan, IOType.INPUT);
        int[] outputs = collectPlannedSlots(plan, IOType.OUTPUT);
        IOInventory next = new IOInventory((TileEntitySynchronized) host, inputs, outputs);
        next.setMiscSlots(MachineComponentStorage.BLUEPRINT);
        next.setStackLimit(1, MachineComponentStorage.BLUEPRINT);
        if (blueprint != null && !blueprint.isEmpty()) {
            next.setStackInSlot(MachineComponentStorage.BLUEPRINT, blueprint);
        }
        if (positionalFallback && previous != null) {
            int copySlots = Math.min(previous.getSlots(), next.getSlots());
            for (int i = 1; i < copySlots; i++) {
                ItemStack stack = previous.getStackInSlot(i);
                if (!stack.isEmpty()) {
                    next.setStackInSlot(i, stack.copy());
                }
            }
        }
        next.setListener(slot -> host.markNoUpdateSync());
        host.setInventory(next);
    }

    private int[] collectPlannedSlots(InventoryPlan plan, IOType wanted) {
        List<Integer> out = new ArrayList<Integer>();
        MachineDefinition definition = host.getDefinition();
        if (definition == null) {
            return new int[0];
        }
        for (MachineComponentDefinition component : definition.getComponents()) {
            if (!isEnabledKind(component, "item") || componentIo(component) != wanted) {
                continue;
            }
            int[] slots = plan.slotsById.get(component.getId());
            if (slots != null) {
                for (int slot : slots) {
                    out.add(Integer.valueOf(slot));
                }
            }
        }
        return toIntArray(out);
    }

    private void buildRuntimes(MachineDefinition definition, InventoryPlan plan) {
        for (MachineComponentDefinition component : definition.getComponents()) {
            if (component == null || !component.isEnabled()) {
                continue;
            }
            String id = component.getId();
            String kind = componentKind(component);
            long groupId = groupIdFor(id);
            if ("item".equals(kind)) {
                runtimes.put(id, new ItemRuntime(this, component, groupId, plan.slotsById.get(id)));
            } else if ("fluid".equals(kind)) {
                runtimes.put(id, new FluidRuntime(this, component, groupId));
            } else if ("gas".equals(kind)) {
                runtimes.put(id, new GasRuntime(this, component, groupId));
            } else if ("energy".equals(kind)) {
                runtimes.put(id, new EnergyRuntime(this, component, groupId));
            }
        }
    }

    private long groupIdFor(String id) {
        Long existing = componentGroupIds.get(id);
        if (existing != null) {
            return existing.longValue();
        }
        long allocated = GROUP_IDS.getAndIncrement();
        componentGroupIds.put(id, Long.valueOf(allocated));
        return allocated;
    }

    private NBTTagCompound writeCurrentComponentData() {
        NBTTagCompound root = new NBTTagCompound();
        for (ComponentRuntime runtime : runtimes.values()) {
            root.setTag(runtime.id, runtime.writeToTag());
        }
        return root;
    }

    /**
     * Applies stored component data to matching runtimes.
     *
     * @param preserveUnclaimed when true, entries with no matching runtime (or a changed type)
     *     are parked in the unclaimed payload instead of being discarded.
     */
    private void loadComponentData(NBTTagCompound root, boolean preserveUnclaimed) {
        if (root == null || root.isEmpty()) {
            return;
        }
        for (String id : new ArrayList<String>(root.getKeySet())) {
            NBTTagCompound tag = root.getCompoundTag(id);
            ComponentRuntime runtime = runtimes.get(id);
            String storedType = normalize(tag.getString("type"));
            if (runtime == null || !runtime.kind.equals(storedType)) {
                if (preserveUnclaimed) {
                    unclaimedComponentData.setTag(id, tag.copy());
                }
                continue;
            }
            NBTTagCompound leftovers = runtime.readFromTag(tag);
            unclaimedComponentData.removeTag(id);
            if (leftovers != null && !leftovers.isEmpty()) {
                unclaimedComponentData.setTag(id, leftovers);
            }
        }
    }

    private int[] collectItemSlots(IOType wanted) {
        List<Integer> out = new ArrayList<Integer>();
        for (ItemRuntime runtime : itemRuntimes()) {
            if (runtime.ioType == wanted) {
                for (int slot : runtime.slots) {
                    out.add(Integer.valueOf(slot));
                }
            }
        }
        return toIntArray(out);
    }

    static boolean isEnabledKind(@Nullable MachineComponentDefinition component, String kind) {
        return component != null && component.isEnabled() && kind.equals(componentKind(component));
    }

    /** Resolves the storage kind, falling back to the {@code _input}/{@code _output} type suffix. */
    static String componentKind(MachineComponentDefinition component) {
        String configured = normalize(component.getKind());
        if (!configured.isEmpty()) {
            return configured;
        }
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
        String configured = normalize(component.getIo());
        if (!configured.isEmpty()) {
            return "output".equals(configured) || "out".equals(configured)
                ? IOType.OUTPUT
                : IOType.INPUT;
        }
        return normalize(component.getType()).endsWith("_output") ? IOType.OUTPUT : IOType.INPUT;
    }

    static int getInt(@Nullable com.google.gson.JsonObject object, String key, int fallback) {
        long value = getLong(object, key, fallback);
        return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, value));
    }

    static long getLong(@Nullable com.google.gson.JsonObject object, String key, long fallback) {
        if (object == null || key == null || !object.has(key) || object.get(key).isJsonNull()) {
            return fallback;
        }
        com.google.gson.JsonElement element = object.get(key);
        return element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()
            ? element.getAsLong()
            : fallback;
    }

    static String normalize(@Nullable String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    static String normalizePath(@Nullable String value) {
        return normalize(value).replace('\\', '/');
    }

    private static int[] toIntArray(List<Integer> values) {
        int[] out = new int[values.size()];
        for (int i = 0; i < values.size(); i++) {
            out[i] = values.get(i).intValue();
        }
        return out;
    }

    private static boolean containsSlot(int[] slots, int slot) {
        for (int candidate : slots) {
            if (candidate == slot) {
                return true;
            }
        }
        return false;
    }

    private static NBTTagCompound mergeCompounds(NBTTagCompound first, NBTTagCompound second) {
        NBTTagCompound merged = first == null
            ? new NBTTagCompound()
            : (NBTTagCompound) first.copy();
        if (second != null) {
            for (String key : second.getKeySet()) {
                merged.setTag(key, second.getTag(key).copy());
            }
        }
        return merged;
    }

    /** Component id to inventory slot indexes, computed once per rebuild. */
    private static final class InventoryPlan {
        private final LinkedHashMap<String, int[]> slotsById;

        private InventoryPlan(LinkedHashMap<String, int[]> slotsById) {
            this.slotsById = slotsById;
        }
    }
}
