package com.fushu.mmceoneblock.common.config;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Whole-list checks applied after every component has been parsed.
 *
 * <p>Per-field range checks live next to the parse that produced the value; this class owns the
 * rules that need the full list (unique ids, at least one usable component) and the rules that
 * depend on 0.1.0 runtime support.</p>
 */
final class MachineComponentValidator {
    private MachineComponentValidator() {
    }

    static void validateAll(List<MachineComponentDefinition> components, Path file) {
        Map<String, Integer> seen = new LinkedHashMap<String, Integer>();
        boolean hasEnabledRuntimeComponent = false;
        for (int i = 0; i < components.size(); i++) {
            MachineComponentDefinition component = components.get(i);
            if (component == null) {
                continue;
            }
            requireUniqueId(component, file, i, seen);
            requireRuntimeSupport(component, file, i);
            if (!component.isEnabled()) {
                // Disabled components are kept in the definition (so their saved data is not
                // orphaned) but exempt from the checks that only matter at runtime.
                continue;
            }
            String kind = resolveKind(component);
            validateIo(component, file, i);
            if (component.getCapacity() != null && !"item".equals(kind)) {
                requireCapacityInRange(component.getCapacity().longValue(), file, i);
            }
            validateSlots(component, kind, file, i);
            hasEnabledRuntimeComponent = true;
        }
        if (!hasEnabledRuntimeComponent) {
            throw new MachineConfigException("Machine config " + file + " must declare at least one enabled runtime input or output component");
        }
    }

    private static void requireUniqueId(MachineComponentDefinition component,
                                        Path file,
                                        int index,
                                        Map<String, Integer> seen) {
        String id = component.getId();
        if (id == null || id.trim().isEmpty()) {
            throw new MachineConfigException(
                "Machine config " + file + " is missing required component id at index " + index
            );
        }
        String normalized = MachineConfigJson.normalizeComponentId(id, file, index);
        Integer previousIndex = seen.get(normalized);
        if (previousIndex != null) {
            throw new MachineConfigException(
                "Machine config " + file + " contains duplicate component id '" + id
                    + "' at indexes " + previousIndex + " and " + index
            );
        }
        seen.put(normalized, index);
    }

    /**
     * Rejects types that 0.1.0 cannot back with real storage.
     *
     * <p>Reserved types get a longer message pointing at the supported alternative, since they
     * are expected to work in a later MMCEGE release.</p>
     */
    private static void requireRuntimeSupport(MachineComponentDefinition component, Path file, int index) {
        if (MachineComponentTypes.isRuntimeSupported(component.getType())) {
            return;
        }
        String alternative = MachineComponentTypes.isReservedUnsupported(component.getType())
            ? "; reserved for a later MMCEGE special-component API, "
                + MachineComponentTypes.unsupportedAlternative(component.getType())
            : "";
        throw new MachineConfigException(
            "Machine config " + file + " has unsupported 0.1.0 component type '"
                + component.getType() + "' at index " + index + alternative
        );
    }

    private static void validateIo(MachineComponentDefinition component, Path file, int index) {
        String suffixIo = MachineComponentTypes.ioFromType(component.getType());
        String rawIo = component.getIo();
        if (suffixIo != null && rawIo != null && !suffixIo.equals(rawIo)) {
            throw new MachineConfigException(
                "Machine config " + file + " has conflicting io '" + rawIo + "' for component type '" + component.getType()
                    + "' at index " + index
            );
        }
    }

    private static void validateSlots(MachineComponentDefinition component, String kind, Path file, int index) {
        if (!"item".equals(kind)) {
            if (component.getSlots() != null) {
                throw new MachineConfigException("Machine config " + file + " may only set slots on item components at index " + index);
            }
            return;
        }
        if (component.getSlots() != null) {
            requireSlotsInRange(component.getSlots().intValue(), file, index);
        }
    }

    private static String resolveKind(MachineComponentDefinition component) {
        return component.getKind() == null || component.getKind().trim().isEmpty()
            ? MachineComponentTypes.kind(component.getType())
            : component.getKind();
    }

    static void requireSlotsInRange(int slots, Path file, int index) {
        if (slots < 1 || slots > MachineConfigLimits.MAX_ITEM_SLOTS) {
            throw new MachineConfigException(
                "Machine config " + file + " has slots out of range at component index " + index
                    + ": " + slots + " (allowed 1.." + MachineConfigLimits.MAX_ITEM_SLOTS + ")"
            );
        }
    }

    static void requireCapacityInRange(long capacity, Path file, int index) {
        if (capacity < 1L || capacity > MachineConfigLimits.MAX_COMPONENT_CAPACITY) {
            throw new MachineConfigException(
                "Machine config " + file + " has capacity out of range at component index " + index
                    + ": " + capacity + " (allowed 1.." + MachineConfigLimits.MAX_COMPONENT_CAPACITY + ")"
            );
        }
    }
}
