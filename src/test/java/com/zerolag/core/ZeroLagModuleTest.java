package com.zerolag.core;

import com.zerolag.config.ZeroLagClientConfig;
import com.zerolag.config.ZeroLagCommonConfig;
import com.zerolag.mixin.MixinStatusTracker;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ZeroLagModuleTest {

    @Test
    void moduleCatalogContainsAllNineUniqueModulesWithValidDefaults() {
        ZeroLagModule[] modules = ZeroLagModule.values();
        assertEquals(9, modules.length);

        Set<String> ids = new HashSet<>();
        int commonCount = 0;
        int clientCount = 0;
        for (ZeroLagModule module : modules) {
            assertTrue(ids.add(module.id()), "Duplicate module id: " + module.id());
            assertNotNull(module.displayName());
            assertTrue(module.isMasterEnabled());
            assertTrue(module.isModuleConfigEnabled());
            assertTrue(module.isCompatibilityModeEnabled());
            if (module.side() == ZeroLagModule.ModuleSide.COMMON) {
                commonCount++;
            } else {
                clientCount++;
            }
        }
        assertEquals(6, commonCount);
        assertEquals(3, clientCount);
        assertTrue(ZeroLagCommonConfig.Cache.resolvedAsyncWorkerThreads() >= 1);
        assertTrue(ZeroLagClientConfig.Cache.cullingRaytraceThreads >= 1);
        assertNotNull(MixinStatusTracker.getAppliedMixins());
    }
}
