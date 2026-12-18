package com.fushu.mmceoneblock.common.config;

/** Hard limits applied to every machine config, independent of which field is being read. */
final class MachineConfigLimits {
    /** Refuse absurdly large config files before handing them to the JSON parser. */
    static final long MAX_CONFIG_BYTES = 1024L * 1024L;
    static final int MAX_ITEM_SLOTS = 4096;
    /** Fluid/gas/energy capacities are stored as long but must survive the int-based Forge APIs. */
    static final long MAX_COMPONENT_CAPACITY = Integer.MAX_VALUE;
    /** Path segment of a ResourceLocation: lowercase, no namespace separator. */
    static final String RESOURCE_PATH_PATTERN = "[a-z0-9/._-]+";

    private MachineConfigLimits() {
    }
}
