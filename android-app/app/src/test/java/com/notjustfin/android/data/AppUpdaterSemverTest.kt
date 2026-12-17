package com.notjustfin.android.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterSemverTest {

    @Test
    fun newerMajorMinorAndPatchVersionsReturnTrue() {
        assertTrue(AppUpdater.isNewerVersion("2.0.0", "1.9.9"))
        assertTrue(AppUpdater.isNewerVersion("1.4.0", "1.3.9"))
        assertTrue(AppUpdater.isNewerVersion("1.3.1", "1.3.0"))
        assertTrue(AppUpdater.isNewerVersion("1.10.0", "1.9.0"))
    }

    @Test
    fun equalAndOlderVersionsReturnFalse() {
        assertFalse(AppUpdater.isNewerVersion("1.4.0", "1.4.0"))
        assertFalse(AppUpdater.isNewerVersion("1.3.9", "1.4.0"))
        assertFalse(AppUpdater.isNewerVersion("0.9.9", "1.0.0"))
        assertFalse(AppUpdater.isNewerVersion("1.4.0", "1.4.1"))
    }

    @Test
    fun handlesPrefixesPrereleaseSuffixesWhitespaceAndShortVersions() {
        assertTrue(AppUpdater.isNewerVersion("v1.5.0", "1.4.0"))
        assertTrue(AppUpdater.isNewerVersion("  V2.1.0  ", " 2.0.5 "))
        assertFalse(AppUpdater.isNewerVersion("V1.4.0", "v1.4.0"))

        assertTrue(AppUpdater.isNewerVersion("1.5.0-beta.1", "1.4.9"))
        assertFalse(AppUpdater.isNewerVersion("1.4.0-rc1", "1.4.0"))

        assertTrue(AppUpdater.isNewerVersion("1.2.1", "1.2"))
        assertFalse(AppUpdater.isNewerVersion("1.2", "1.2.0"))
    }

    @Test
    fun updateDownloadUrlAllowlistTargetsNotJustFinRepo() {
        assertTrue(
            AppUpdater.isAllowedDownloadUrl(
                "https://github.com/MGS1994/NotJustFin/releases/download/v1.0.0/NotJustFin-v1.0.0.apk"
            )
        )
        assertFalse(
            AppUpdater.isAllowedDownloadUrl(
                "https://github.com/MGS1994/Reelfin/releases/download/v1.0.0/ReelFin-v1.0.0.apk"
            )
        )
        assertFalse(
            AppUpdater.isAllowedDownloadUrl("https://evil.example.com/NotJustFin-v1.0.0.apk")
        )
    }
}
