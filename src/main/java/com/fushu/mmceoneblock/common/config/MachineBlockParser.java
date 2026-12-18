package com.fushu.mmceoneblock.common.config;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Parses the {@code block} node: base model/textures, per-state variants and fill-level variants.
 *
 * <p>Three places accept the same model-plus-textures shape (the block itself, each
 * {@code states} entry, each {@code textureLevels} entry), so they share
 * {@link #parseTextureSlots} and the {@code texture} to {@code textures.all} alias handling.</p>
 */
final class MachineBlockParser {
    private static final String TEXTURE_SLOT_PATTERN = "[A-Za-z0-9_./-]+";

    private MachineBlockParser() {
    }

    static MachineBlockDefinition parse(JsonObject root, Path file) {
        JsonObject blockNode = MachineConfigJson.getObject(root, "block");
        if (blockNode == null) {
            throw new MachineConfigException("Machine config " + file + " is missing block");
        }
        String model = MachineConfigJson.requireString(blockNode, file, "model");
        MachineConfigJson.validateResourceLocation(model, file, "block.model");

        Map<String, String> textures = parseTextureSlots(blockNode, file, "block");
        applyTextureAlias(blockNode, file, "block.texture", textures,
            "Machine config " + file + " has conflicting block.texture and block.textures.all");
        if (textures.isEmpty()) {
            throw new MachineConfigException("Machine config " + file + " is missing block.texture or block.textures");
        }

        String itemModel = MachineConfigJson.getOptionalString(blockNode, file, "itemModel");
        if (itemModel != null && !itemModel.trim().isEmpty()) {
            MachineConfigJson.validateResourceLocation(itemModel, file, "block.itemModel");
            itemModel = itemModel.trim().toLowerCase(Locale.ROOT);
        } else {
            itemModel = null;
        }

        Map<MachineBlockDefinition.RenderState, MachineBlockDefinition.ModelVariant> states =
            parseStateVariants(blockNode, file);
        List<MachineBlockDefinition.TextureLevel> textureLevels = parseTextureLevels(blockNode, file);
        return new MachineBlockDefinition(
            model.trim().toLowerCase(Locale.ROOT), itemModel, textures, states, textureLevels
        );
    }

    private static Map<String, String> parseTextureSlots(JsonObject node, Path file, String scope) {
        Map<String, String> out = new LinkedHashMap<String, String>();
        if (node == null || !node.has("textures")) {
            return out;
        }
        JsonElement textureElement = node.get("textures");
        if (!textureElement.isJsonObject()) {
            throw new MachineConfigException("Machine config " + file + " has an invalid " + scope + ".textures; expected an object");
        }
        JsonObject textureNode = textureElement.getAsJsonObject();
        for (Map.Entry<String, JsonElement> entry : textureNode.entrySet()) {
            String slot = entry.getKey() == null ? "" : entry.getKey().trim();
            JsonElement value = entry.getValue();
            if (slot.isEmpty() || !slot.matches(TEXTURE_SLOT_PATTERN)) {
                throw new MachineConfigException("Machine config " + file + " has an invalid " + scope + ".textures slot '" + entry.getKey() + "'");
            }
            if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()
                || value.getAsString().trim().isEmpty()) {
                throw new MachineConfigException("Machine config " + file + " has an invalid " + scope + ".textures." + slot);
            }
            String texture = value.getAsString().trim().toLowerCase(Locale.ROOT);
            MachineConfigJson.validateResourceLocation(texture, file, scope + ".textures." + slot);
            out.put(slot, texture);
        }
        return out;
    }

    /**
     * Folds the single-texture {@code texture} shorthand into {@code textures.all}.
     *
     * @throws MachineConfigException with {@code conflictMessage} when both are present and differ
     */
    private static void applyTextureAlias(JsonObject node,
                                          Path file,
                                          String key,
                                          Map<String, String> textures,
                                          String conflictMessage) {
        String legacyTexture = MachineConfigJson.getOptionalString(node, file, "texture");
        if (legacyTexture == null || legacyTexture.trim().isEmpty()) {
            return;
        }
        MachineConfigJson.validateResourceLocation(legacyTexture, file, key);
        String previous = textures.put("all", legacyTexture.trim().toLowerCase(Locale.ROOT));
        if (previous != null && !previous.equalsIgnoreCase(legacyTexture.trim())) {
            throw new MachineConfigException(conflictMessage);
        }
    }

    private static Map<MachineBlockDefinition.RenderState, MachineBlockDefinition.ModelVariant> parseStateVariants(
        JsonObject blockNode,
        Path file
    ) {
        JsonObject stateNode = MachineConfigJson.getObject(blockNode, "states");
        if (blockNode != null && blockNode.has("states") && stateNode == null) {
            throw new MachineConfigException("Machine config " + file + " has an invalid block.states; expected an object");
        }
        Map<MachineBlockDefinition.RenderState, MachineBlockDefinition.ModelVariant> out =
            new LinkedHashMap<MachineBlockDefinition.RenderState, MachineBlockDefinition.ModelVariant>();
        if (stateNode == null) {
            return out;
        }
        for (Map.Entry<String, JsonElement> entry : stateNode.entrySet()) {
            MachineBlockDefinition.RenderState state = parseRenderState(entry.getKey(), file);
            if (entry.getValue() == null || !entry.getValue().isJsonObject()) {
                throw new MachineConfigException("Machine config " + file + " has an invalid block.states." + entry.getKey());
            }
            JsonObject variantNode = entry.getValue().getAsJsonObject();
            String scope = "block.states." + entry.getKey();
            String model = optionalModel(variantNode, file, scope + ".model");
            Map<String, String> textures = parseTextureSlots(variantNode, file, scope);
            applyTextureAlias(variantNode, file, scope + ".texture", textures,
                "Machine config " + file + " has conflicting texture aliases in block.states." + entry.getKey());
            if (model == null && textures.isEmpty()) {
                throw new MachineConfigException(
                    "Machine config " + file + " block.states." + entry.getKey() + " must define model or textures"
                );
            }
            out.put(state, new MachineBlockDefinition.ModelVariant(model, textures));
        }
        return out;
    }

    private static MachineBlockDefinition.RenderState parseRenderState(String raw, Path file) {
        String normalized = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
        if ("unformed".equals(normalized)) {
            return MachineBlockDefinition.RenderState.UNFORMED;
        }
        if ("idle".equals(normalized)) {
            return MachineBlockDefinition.RenderState.IDLE;
        }
        if ("working".equals(normalized)) {
            return MachineBlockDefinition.RenderState.WORKING;
        }
        throw new MachineConfigException("Machine config " + file + " has an invalid block state '" + raw + "'");
    }

    /**
     * Parses fill-driven model swaps.
     *
     * <p>Each entry binds a {@code content} kind (fluid/gas/energy) and a {@code minFillRatio}
     * threshold to a model/texture variant; {@code content|ratio} pairs must be unique so the
     * renderer's threshold search is unambiguous.</p>
     */
    private static List<MachineBlockDefinition.TextureLevel> parseTextureLevels(JsonObject blockNode, Path file) {
        JsonArray levels = MachineConfigJson.getArray(blockNode, "textureLevels");
        if (blockNode != null && blockNode.has("textureLevels") && levels == null) {
            throw new MachineConfigException("Machine config " + file + " has an invalid block.textureLevels; expected an array");
        }
        if (levels == null) {
            return Collections.emptyList();
        }
        List<MachineBlockDefinition.TextureLevel> out = new ArrayList<MachineBlockDefinition.TextureLevel>();
        Set<String> seen = new HashSet<String>();
        for (int index = 0; index < levels.size(); index++) {
            JsonElement element = levels.get(index);
            if (element == null || !element.isJsonObject()) {
                throw new MachineConfigException("Machine config " + file + " has an invalid block.textureLevels entry at index " + index);
            }
            JsonObject levelNode = element.getAsJsonObject();
            String content = MachineConfigJson.requireString(levelNode, file, "content").toLowerCase(Locale.ROOT);
            if (!"fluid".equals(content) && !"gas".equals(content) && !"energy".equals(content)) {
                throw new MachineConfigException("Machine config " + file + " has an invalid block.textureLevels content '" + content + "'");
            }
            double minFillRatio = parseMinFillRatio(levelNode, file, index);
            String model = optionalModel(levelNode, file, "block.textureLevels.model");
            Map<String, String> textures = parseTextureSlots(levelNode, file, "block.textureLevels");
            applyTextureAlias(levelNode, file, "block.textureLevels.texture", textures,
                "Machine config " + file + " has conflicting texture aliases in block.textureLevels at index " + index);
            if (model == null && textures.isEmpty()) {
                throw new MachineConfigException(
                    "Machine config " + file + " block.textureLevels entry " + index + " must define model or textures"
                );
            }
            if (!seen.add(content + "|" + minFillRatio)) {
                throw new MachineConfigException(
                    "Machine config " + file + " contains duplicate block.textureLevels entry for " + content + " at " + minFillRatio
                );
            }
            out.add(new MachineBlockDefinition.TextureLevel(content, minFillRatio, model, textures));
        }
        return out;
    }

    private static double parseMinFillRatio(JsonObject levelNode, Path file, int index) {
        JsonElement ratioNode = levelNode.get("minFillRatio");
        if (ratioNode == null || !ratioNode.isJsonPrimitive() || !ratioNode.getAsJsonPrimitive().isNumber()) {
            throw new MachineConfigException("Machine config " + file + " is missing block.textureLevels.minFillRatio at index " + index);
        }
        double minFillRatio = ratioNode.getAsDouble();
        if (Double.isNaN(minFillRatio) || Double.isInfinite(minFillRatio) || minFillRatio < 0.0D || minFillRatio > 1.0D) {
            throw new MachineConfigException("Machine config " + file + " has block.textureLevels.minFillRatio outside 0..1 at index " + index);
        }
        return minFillRatio;
    }

    /** Validated, lowercased {@code model} value, or {@code null} when absent or blank. */
    private static String optionalModel(JsonObject node, Path file, String key) {
        String model = MachineConfigJson.getOptionalString(node, file, "model");
        if (model == null || model.trim().isEmpty()) {
            return null;
        }
        MachineConfigJson.validateResourceLocation(model, file, key);
        return model.trim().toLowerCase(Locale.ROOT);
    }
}
