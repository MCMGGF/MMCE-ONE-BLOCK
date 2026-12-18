package com.fushu.mmceoneblock.common.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.Loader;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import javax.annotation.Nullable;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Discovers and loads one-block machine definitions from {@code config/mmce-one-block/machines}.
 *
 * <p>This class owns directory scanning, per-file error isolation and top-level field assembly.
 * The heavy lifting is delegated: {@link MachineBlockParser} for the {@code block} node,
 * {@link MachineComponentParser} for {@code components}, {@link MachineComponentValidator} for
 * whole-list rules, and {@link MachineConfigJson} for typed reads.</p>
 *
 * <p>One bad file never stops the rest from loading: {@link #loadAll} logs and skips it. Callers
 * that want the failure to surface should use {@link #load} directly.</p>
 */
public final class MachineConfigLoader {
    public static final String MODID = "mmceoneblock";
    private static final Logger LOGGER = LogManager.getLogger(MODID);
    private static final String CONFIG_DIR = "mmce-one-block";
    private static final String MACHINES_DIR = "machines";

    private MachineConfigLoader() {
    }

    public static List<MachineDefinition> loadAll() {
        return loadAll(resolveMachineDir());
    }

    static List<MachineDefinition> loadAll(Path machineDir) {
        if (!Files.isDirectory(machineDir)) {
            return Collections.emptyList();
        }

        Map<String, MachineDefinition> registered = new LinkedHashMap<String, MachineDefinition>();
        for (Path file : listJsonFiles(machineDir)) {
            MachineDefinition def;
            try {
                def = load(file);
            } catch (MachineConfigException ex) {
                LOGGER.error("Skipping invalid machine definition from " + file, ex);
                continue;
            }
            if (def == null) {
                continue;
            }
            String id = MachineConfigJson.normalizeId(def.getId());
            MachineDefinition previous = registered.get(id);
            if (previous != null) {
                LOGGER.error(
                    "Skipping duplicate machine definition '{}' from {} because it was already loaded from {}",
                    def.getId(),
                    file,
                    previous.getSourceFile()
                );
                continue;
            }
            registered.put(id, def);
        }

        LOGGER.info("Loaded {} one-block machine definition(s) from {}", registered.size(), machineDir);
        return new ArrayList<MachineDefinition>(registered.values());
    }

    /** Sorted by lowercased file name so load order (and therefore duplicate reporting) is stable. */
    private static List<Path> listJsonFiles(Path machineDir) {
        try (Stream<Path> stream = Files.list(machineDir)) {
            return stream
                .filter(Files::isRegularFile)
                .filter(MachineConfigLoader::isJson)
                .sorted(Comparator.comparing(path -> path.getFileName().toString().toLowerCase(Locale.ROOT)))
                .collect(Collectors.toList());
        } catch (IOException ex) {
            throw new MachineConfigException("Failed to scan machine config directory " + machineDir, ex);
        }
    }

    /**
     * Parses a single definition file.
     *
     * <p>Disabled definitions are still fully parsed and validated, so a config error is reported
     * whether or not the machine is currently switched on.</p>
     */
    @Nullable
    public static MachineDefinition load(Path file) {
        try {
            if (Files.size(file) > MachineConfigLimits.MAX_CONFIG_BYTES) {
                throw new MachineConfigException(
                    "Machine config " + file + " is larger than " + MachineConfigLimits.MAX_CONFIG_BYTES + " bytes"
                );
            }

            JsonElement rootElement = new JsonParser().parse(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
            if (rootElement == null || !rootElement.isJsonObject()) {
                throw new MachineConfigException("Machine config " + file + " must be a JSON object");
            }

            JsonObject root = rootElement.getAsJsonObject();
            String id = requireMachineId(root, file);
            ResourceLocation machine = parseMachine(root, file);
            boolean enabled = MachineConfigJson.getBoolean(root, true, "enabled", file);
            String displayName = MachineConfigJson.requireString(root, file, "displayName");
            MachineBlockDefinition block = MachineBlockParser.parse(root, file);
            List<MachineComponentDefinition> components = MachineComponentParser.parse(root, file);
            String guiStyle = parseStyle(root, file, "guiStyle", new ResourceLocation(MODID, id).toString(), true);
            ControllerType controllerType = parseControllerType(root, file);
            String factoryGuiStyle = parseStyle(root, file, "factoryGuiStyle", null, false);

            MachineComponentValidator.validateAll(components, file);
            if (!enabled) {
                LOGGER.info("Skipping disabled machine definition {} from {}", id, file);
            }
            return new MachineDefinition(id, machine, enabled, displayName, block, components, guiStyle, file,
                controllerType, factoryGuiStyle);
        } catch (MachineConfigException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new MachineConfigException("Failed to parse machine config " + file, ex);
        }
    }

    public static Path resolveMachineDir() {
        Path configDir = Loader.instance().getConfigDir().toPath();
        return configDir.resolve(CONFIG_DIR).resolve(MACHINES_DIR);
    }

    private static boolean isJson(Path path) {
        return path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".json");
    }

    /**
     * Reads the machine id, which must be path-only and already lowercase.
     *
     * <p>The id becomes the registry name of the generated block, so it cannot carry a namespace
     * or any character a {@link ResourceLocation} would reject.</p>
     */
    private static String requireMachineId(JsonObject root, Path file) {
        String id = MachineConfigJson.requireString(root, file, "id");
        String normalized = MachineConfigJson.normalizeId(id);
        if (normalized.isEmpty()) {
            throw new MachineConfigException("Machine config " + file + " has an empty id");
        }
        if (!normalized.equals(id.trim().toLowerCase(Locale.ROOT))) {
            throw new MachineConfigException("Machine config " + file + " has an illegal id '" + id + "'");
        }
        if (!normalized.equals(MachineConfigJson.stripNamespace(normalized))) {
            throw new MachineConfigException("Machine config " + file + " must use a path-only id, not '" + id + "'");
        }
        new ResourceLocation(MODID, normalized);
        return normalized;
    }

    /** Backing MMCE machine id; an unqualified value defaults to the {@code modularmachinery} namespace. */
    private static ResourceLocation parseMachine(JsonObject root, Path file) {
        String machineId = MachineConfigJson.requireString(root, file, "machine");
        String normalized = machineId.trim().toLowerCase(Locale.ROOT);
        try {
            if (normalized.indexOf(':') >= 0) {
                return new ResourceLocation(normalized);
            }
            return new ResourceLocation("modularmachinery", normalized);
        } catch (Exception ex) {
            throw new MachineConfigException("Machine config " + file + " has an illegal machine id '" + machineId + "'", ex);
        }
    }

    private static ControllerType parseControllerType(JsonObject root, Path file) {
        String raw = MachineConfigJson.getOptionalString(root, file, "controllerType");
        if (raw == null || raw.trim().isEmpty()) {
            return ControllerType.AUTO;
        }
        ControllerType parsed = ControllerType.fromString(raw);
        // fromString falls back to AUTO for anything unknown, so an unrecognised spelling has to
        // be caught here rather than silently behaving like "auto".
        if (parsed == ControllerType.AUTO && !"auto".equals(raw.trim().toLowerCase(Locale.ROOT))) {
            throw new MachineConfigException("Machine config " + file + " has an illegal controllerType '" + raw + "'");
        }
        return parsed;
    }

    /**
     * Reads a MMCEGE style key.
     *
     * @param fallback used when the key is absent; for a required style this is the
     *     {@code mmceoneblock:<id>} default, which is itself validated
     */
    @Nullable
    private static String parseStyle(JsonObject root, Path file, String key, @Nullable String fallback, boolean required) {
        String raw = MachineConfigJson.getOptionalString(root, file, key);
        if (raw == null || raw.trim().isEmpty()) {
            return required ? validateStyleValue(fallback, file, key) : fallback;
        }
        return validateStyleValue(raw, file, key);
    }

    private static String validateStyleValue(String raw, Path file, String key) {
        try {
            return MachineConfigJson.parseStrictResourceLocation(raw).toString();
        } catch (Exception ex) {
            throw new MachineConfigException("Machine config " + file + " has an illegal " + key + " '" + raw + "'", ex);
        }
    }
}
