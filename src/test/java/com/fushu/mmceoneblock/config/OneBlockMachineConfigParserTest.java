package com.fushu.mmceoneblock.config;

import com.fushu.mmceoneblock.common.config.MachineConfigException;
import com.fushu.mmceoneblock.common.config.MachineConfigLoader;
import com.fushu.mmceoneblock.common.config.MachineBlockDefinition;
import com.fushu.mmceoneblock.common.config.MachineDefinition;
import net.minecraft.util.ResourceLocation;
import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public final class OneBlockMachineConfigParserTest {
    @Test
    public void parsesStarterMachineExample() {
        MachineDefinition definition = MachineConfigLoader.load(Paths.get("examples", "one-block-machine.json"));

        assertNotNull(definition);
        assertEquals("starter_controller", definition.getId());
        assertEquals(new ResourceLocation("modularmachinery", "starter_machine"), definition.getMachine());
        assertTrue(definition.isEnabled());
        assertEquals("MMCE One Block Starter Controller", definition.getDisplayName());
        assertEquals("mmceoneblock:starter_controller", definition.getGuiStyle());
        assertEquals("mmceoneblock:single_block_machine_controller", definition.getBlock().getModel());
        assertEquals(5, definition.getComponents().size());
        assertEquals("item_input", definition.getComponents().get(0).getType());
        assertEquals(9, definition.getComponents().get(0).getRaw().get("slots").getAsInt());
        assertEquals("fluid_input", definition.getComponents().get(1).getType());
        assertEquals(16000, definition.getComponents().get(1).getRaw().get("capacity").getAsInt());
        assertEquals("gas_input", definition.getComponents().get(3).getType());
        assertEquals(8000, definition.getComponents().get(3).getRaw().get("capacity").getAsInt());
    }

    @Test
    public void defaultsGuiStyleToOwnMachineId() throws IOException {
        Path file = writeTempConfig(validConfigWithoutGuiStyle("plain"));

        try {
            MachineDefinition definition = MachineConfigLoader.load(file);

            assertNotNull(definition);
            assertEquals("mmceoneblock:plain", definition.getGuiStyle());
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    public void rejectsMachineDefinitionsWithoutId() throws IOException {
        Path file = writeTempConfig("{"
            + "\"machine\":\"starter_machine\","
            + "\"displayName\":\"Broken\","
            + "\"block\":{\"model\":\"mmceoneblock:single_block_machine_controller\",\"texture\":\"mmceoneblock:blocks/starter\"},"
            + "\"components\":[\"item_input\"],"
            + "\"guiStyle\":\"mmceoneblock:broken\""
            + "}");

        try {
            MachineConfigLoader.load(file);
            fail("missing id should be rejected");
        } catch (MachineConfigException ex) {
            assertTrue(ex.getMessage().contains("missing id"));
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    public void rejectsMachineDefinitionsWithoutMachine() throws IOException {
        Path file = writeTempConfig("{"
            + "\"id\":\"broken\","
            + "\"displayName\":\"Broken\","
            + "\"block\":{\"model\":\"mmceoneblock:single_block_machine_controller\",\"texture\":\"mmceoneblock:blocks/starter\"},"
            + "\"components\":[\"item_input\"],"
            + "\"guiStyle\":\"mmceoneblock:broken\""
            + "}");

        try {
            MachineConfigLoader.load(file);
            fail("missing machine should be rejected");
        } catch (MachineConfigException ex) {
            assertTrue(ex.getMessage().contains("missing machine"));
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    public void rejectsMachineDefinitionsWithEmptyMachine() throws IOException {
        Path file = writeTempConfig("{"
            + "\"id\":\"broken\","
            + "\"machine\":\" \","
            + "\"displayName\":\"Broken\","
            + "\"block\":{\"model\":\"mmceoneblock:single_block_machine_controller\",\"texture\":\"mmceoneblock:blocks/starter\"},"
            + "\"components\":[\"item_input\"],"
            + "\"guiStyle\":\"mmceoneblock:broken\""
            + "}");

        try {
            MachineConfigLoader.load(file);
            fail("empty machine should be rejected");
        } catch (MachineConfigException ex) {
            assertTrue(ex.getMessage().contains("missing machine"));
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    public void rejectsDuplicateComponentIds() throws IOException {
        Path file = writeTempConfig("{"
            + "\"id\":\"broken\","
            + "\"machine\":\"starter_machine\","
            + "\"displayName\":\"Broken\","
            + "\"block\":{\"model\":\"mmceoneblock:single_block_machine_controller\",\"texture\":\"mmceoneblock:blocks/starter\"},"
            + "\"components\":["
            + "{\"type\":\"item_input\",\"id\":\"items\"},"
            + "{\"type\":\"item_output\",\"id\":\"items\"}"
            + "],"
            + "\"guiStyle\":\"mmceoneblock:broken\""
            + "}");

        try {
            MachineConfigLoader.load(file);
            fail("duplicate component ids should be rejected");
        } catch (MachineConfigException ex) {
            assertTrue(ex.getMessage().contains("duplicate component id"));
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    public void rejectsDefinitionsWithoutEnabledRuntimeComponents() throws IOException {
        Path file = writeTempConfig("{"
            + "\"id\":\"broken\","
            + "\"machine\":\"starter_machine\","
            + "\"displayName\":\"Broken\","
            + "\"block\":{\"model\":\"mmceoneblock:single_block_machine_controller\",\"texture\":\"mmceoneblock:blocks/starter\"},"
            + "\"components\":[{\"type\":\"item_input\",\"enabled\":false}],"
            + "\"guiStyle\":\"mmceoneblock:broken\""
            + "}");

        try {
            MachineConfigLoader.load(file);
            fail("definitions without enabled runtime components should be rejected");
        } catch (MachineConfigException ex) {
            assertTrue(ex.getMessage().contains("at least one enabled runtime"));
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    public void rejectsUnsupportedV1ComponentTypes() throws IOException {
        Path file = writeTempConfig("{"
            + "\"id\":\"broken\","
            + "\"machine\":\"starter_machine\","
            + "\"displayName\":\"Broken\","
            + "\"block\":{\"model\":\"mmceoneblock:single_block_machine_controller\",\"texture\":\"mmceoneblock:blocks/starter\"},"
            + "\"components\":[\"smart_interface\"],"
            + "\"guiStyle\":\"mmceoneblock:broken\""
            + "}");

        try {
            MachineConfigLoader.load(file);
            fail("unsupported v1 components should be rejected");
        } catch (MachineConfigException ex) {
            assertTrue(ex.getMessage().contains("unsupported v1 component type"));
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    public void rejectsConflictingIo() throws IOException {
        Path file = writeTempConfig("{"
            + "\"id\":\"broken\","
            + "\"machine\":\"starter_machine\","
            + "\"displayName\":\"Broken\","
            + "\"block\":{\"model\":\"mmceoneblock:single_block_machine_controller\",\"texture\":\"mmceoneblock:blocks/starter\"},"
            + "\"components\":[{\"type\":\"item_input\",\"io\":\"output\"}],"
            + "\"guiStyle\":\"mmceoneblock:broken\""
            + "}");

        try {
            MachineConfigLoader.load(file);
            fail("component type/io conflicts should be rejected");
        } catch (MachineConfigException ex) {
            assertTrue(ex.getMessage().contains("conflicting io"));
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    public void rejectsOutOfRangeCapacity() throws IOException {
        Path file = writeTempConfig("{"
            + "\"id\":\"broken\","
            + "\"machine\":\"starter_machine\","
            + "\"displayName\":\"Broken\","
            + "\"block\":{\"model\":\"mmceoneblock:single_block_machine_controller\",\"texture\":\"mmceoneblock:blocks/starter\"},"
            + "\"components\":[{\"type\":\"fluid_input\",\"capacity\":0}],"
            + "\"guiStyle\":\"mmceoneblock:broken\""
            + "}");

        try {
            MachineConfigLoader.load(file);
            fail("out of range capacities should be rejected");
        } catch (MachineConfigException ex) {
            assertTrue(ex.getMessage().contains("capacity out of range"));
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    public void rejectsOutOfRangeSlots() throws IOException {
        Path file = writeTempConfig("{"
            + "\"id\":\"broken\","
            + "\"machine\":\"starter_machine\","
            + "\"displayName\":\"Broken\","
            + "\"block\":{\"model\":\"mmceoneblock:single_block_machine_controller\",\"texture\":\"mmceoneblock:blocks/starter\"},"
            + "\"components\":[{\"type\":\"item_input\",\"slots\":0}],"
            + "\"guiStyle\":\"mmceoneblock:broken\""
            + "}");

        try {
            MachineConfigLoader.load(file);
            fail("out of range item slots should be rejected");
        } catch (MachineConfigException ex) {
            assertTrue(ex.getMessage().contains("slots out of range"));
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    public void parsesModelTexturesStateVariantsAndTextureLevels() throws IOException {
        Path file = writeTempConfig("{"
            + "\"id\":\"rendered\","
            + "\"machine\":\"starter_machine\","
            + "\"displayName\":\"Rendered\","
            + "\"block\":{"
            + "\"model\":\"mmceoneblock:advanced_mana_pool_controller\","
            + "\"itemModel\":\"mmceoneblock:advanced_mana_pool_controller\","
            + "\"texture\":\"mmceoneblock:blocks/legacy_all\","
            + "\"textures\":{\"base\":\"mmceoneblock:blocks/advanced_mana_pool_base\",\"fluid\":\"mmceoneblock:blocks/advanced_mana_pool_fluid\"},"
            + "\"states\":{"
            + "\"unformed\":{\"textures\":{\"all\":\"mmceoneblock:blocks/unformed\"}},"
            + "\"working\":{\"model\":\"mmceoneblock:advanced_mana_pool_controller\",\"textures\":{\"port\":\"mmceoneblock:blocks/advanced_mana_pool_port\"}}"
            + "},"
            + "\"textureLevels\":["
            + "{\"content\":\"fluid\",\"minFillRatio\":0.25,\"textures\":{\"fluid\":\"mmceoneblock:blocks/advanced_mana_pool_fluid\"}},"
            + "{\"content\":\"energy\",\"minFillRatio\":0.75,\"model\":\"mmceoneblock:advanced_mana_pool_controller\"}"
            + "]"
            + "},"
            + "\"components\":[\"item_input\"]"
            + "}");

        try {
            MachineDefinition definition = MachineConfigLoader.load(file);
            MachineBlockDefinition block = definition.getBlock();

            assertEquals("mmceoneblock:blocks/legacy_all", block.getTexture());
            assertEquals("mmceoneblock:blocks/advanced_mana_pool_base", block.getTextures().get("base"));
            assertEquals("mmceoneblock:advanced_mana_pool_controller", block.getItemModel());
            assertEquals(
                "mmceoneblock:blocks/unformed",
                block.getStateVariant(MachineBlockDefinition.RenderState.UNFORMED).getTextures().get("all")
            );
            assertNull(block.getStateVariant(MachineBlockDefinition.RenderState.IDLE));
            assertEquals(
                "mmceoneblock:blocks/advanced_mana_pool_port",
                block.getStateVariant(MachineBlockDefinition.RenderState.WORKING).getTextures().get("port")
            );
            assertEquals(2, block.getTextureLevels().size());
            assertEquals("fluid", block.getTextureLevels().get(0).getContent());
            assertEquals(0.25D, block.getTextureLevels().get(0).getMinFillRatio(), 0.0001D);
            assertEquals("energy", block.getTextureLevels().get(1).getContent());
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    public void rejectsTextureSlotsThatAreNotObjects() throws IOException {
        Path file = writeTempConfig("{"
            + "\"id\":\"broken_textures\","
            + "\"machine\":\"starter_machine\","
            + "\"displayName\":\"Broken\","
            + "\"block\":{"
            + "\"model\":\"mmceoneblock:single_block_machine_controller\","
            + "\"textures\":\"mmceoneblock:blocks/starter\""
            + "},"
            + "\"components\":[\"item_input\"]"
            + "}");

        try {
            MachineConfigLoader.load(file);
            fail("non-object textures should be rejected");
        } catch (MachineConfigException ex) {
            assertTrue(ex.getMessage().contains("invalid block.textures"));
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    public void parsesAdvancedManaPoolSmokeExampleWithTextureLevels() {
        MachineDefinition definition = MachineConfigLoader.load(
            Paths.get("examples", "smoke", "config", "mmce-one-block", "machines", "advanced_mana_pool_controller.json")
        );

        assertNotNull(definition);
        assertEquals("advanced_mana_pool_controller", definition.getId());
        assertEquals("MMCE One Block Advanced Mana Pool Controller", definition.getDisplayName());
        assertEquals("mmceoneblock:starter_controller", definition.getGuiStyle());

        MachineBlockDefinition block = definition.getBlock();
        assertEquals("mmceoneblock:advanced_mana_pool_controller", block.getModel());
        assertEquals("mmceoneblock:advanced_mana_pool_controller", block.getItemModel());
        assertEquals("mmceoneblock:blocks/advanced_mana_pool_side", block.getTexture());
        assertEquals("mmceoneblock:blocks/advanced_mana_pool_base", block.getTextures().get("base"));
        assertEquals("mmceoneblock:blocks/advanced_mana_pool_side", block.getTextures().get("side"));
        assertEquals("mmceoneblock:blocks/advanced_mana_pool_fluid", block.getTextures().get("fluid"));
        assertEquals("mmceoneblock:blocks/advanced_mana_pool_port", block.getTextures().get("all"));
        assertEquals("mmceoneblock:blocks/unformed", block.getStateVariant(MachineBlockDefinition.RenderState.UNFORMED).getTextures().get("all"));
        assertEquals("mmceoneblock:advanced_mana_pool_controller", block.getStateVariant(MachineBlockDefinition.RenderState.IDLE).getModel());
        assertEquals("mmceoneblock:blocks/advanced_mana_pool_port", block.getStateVariant(MachineBlockDefinition.RenderState.IDLE).getTextures().get("port"));
        assertEquals("mmceoneblock:blocks/advanced_mana_pool_port", block.getStateVariant(MachineBlockDefinition.RenderState.WORKING).getTextures().get("all"));
        assertEquals("mmceoneblock:blocks/advanced_mana_pool_fluid", block.getStateVariant(MachineBlockDefinition.RenderState.WORKING).getTextures().get("fluid"));
        assertEquals(2, block.getTextureLevels().size());
        assertEquals("fluid", block.getTextureLevels().get(0).getContent());
        assertEquals(0.25D, block.getTextureLevels().get(0).getMinFillRatio(), 0.0001D);
        assertEquals("mmceoneblock:blocks/advanced_mana_pool_fluid", block.getTextureLevels().get(0).getTextures().get("fluid"));
        assertEquals("energy", block.getTextureLevels().get(1).getContent());
        assertEquals(0.75D, block.getTextureLevels().get(1).getMinFillRatio(), 0.0001D);
        assertEquals("mmceoneblock:blocks/advanced_mana_pool_port", block.getTextureLevels().get(1).getTextures().get("all"));
    }

    @Test
    public void rejectsInvalidModelStateAndTextureLevelRatio() throws IOException {
        Path invalidState = writeTempConfig("{"
            + "\"id\":\"broken_state\","
            + "\"machine\":\"starter_machine\","
            + "\"displayName\":\"Broken\","
            + "\"block\":{\"model\":\"mmceoneblock:single_block_machine_controller\",\"texture\":\"mmceoneblock:blocks/starter\","
            + "\"states\":{\"running\":{\"texture\":\"mmceoneblock:blocks/working\"}}},"
            + "\"components\":[\"item_input\"]"
            + "}");
        Path invalidRatio = writeTempConfig("{"
            + "\"id\":\"broken_ratio\","
            + "\"machine\":\"starter_machine\","
            + "\"displayName\":\"Broken\","
            + "\"block\":{\"model\":\"mmceoneblock:single_block_machine_controller\",\"texture\":\"mmceoneblock:blocks/starter\","
            + "\"textureLevels\":[{\"content\":\"fluid\",\"minFillRatio\":1.5,\"texture\":\"mmceoneblock:blocks/full\"}]},"
            + "\"components\":[\"item_input\"]"
            + "}");

        try {
            MachineConfigLoader.load(invalidState);
            fail("invalid render state should be rejected");
        } catch (MachineConfigException ex) {
            assertTrue(ex.getMessage().contains("invalid block state"));
        } finally {
            Files.deleteIfExists(invalidState);
        }
        try {
            MachineConfigLoader.load(invalidRatio);
            fail("invalid texture level ratio should be rejected");
        } catch (MachineConfigException ex) {
            assertTrue(ex.getMessage().contains("outside 0..1"));
        } finally {
            Files.deleteIfExists(invalidRatio);
        }
    }

    private static Path writeTempConfig(String json) throws IOException {
        Path file = Files.createTempFile("mmce-one-block-test-", ".json");
        Files.write(file, json.getBytes(StandardCharsets.UTF_8));
        return file;
    }

    private static String validConfigWithoutGuiStyle(String id) {
        return "{"
            + "\"id\":\"" + id + "\","
            + "\"machine\":\"starter_machine\","
            + "\"displayName\":\"Plain\","
            + "\"block\":{\"model\":\"mmceoneblock:single_block_machine_controller\",\"texture\":\"mmceoneblock:blocks/starter\"},"
            + "\"components\":[\"item_input\"]"
            + "}";
    }
}
