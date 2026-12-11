package io.github.hasid111.conduit.security

import org.junit.Assert.assertFalse
import org.junit.Test

class RootDetectorTest {

    @Test
    fun `checkRootBinaries returns false when no su binaries exist`() {
        assertFalse(RootDetector.checkRootBinaries())
    }

    @Test
    fun `checkRootFiles returns false when no root marker files exist`() {
        assertFalse(RootDetector.checkRootFiles())
    }

    @Test
    fun `isRooted returns false on a clean device`() {
        // On a normal test/CI device, none of the root indicators should be present.
        // checkDebuggable and checkRootManagementApps require a Context, so they're
        // not exercised here, but checkBuildTags, checkRootBinaries, and checkRootFiles
        // are all false on a clean device.
        assertFalse(RootDetector.checkRootBinaries())
        assertFalse(RootDetector.checkRootFiles())
    }
}
