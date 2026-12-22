package dev.parcel.installer

import dev.parcel.installer.data.CompatibilityStatus
import dev.parcel.installer.data.InstallActionKind
import dev.parcel.installer.data.InstalledVersionInfo
import dev.parcel.installer.data.SplitCategory
import dev.parcel.installer.data.SplitClassifier
import dev.parcel.installer.data.VersionComparator
import dev.parcel.installer.util.ByteFormatter
import dev.parcel.installer.util.ZipSafety
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ParcelCoreTest {

    @get:Rule
    val tempDir = TemporaryFolder()

    @Test
    fun classifiesBaseAndAbiSplits() {
        val base = SplitClassifier.classify(
            entryName = "base.apk",
            supportedAbis = listOf("arm64-v8a", "armeabi-v7a"),
            deviceDensityDpi = 440,
            deviceLanguage = "en"
        )
        assertEquals(SplitCategory.BASE, base.category)
        assertEquals(CompatibilityStatus.REQUIRED, base.compatibility)
        assertTrue(base.recommended)

        val primaryAbi = SplitClassifier.classify(
            entryName = "split_config.arm64_v8a.apk",
            supportedAbis = listOf("arm64-v8a", "armeabi-v7a"),
            deviceDensityDpi = 440,
            deviceLanguage = "en"
        )
        assertEquals(SplitCategory.ABI, primaryAbi.category)
        assertEquals("arm64-v8a", primaryAbi.qualifier)
        assertEquals(CompatibilityStatus.MATCH, primaryAbi.compatibility)
        assertTrue(primaryAbi.recommended)

        val otherAbi = SplitClassifier.classify(
            entryName = "split_config.x86_64.apk",
            supportedAbis = listOf("arm64-v8a"),
            deviceDensityDpi = 440,
            deviceLanguage = "en"
        )
        assertEquals(SplitCategory.ABI, otherAbi.category)
        assertEquals(CompatibilityStatus.OPTIONAL_OTHER, otherAbi.compatibility)
        assertFalse(otherAbi.recommended)
    }

    @Test
    fun classifiesDensityAndLanguageSplits() {
        val xxhdpi = SplitClassifier.classify(
            entryName = "config.xxhdpi.apk",
            supportedAbis = listOf("arm64-v8a"),
            deviceDensityDpi = 480,
            deviceLanguage = "fr"
        )
        assertEquals(SplitCategory.DENSITY, xxhdpi.category)
        assertTrue(xxhdpi.recommended)

        val mdpi = SplitClassifier.classify(
            entryName = "config.mdpi.apk",
            supportedAbis = listOf("arm64-v8a"),
            deviceDensityDpi = 480,
            deviceLanguage = "fr"
        )
        assertEquals(SplitCategory.DENSITY, mdpi.category)
        assertFalse(mdpi.recommended)

        val fr = SplitClassifier.classify(
            entryName = "split_config.fr.apk",
            supportedAbis = listOf("arm64-v8a"),
            deviceDensityDpi = 480,
            deviceLanguage = "fr"
        )
        assertEquals(SplitCategory.LANGUAGE, fr.category)
        assertEquals(CompatibilityStatus.MATCH, fr.compatibility)
        assertTrue(fr.recommended)

        val enFallback = SplitClassifier.classify(
            entryName = "split_config.en.apk",
            supportedAbis = listOf("arm64-v8a"),
            deviceDensityDpi = 480,
            deviceLanguage = "fr"
        )
        assertEquals(SplitCategory.LANGUAGE, enFallback.category)
        assertTrue(enFallback.recommended)

        val ja = SplitClassifier.classify(
            entryName = "split_config.ja.apk",
            supportedAbis = listOf("arm64-v8a"),
            deviceDensityDpi = 480,
            deviceLanguage = "fr"
        )
        assertEquals(SplitCategory.LANGUAGE, ja.category)
        assertFalse(ja.recommended)
    }

    @Test
    fun detectsZipSlipTraversal() {
        val target = tempDir.newFolder("extract")
        val ok = ZipSafety.safeResolve(target, "splits/base.apk")
        assertTrue(ok.canonicalPath.startsWith(target.canonicalPath + File.separator))

        var threw = false
        try {
            ZipSafety.safeResolve(target, "../../evil.apk")
        } catch (_: IllegalArgumentException) {
            threw = true
        }
        assertTrue("Expected Zip Slip traversal to throw", threw)
    }

    @Test
    fun comparesVersionsCorrectly() {
        assertEquals(InstallActionKind.NEW_INSTALL, VersionComparator.compare(10L, null))
        assertEquals(
            InstallActionKind.UPDATE,
            VersionComparator.compare(20L, InstalledVersionInfo("1.0", 10L))
        )
        assertEquals(
            InstallActionKind.REINSTALL,
            VersionComparator.compare(10L, InstalledVersionInfo("1.0", 10L))
        )
        assertEquals(
            InstallActionKind.DOWNGRADE,
            VersionComparator.compare(5L, InstalledVersionInfo("1.0", 10L))
        )
    }

    @Test
    fun formatsBytesReadable() {
        assertEquals("0 B", ByteFormatter.format(0))
        assertEquals("512 B", ByteFormatter.format(512))
        assertEquals("1.0 KB", ByteFormatter.format(1024))
        assertEquals("2.5 MB", ByteFormatter.format((2.5 * 1024 * 1024).toLong()))
    }
}
