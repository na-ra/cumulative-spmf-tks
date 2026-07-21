package com.cumulativespmftks.export;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class AppInfoTest {

    @Test
    void applicationIdentity_isNonBlank() {
        assertFalse(AppInfo.APPLICATION_NAME.isBlank());
        assertFalse(AppInfo.APPLICATION_VERSION.isBlank());
    }

    @Test
    void gitCommitHash_doesNotThrow_andIsNullOrNonBlank() {
        String hash = AppInfo.gitCommitHash();
        // In this checkout it should usually resolve; either way the call must be safe.
        if (hash != null) {
            assertFalse(hash.isBlank());
            assertNotNull(hash);
        }
    }
}
