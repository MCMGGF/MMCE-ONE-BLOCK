package com.fushu.mmceoneblock.common.config;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.util.ResourceLocation;

import javax.annotation.Nullable;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Typed, fail-loud reads over a parsed machine config document.
 *
 * <p>Every accessor takes the source {@link Path} so the thrown
 * {@link MachineConfigException} always names the offending file. Reads come in three flavours:
 * {@code getX} returns {@code null} when a key is absent, {@code getOptionalX} additionally
 * rejects a present-but-wrong-typed value, and {@code requireX} rejects absent values too.</p>
 */
final class MachineConfigJson {
    private MachineConfigJson() {
    }

    /** Trimmed string value; throws when the key is absent, empty or not a string. */
    static String requireString(JsonObject obj, Path file, String key) {
        String value = getString(obj, key);
        if (value == null || value.trim().isEmpty()) {
            throw new MachineConfigException("Machine config " + file + " is missing " + key);
        }
        return value.trim();
    }

    /** Raw string value, or {@code null} when absent or not a string. Never throws. */
    @Nullable
    static String getString(JsonObject obj, String key) {
        if (obj == null || key == null || !obj.has(key) || obj.get(key).isJsonNull()) {
            return null;
        }
        JsonElement element = obj.get(key);
        return element.isJsonPrimitive() && element.getAsJsonPrimitive().isString() ? element.getAsString() : null;
    }

    /** Raw string value, or {@code null} when absent; throws when present with the wrong type. */
    @Nullable
    static String getOptionalString(JsonObject obj, Path file, String key) {
        if (obj == null || key == null || !obj.has(key) || obj.get(key).isJsonNull()) {
            return null;
        }
        JsonElement element = obj.get(key);
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw new MachineConfigException("Machine config " + file + " has an invalid string " + key);
        }
        return element.getAsString();
    }

    @Nullable
    static JsonObject getObject(JsonObject obj, String key) {
        if (obj == null || key == null || !obj.has(key)) {
            return null;
        }
        JsonElement element = obj.get(key);
        return element != null && element.isJsonObject() ? element.getAsJsonObject() : null;
    }

    @Nullable
    static JsonArray getArray(JsonObject obj, String key) {
        if (obj == null || key == null || !obj.has(key)) {
            return null;
        }
        JsonElement element = obj.get(key);
        return element != null && element.isJsonArray() ? element.getAsJsonArray() : null;
    }

    static boolean getBoolean(JsonObject obj, boolean fallback, String key, Path file) {
        if (obj == null || key == null || !obj.has(key) || obj.get(key).isJsonNull()) {
            return fallback;
        }
        JsonElement element = obj.get(key);
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isBoolean()) {
            throw new MachineConfigException("Machine config " + file + " has an invalid boolean " + key);
        }
        return element.getAsBoolean();
    }

    /** Lowercases and trims; the canonical form for ids and resource locations. */
    static String normalizeId(String id) {
        return id == null ? "" : id.trim().toLowerCase(Locale.ROOT);
    }

    /** Drops a {@code namespace:} prefix if present. */
    static String stripNamespace(String id) {
        if (id == null) {
            return "";
        }
        int colon = id.indexOf(':');
        return colon >= 0 ? id.substring(colon + 1) : id;
    }

    /**
     * Normalises a component id, rejecting namespaced or otherwise illegal values.
     *
     * <p>Component ids key both the NBT payload and the MMCE component group, so they must stay
     * path-only and stable across reloads.</p>
     */
    static String normalizeComponentId(String id, Path file, int index) {
        String normalized = normalizeId(id);
        if (normalized.isEmpty()
            || !normalized.equals(stripNamespace(normalized))
            || !normalized.matches(MachineConfigLimits.RESOURCE_PATH_PATTERN)) {
            throw new MachineConfigException(
                "Machine config " + file + " has an illegal path-only component id '"
                    + id + "' at index " + index
            );
        }
        return normalized;
    }

    static void validateResourceLocation(String value, Path file, String key) {
        try {
            parseStrictResourceLocation(value);
        } catch (Exception ex) {
            throw new MachineConfigException("Machine config " + file + " has an illegal " + key + " '" + value + "'", ex);
        }
    }

    static ResourceLocation parseStrictResourceLocation(String raw) {
        return StrictResourceLocation.parse(raw);
    }
}
