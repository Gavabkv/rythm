package com.example.pulse.glue

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.pulse.update.ReleaseInfo
import com.example.pulse.update.UpdateController
import com.example.pulse.update.UpdateState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpdateControllerGlueTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun fakeInfo(tag: String = "v99.0") = ReleaseInfo(
        tagName = tag,
        versionName = tag.removePrefix("v"),
        notes = "notes",
        apkUrl = "https://example.com/app-release.apk",
        apkName = "app-release.apk",
        sizeBytes = 4
    )

    private fun controller(
        latest: ReleaseInfo?,
        downloadOk: Boolean = true
    ) = UpdateController(
        context,
        fetchLatest = { latest },
        downloadApk = { _, dest, onProgress ->
            dest.parentFile?.mkdirs()
            dest.writeBytes(byteArrayOf(1, 2, 3, 4))
            onProgress(1f)
            downloadOk
        },
        debuggableOverride = false
    )

    @Test
    fun newerReleaseBecomesAvailableAndDismissalSticks() = runBlocking {
        val controller = controller(fakeInfo())
        controller.checkOnLaunch()
        val available = controller.state.value as UpdateState.Available
        assertEquals("v99.0", available.info.tagName)

        controller.dismiss(available.info)
        assertEquals(UpdateState.Idle, controller.state.value)

        // Та же версия больше не предлагается.
        controller.checkOnLaunch()
        assertEquals(UpdateState.Idle, controller.state.value)
    }

    @Test
    fun downloadSuccessGoesToDownloadedAndFailureToFailed() = runBlocking {
        val ok = controller(fakeInfo("v99.1"))
        ok.download(fakeInfo("v99.1"))
        val downloaded = ok.state.value as UpdateState.Downloaded
        assertTrue(downloaded.file.isFile)
        assertEquals(4L, downloaded.file.length())

        val failing = controller(fakeInfo("v99.2"), downloadOk = false)
        failing.download(fakeInfo("v99.2"))
        assertEquals(UpdateState.Failed, failing.state.value)
        failing.acknowledgeFailure()
        assertEquals(UpdateState.Idle, failing.state.value)
    }

    @Test
    fun noNewerReleaseStaysIdle() = runBlocking {
        val controller = controller(fakeInfo(tag = "v0.1"))
        controller.checkOnLaunch()
        assertEquals(UpdateState.Idle, controller.state.value)
    }

    @Test
    fun cachedDownloadIsOfferedAsDownloaded() = runBlocking {
        val info = fakeInfo("v99.3")
        val first = controller(info)
        first.download(info)
        assertTrue(first.state.value is UpdateState.Downloaded)
        // Новый контроллер (перезапуск приложения) видит скачанный файл.
        val second = controller(info)
        second.checkOnLaunch()
        assertTrue(second.state.value is UpdateState.Downloaded)
        assertTrue((second.state.value as UpdateState.Downloaded).file.isFile)
    }
}
