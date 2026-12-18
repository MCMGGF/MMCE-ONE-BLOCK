package com.fushu.mmceoneblock.common.config;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import javax.annotation.Nullable;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Parses the {@code components} array.
 *
 * <p>Two entry shapes are accepted: a bare type string (legacy shorthand, which gets a generated
 * id) and a full object with an explicit {@code id}. Object entries require the id, because ids
 * key both the saved payload and the MMCE component identity.</p>
 */
final class MachineComponentParser {
    private MachineComponentParser() {
    }

    static List<MachineComponentDefinition> parse(JsonObject root, Path file) {
        JsonArray array = MachineConfigJson.getArray(root, "components");
        if (array == null) {
            throw new MachineConfigException("Machine config " + file + " is missing components");
        }

        List<MachineComponentDefinition> out = new ArrayList<MachineComponentDefinition>();
        Map<String, Integer> legacyTypeCounts = new LinkedHashMap<String, Integer>();
        for (int i = 0; i < array.size(); i++) {
            JsonElement element = array.get(i);
            if (element == null || element.isJsonNull()) {
                throw new MachineConfigException("Machine config " + file + " has a null component at index " + i);
            }
            if (element.isJsonPrimitive()) {
                out.add(parseShorthand(element, file, i, legacyTypeCounts));
                continue;
            }
            if (!element.isJsonObject()) {
                throw new MachineConfigException("Machine config " + file + " has an invalid component at index " + i);
            }
            out.add(parseObject(element.getAsJsonObject(), file, i));
        }
        return out;
    }

    /**
     * Handles a bare {@code "item_input"}-style entry.
     *
     * <p>Ids are generated from the type, suffixed by occurrence ({@code item_input},
     * {@code item_input_2}, ...) so repeating a type in shorthand form stays unambiguous.</p>
     */
    private static MachineComponentDefinition parseShorthand(JsonElement element,
                                                             Path file,
                                                             int index,
                                                             Map<String, Integer> legacyTypeCounts) {
        if (!element.getAsJsonPrimitive().isString()) {
            throw new MachineConfigException(
                "Machine config " + file + " has an invalid legacy component at index " + index
            );
        }
        String normalizedType = MachineComponentTypes.normalize(element.getAsString());
        if (!MachineComponentTypes.isKnown(normalizedType)) {
            throw new MachineConfigException(
                "Machine config " + file + " has an illegal component type '"
                    + element.getAsString() + "' at index " + index
            );
        }
        int occurrence = legacyTypeCounts.containsKey(normalizedType)
            ? legacyTypeCounts.get(normalizedType).intValue() + 1
            : 1;
        legacyTypeCounts.put(normalizedType, Integer.valueOf(occurrence));
        String generatedId = occurrence == 1 ? normalizedType : normalizedType + "_" + occurrence;

        JsonObject raw = new JsonObject();
        raw.addProperty("type", normalizedType);
        return new MachineComponentDefinition(
            normalizedType,
            generatedId,
            true,
            null,
            MachineComponentTypes.kind(normalizedType),
            MachineComponentTypes.ioFromType(normalizedType),
            null,
            null,
            raw
        );
    }

    private static MachineComponentDefinition parseObject(JsonObject component, Path file, int index) {
        String type = MachineConfigJson.requireString(component, file, "type");
        String normalizedType = MachineComponentTypes.normalize(type);
        if (!MachineComponentTypes.isKnown(normalizedType)) {
            throw new MachineConfigException(
                "Machine config " + file + " has an illegal component type '" + type + "' at index " + index
            );
        }
        boolean enabled = MachineConfigJson.getBoolean(component, true, "enabled", file);
        String id = MachineConfigJson.getOptionalString(component, file, "id");
        String displayName = MachineConfigJson.getOptionalString(component, file, "displayName");
        if (id == null || id.trim().isEmpty()) {
            throw new MachineConfigException(
                "Machine config " + file + " is missing required component id at index " + index
            );
        }
        id = MachineConfigJson.normalizeComponentId(id, file, index);
        String kind = MachineComponentTypes.kind(normalizedType);
        return new MachineComponentDefinition(
            normalizedType,
            id,
            enabled,
            displayName,
            kind,
            parseIo(component, file, index, normalizedType),
            parseSlots(component, kind, file, index),
            parseCapacity(component, kind, file, index),
            component
        );
    }

    /**
     * Resolves the direction, preferring the explicit {@code io} field.
     *
     * <p>Most types already encode direction in an {@code _input}/{@code _output} suffix; an
     * explicit {@code io} that contradicts the suffix is an error rather than an override.</p>
     */
    @Nullable
    private static String parseIo(JsonObject raw, Path file, int index, String normalizedType) {
        String suffixIo = MachineComponentTypes.ioFromType(normalizedType);
        String explicitIo = normalizeIo(raw, file, index);
        if (suffixIo != null && explicitIo != null && !suffixIo.equals(explicitIo)) {
            throw new MachineConfigException(
                "Machine config " + file + " has conflicting io '" + explicitIo + "' for component type '" + normalizedType
                    + "' at index " + index
            );
        }
        return explicitIo == null ? suffixIo : explicitIo;
    }

    /** Accepts {@code in}/{@code out} as aliases of {@code input}/{@code output}. */
    @Nullable
    private static String normalizeIo(JsonObject raw, Path file, int index) {
        String rawIo = MachineConfigJson.getOptionalString(raw, file, "io");
        if (rawIo == null || rawIo.trim().isEmpty()) {
            return null;
        }
        String normalized = rawIo.trim().toLowerCase(Locale.ROOT);
        if ("in".equals(normalized)) {
            return "input";
        }
        if ("out".equals(normalized)) {
            return "output";
        }
        if ("input".equals(normalized) || "output".equals(normalized)) {
            return normalized;
        }
        throw new MachineConfigException(
            "Machine config " + file + " has an invalid io '" + rawIo + "' at component index " + index
        );
    }

    @Nullable
    private static Integer parseSlots(JsonObject raw, String kind, Path file, int index) {
        if (raw == null || !raw.has("slots") || raw.get("slots").isJsonNull()) {
            return null;
        }
        if (!"item".equals(kind)) {
            throw new MachineConfigException("Machine config " + file + " may only set slots on item components at index " + index);
        }
        JsonElement element = raw.get("slots");
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw new MachineConfigException("Machine config " + file + " has an invalid slots value at component index " + index);
        }
        int slots;
        try {
            slots = element.getAsInt();
        } catch (NumberFormatException ex) {
            throw new MachineConfigException("Machine config " + file + " has an invalid slots value at component index " + index, ex);
        }
        MachineComponentValidator.requireSlotsInRange(slots, file, index);
        return Integer.valueOf(slots);
    }

    /** Item components size themselves through {@code slots}, so a capacity on them is ignored. */
    @Nullable
    private static Long parseCapacity(JsonObject raw, String kind, Path file, int index) {
        if (raw == null || !raw.has("capacity") || raw.get("capacity").isJsonNull()) {
            return null;
        }
        if ("item".equals(kind)) {
            return null;
        }
        JsonElement element = raw.get("capacity");
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw new MachineConfigException("Machine config " + file + " has an invalid capacity at component index " + index);
        }
        long capacity;
        try {
            capacity = element.getAsLong();
        } catch (NumberFormatException ex) {
            throw new MachineConfigException("Machine config " + file + " has an invalid capacity at component index " + index, ex);
        }
        MachineComponentValidator.requireCapacityInRange(capacity, file, index);
        return Long.valueOf(capacity);
    }
}
