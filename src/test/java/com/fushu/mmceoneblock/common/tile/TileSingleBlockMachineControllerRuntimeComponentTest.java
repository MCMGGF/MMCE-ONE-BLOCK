package com.fushu.mmceoneblock.common.tile;

import com.fushu.mmceoneblock.common.config.MachineBlockDefinition;
import com.fushu.mmceoneblock.common.config.MachineComponentDefinition;
import com.fushu.mmceoneblock.common.config.MachineDefinition;
import com.google.gson.JsonObject;
import hellfirepvp.modularmachinery.common.crafting.helper.ProcessingComponent;
import hellfirepvp.modularmachinery.common.machine.IOType;
import hellfirepvp.modularmachinery.common.machine.MachineComponent;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.items.IItemHandlerModifiable;
import org.junit.Test;

import java.lang.reflect.Field;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public final class TileSingleBlockMachineControllerRuntimeComponentTest {
    @Test
    public void runtimeComponentsShareOneRecipeGroup() {
        TileSingleBlockMachineController tile = new TestTile(machineDefinition());
        Map<Long, Map<TileEntity, ProcessingComponent<?>>> found =
            new LinkedHashMap<Long, Map<TileEntity, ProcessingComponent<?>>>();

        assertEquals(3, tile.addRuntimeComponentsTo(found));

        Map<TileEntity, ProcessingComponent<?>> group = found.get(Long.valueOf(tile.getMachineComponentGroupId()));
        assertNotNull(group);
        assertEquals(3, group.size());

        boolean sawItemInput = false;
        boolean sawFluidInput = false;
        boolean sawItemOutput = false;
        for (ProcessingComponent<?> processingComponent : group.values()) {
            MachineComponent<?> component = processingComponent.component();
            Object provider = processingComponent.getProvidedComponent();
            if (provider instanceof IItemHandlerModifiable && component.getIOType() == IOType.INPUT) {
                sawItemInput = true;
            } else if (provider instanceof FluidTank && component.getIOType() == IOType.INPUT) {
                sawFluidInput = true;
            } else if (provider instanceof IItemHandlerModifiable && component.getIOType() == IOType.OUTPUT) {
                sawItemOutput = true;
            }
        }

        assertTrue(sawItemInput);
        assertTrue(sawFluidInput);
        assertTrue(sawItemOutput);
        assertFalse(found.containsKey(Long.valueOf(0L)));
        assertEquals(0, tile.addRuntimeComponentsTo(found));
        assertEquals(3, group.size());
    }

    @Test
    public void runtimeComponentsReplaceStaleVirtualEntries() {
        MutableTestTile tile = new MutableTestTile(machineDefinition());
        Map<Long, Map<TileEntity, ProcessingComponent<?>>> found =
            new LinkedHashMap<Long, Map<TileEntity, ProcessingComponent<?>>>();

        assertEquals(3, tile.addRuntimeComponentsTo(found));
        assertEquals(3, found.get(Long.valueOf(tile.getMachineComponentGroupId())).size());

        tile.setDefinition(energyMachineDefinition());

        assertEquals(2, tile.addRuntimeComponentsTo(found));
        Map<TileEntity, ProcessingComponent<?>> group = found.get(Long.valueOf(tile.getMachineComponentGroupId()));
        assertNotNull(group);
        assertEquals(2, group.size());

        boolean sawEnergyInput = false;
        boolean sawEnergyOutput = false;
        for (ProcessingComponent<?> processingComponent : group.values()) {
            MachineComponent<?> component = processingComponent.component();
            if (component.getIOType() == IOType.INPUT) {
                sawEnergyInput = true;
            } else if (component.getIOType() == IOType.OUTPUT) {
                sawEnergyOutput = true;
            }
        }
        assertTrue(sawEnergyInput);
        assertTrue(sawEnergyOutput);
    }

    @Test
    public void fluidTankChangeUsesStorageDirtyBridge() throws Exception {
        CountingDirtyTile tile = new CountingDirtyTile(machineDefinition());
        Map<Long, Map<TileEntity, ProcessingComponent<?>>> found =
            new LinkedHashMap<Long, Map<TileEntity, ProcessingComponent<?>>>();
        assertEquals(3, tile.addRuntimeComponentsTo(found));

        assertNotNull(findFluidTank(found));
        extractStorage(tile).onFluidTankContentsChanged();

        assertEquals(1, tile.markNoUpdateSyncCalls);
        assertEquals(16000, tile.getCustomDataTag().getInteger("oneblock.fluid.capacity"));
    }

    private static MachineDefinition machineDefinition() {
        List<MachineComponentDefinition> components = Arrays.asList(
            new MachineComponentDefinition("item_input", "items_in", true, "Items In", withInt("slots", 9)),
            new MachineComponentDefinition("fluid_input", "fluid_in", true, "Fluid In", withInt("capacity", 16000)),
            new MachineComponentDefinition("item_output", "items_out", true, "Items Out", withInt("slots", 9))
        );
        return new MachineDefinition(
            "advanced_altar",
            new ResourceLocation("modularmachinery", "advanced_altar"),
            true,
            "Advanced Altar",
            new MachineBlockDefinition("mmceoneblock:single_block_machine_controller", "mmceoneblock:blocks/advanced_altar"),
            components,
            "mmceoneblock:advanced_altar",
            Paths.get("advanced-altar.json")
        );
    }

    private static MachineDefinition energyMachineDefinition() {
        List<MachineComponentDefinition> components = Arrays.asList(
            new MachineComponentDefinition("energy_input", "energy_in", true, "Energy In", withInt("capacity", 100000)),
            new MachineComponentDefinition("energy_output", "energy_out", true, "Energy Out", withInt("capacity", 100000))
        );
        return new MachineDefinition(
            "energy_test",
            new ResourceLocation("modularmachinery", "energy_test"),
            true,
            "Energy Test",
            new MachineBlockDefinition("mmceoneblock:single_block_machine_controller", "mmceoneblock:blocks/energy_test"),
            components,
            "mmceoneblock:energy_test",
            Paths.get("energy-test.json")
        );
    }

    private static JsonObject withInt(String key, int value) {
        JsonObject object = new JsonObject();
        object.addProperty(key, value);
        return object;
    }

    private static FluidTank findFluidTank(Map<Long, Map<TileEntity, ProcessingComponent<?>>> found) {
        for (Map<TileEntity, ProcessingComponent<?>> group : found.values()) {
            for (ProcessingComponent<?> processingComponent : group.values()) {
                Object provider = processingComponent.getProvidedComponent();
                if (provider instanceof FluidTank) {
                    return (FluidTank) provider;
                }
            }
        }
        return null;
    }

    private static MachineComponentStorage extractStorage(TileSingleBlockMachineController tile) throws Exception {
        Field field = TileSingleBlockMachineController.class.getDeclaredField("storage");
        field.setAccessible(true);
        return (MachineComponentStorage) field.get(tile);
    }

    private static final class TestTile extends TileSingleBlockMachineController {
        private final MachineDefinition definition;

        private TestTile(MachineDefinition definition) {
            super(null, definition.getId());
            this.definition = definition;
        }

        @Override
        public MachineDefinition getDefinition() {
            return this.definition;
        }
    }

    private static final class MutableTestTile extends TileSingleBlockMachineController {
        private MachineDefinition definition;

        private MutableTestTile(MachineDefinition definition) {
            super(null, definition.getId());
            this.definition = definition;
        }

        private void setDefinition(MachineDefinition definition) {
            this.definition = definition;
            setDefinitionId(definition.getId());
        }

        @Override
        public MachineDefinition getDefinition() {
            return this.definition;
        }
    }

    private static final class CountingDirtyTile extends TileSingleBlockMachineController {
        private final MachineDefinition definition;
        private int markNoUpdateSyncCalls;

        private CountingDirtyTile(MachineDefinition definition) {
            super(null, definition.getId());
            this.definition = definition;
        }

        @Override
        public MachineDefinition getDefinition() {
            return this.definition;
        }

        @Override
        public void markNoUpdateSync() {
            this.markNoUpdateSyncCalls++;
        }
    }
}
