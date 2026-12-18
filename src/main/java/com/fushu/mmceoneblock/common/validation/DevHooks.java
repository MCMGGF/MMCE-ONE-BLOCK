package com.fushu.mmceoneblock.common.validation;

import com.fushu.mmceoneblock.MMCEOneBlock;

import java.lang.reflect.Method;

/**
 * Loads the dev-only validation harnesses if they happen to be on the classpath.
 *
 * <p>The harnesses live in the {@code devtools} source set so they never ship inside the
 * published jar. Production code therefore cannot reference them directly; it looks them
 * up reflectively and silently does nothing when they are absent, which is the normal
 * case for players.</p>
 */
public final class DevHooks {
    private static final String[] HARNESSES = {
        "com.fushu.mmceoneblock.common.validation.DevValidationRunner",
        "com.fushu.mmceoneblock.client.ClientGuiValidationRunner"
    };

    private DevHooks() {
    }

    /** Invokes {@code registerIfEnabled()} on the common-side harness, when present. */
    public static void registerCommonHarness() {
        invokeRegisterIfEnabled(HARNESSES[0]);
    }

    /** Invokes {@code registerIfEnabled()} on the client-side harness, when present. */
    public static void registerClientHarness() {
        invokeRegisterIfEnabled(HARNESSES[1]);
    }

    private static void invokeRegisterIfEnabled(String className) {
        Class<?> harness;
        try {
            harness = Class.forName(className);
        } catch (ClassNotFoundException absent) {
            // Expected in production: the devtools source set is not packaged.
            return;
        }
        try {
            Method register = harness.getDeclaredMethod("registerIfEnabled");
            register.invoke(null);
        } catch (ReflectiveOperationException ex) {
            MMCEOneBlock.log.error("Found dev validation harness {} but could not register it", className, ex);
        }
    }
}
