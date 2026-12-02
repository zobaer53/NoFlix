package com.zobaer53.zedmovies.data.update

import com.zobaer53.zedmovies.domain.model.update.AppRelease
import com.zobaer53.zedmovies.domain.model.update.AppUpdateState
import com.zobaer53.zedmovies.domain.model.update.AppVersion
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * The download's cache and the check's state transition: a finished APK for the release means
 * "ready to install" straight away, anything else means "available".
 */
class UpdateCacheTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var directory: File
    private lateinit var cache: UpdateCache
    private lateinit var release: AppRelease

    @Before
    fun setUp() {
        directory = temporaryFolder.newFolder(UpdateCache.DIRECTORY_NAME)
        cache = UpdateCache(directory)
        release = release("3.0.8", assetSize = 12)
    }

    @Test
    fun `the apk is named after the version`() {
        assertEquals(File(directory, "NoFlix-3.0.8.apk"), cache.apkFile(release))
        assertEquals(File(directory, "NoFlix-3.0.8.apk.tmp"), cache.tempFile(release))
    }

    @Test
    fun `nothing is cached before a download, so the update is available`() {
        assertNull(cache.cachedApk(release))
        assertEquals(AppUpdateState.Available(release), updateStateFor(release, cache))
    }

    @Test
    fun `a finished apk of the expected size is ready to install`() {
        cache.apkFile(release).writeBytes(ByteArray(12))

        assertEquals(cache.apkFile(release), cache.cachedApk(release))
        assertEquals(
            AppUpdateState.ReadyToInstall(release, cache.apkFile(release)),
            updateStateFor(release, cache)
        )
    }

    @Test
    fun `an apk of the wrong size is not trusted`() {
        cache.apkFile(release).writeBytes(ByteArray(11))

        assertNull(cache.cachedApk(release))
        assertEquals(AppUpdateState.Available(release), updateStateFor(release, cache))
    }

    @Test
    fun `an empty apk is never trusted`() {
        val unknownSize = release("3.0.8", assetSize = 0)
        cache.apkFile(unknownSize).writeBytes(ByteArray(0))

        assertNull(cache.cachedApk(unknownSize))
    }

    @Test
    fun `an apk is accepted when GitHub reports no size`() {
        val unknownSize = release("3.0.8", assetSize = 0)
        cache.apkFile(unknownSize).writeBytes(ByteArray(42))

        assertEquals(cache.apkFile(unknownSize), cache.cachedApk(unknownSize))
    }

    @Test
    fun `a newer apk does not match an older release`() {
        val newer = release("3.0.9", assetSize = 12)
        cache.apkFile(newer).writeBytes(ByteArray(12))

        assertNull(cache.cachedApk(release))
    }

    @Test
    fun `a check that finds nothing newer is up to date`() {
        assertEquals(AppUpdateState.UpToDate, updateStateFor(null, cache))
    }

    @Test
    fun `promoting moves the partial file into place`() {
        val temp = cache.tempFile(release)
        temp.writeBytes(ByteArray(5))

        val apk = cache.promote(release, temp)

        assertEquals(cache.apkFile(release), apk)
        assertTrue(apk.isFile)
        assertEquals(5L, apk.length())
        assertFalse(temp.exists())
    }

    @Test
    fun `cleanup keeps the current release's files and deletes the rest`() {
        val older = release("3.0.7", assetSize = 3)
        cache.apkFile(older).writeBytes(ByteArray(3))
        val orphanTemp = File(directory, "NoFlix-3.0.6.apk.tmp")
        orphanTemp.writeBytes(ByteArray(1))
        cache.apkFile(release).writeBytes(ByteArray(12))

        cache.cleanup(release)

        assertFalse(cache.apkFile(older).exists())
        assertFalse(orphanTemp.exists())
        assertTrue(cache.apkFile(release).exists())
    }

    @Test
    fun `cleanup without a release empties the directory`() {
        cache.apkFile(release).writeBytes(ByteArray(12))

        cache.cleanup(null)

        assertEquals(0, directory.listFiles()?.size ?: 0)
    }

    @Test
    fun `preparing a download creates the directory and drops earlier files`() {
        directory.deleteRecursively()
        assertFalse(directory.exists())
        val older = release("3.0.7", assetSize = 3)
        cache.prepareDownload(older)
        cache.apkFile(older).writeBytes(ByteArray(3))
        cache.tempFile(older).writeBytes(ByteArray(1))

        cache.prepareDownload(release)

        assertTrue(directory.isDirectory)
        assertFalse(cache.apkFile(older).exists())
        assertFalse(cache.tempFile(older).exists())
        // A leftover file under the current name is incomplete: the download starts over.
        assertFalse(cache.apkFile(release).exists())
        assertFalse(cache.tempFile(release).exists())
    }

    private fun release(version: String, assetSize: Long) = AppRelease(
        version = AppVersion.parse(version)!!,
        tagName = version,
        name = "NoFlix $version",
        body = "",
        htmlUrl = "",
        assetUrl = "https://example.com/NoFlix.apk",
        assetSize = assetSize
    )
}
