package com.brainstorm.tv

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.provider.Settings
import android.view.KeyEvent
import androidx.core.content.FileProvider
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.brainstorm.tv.data.Updates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.IOException
import java.time.Duration

/** Finding, fetching and installing a newer build, with the remote. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-xhdpi", application = QuietApp::class)
class UpdateTest {
    private val compose = createAndroidComposeRule<MainActivity>()

    /** A newer build is waiting before the app is even opened. */
    private val github = object : TestWatcher() {
        override fun starting(description: Description) {
            PretendGitHub.build = if (description.methodName.startsWith("noInternet")) null else 999_999
            forgetFolders()
        }
    }

    /** Each test has its own cache folder, but the file provider remembers the first one it saw. */
    private fun forgetFolders() {
        runCatching {
            val cache = FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }
            (cache.get(null) as MutableMap<*, *>).clear()
        }
    }

    @get:Rule val rules: TestRule = RuleChain.outerRule(github).around(compose)

    private val model: AppModel get() = compose.activity.model

    private fun pass(ms: Long = 700) {
        val looper = shadowOf(Looper.getMainLooper())
        looper.idle()
        var left = ms
        while (left > 0) {
            compose.mainClock.advanceTimeBy(50)
            looper.idleFor(Duration.ofMillis(50))
            left -= 50
        }
    }

    private fun press(code: Int) {
        compose.runOnUiThread {
            compose.activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
            compose.activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        }
        pass()
    }

    private fun ok() = press(KeyEvent.KEYCODE_DPAD_CENTER)

    private fun selectedSays(text: String): Boolean =
        compose.onAllNodes(isFocused() and (hasText(text, substring = true) or hasAnyDescendant(hasText(text, substring = true))))
            .fetchSemanticsNodes().isNotEmpty()

    private fun assertOn(text: String) = assertTrue("Expected '$text' to be selected (${model.screen})", selectedSays(text))

    private fun moveTo(text: String, code: Int) {
        var steps = 0
        while (!selectedSays(text) && steps++ < 10) press(code)
        assertOn(text)
    }

    private fun picture(name: String) {
        compose.runOnUiThread {
            val view = compose.activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            val dir = File("build/screens").apply { mkdirs() }
            File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun begin() {
        compose.mainClock.autoAdvance = false
        pass(1000)
    }

    @Test
    fun aNewerBuildIsOfferedFetchedAndHandedToTheBox() {
        begin()
        picture("update-home")
        assertFalse("The update button must never be selected by itself", selectedSays("Update available"))
        moveTo("Update available", KeyEvent.KEYCODE_DPAD_DOWN)
        ok()
        assertEquals(Screen.Update, model.screen)
        picture("update-available")
        assertOn("Download and install")

        // The box does not let Brainstorm install anything yet, so it asks for that first.
        val packages = shadowOf(compose.activity.packageManager)
        packages.setCanRequestPackageInstalls(false)
        ok()
        pass()
        val asked = model.updating.state as UpdateState.Ready
        assertTrue(asked.allow)
        assertEquals(PretendGitHub.apk.size.toLong(), asked.file.length())
        assertEquals(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, shadowOf(compose.activity.application).nextStartedActivity.action)
        picture("update-permission")
        assertOn("Install")

        packages.setCanRequestPackageInstalls(true)
        ok()
        val installer = shadowOf(compose.activity.application).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, installer.action)
        assertEquals("application/vnd.android.package-archive", installer.type)
        assertEquals("content", installer.data?.scheme)
        assertFalse((model.updating.state as UpdateState.Ready).allow)
        picture("update-ready")
    }

    @Test
    fun aDownloadThatStopsShortIsNeverInstalled() {
        begin()
        moveTo("Update available", KeyEvent.KEYCODE_DPAD_DOWN)
        ok()
        PretendGitHub.arrives = 1000
        ok()
        pass()
        assertTrue(model.updating.state is UpdateState.Failed)
        assertEquals(null, shadowOf(compose.activity.application).nextStartedActivity)
        picture("update-failed")
        assertOn("Try again")

        PretendGitHub.arrives = PretendGitHub.apk.size
        shadowOf(compose.activity.packageManager).setCanRequestPackageInstalls(true)
        ok()
        pass()
        assertTrue(model.updating.state is UpdateState.Ready)
    }

    @Test
    fun noInternetSaysNothingUntilSomeoneAsks() {
        begin()
        assertEquals(UpdateState.Idle, model.updating.state)
        moveTo("Settings", KeyEvent.KEYCODE_DPAD_DOWN)
        ok()
        assertEquals(Screen.Options, model.screen)
        repeat(18) { press(KeyEvent.KEYCODE_DPAD_DOWN) }
        moveTo("Check for updates", KeyEvent.KEYCODE_DPAD_RIGHT)
        ok()
        assertEquals(Screen.Update, model.screen)
        assertTrue(model.updating.state is UpdateState.Failed)
        picture("update-offline")
        assertOn("Try again")

        // The connection comes back and the same button finds nothing newer.
        PretendGitHub.build = 0
        ok()
        assertEquals(UpdateState.UpToDate, model.updating.state)
        assertOn("Back")
    }

    /** The screens this version changed, with Larger text on, which is where things run out of room. */
    @Test
    fun largerTextStillFitsAndTheLastButtonsAreNotCutOff() {
        begin()
        compose.runOnUiThread { model.update(model.settings.copy(largeText = true)) }
        pass()
        picture("large-home")
        moveTo("Settings", KeyEvent.KEYCODE_DPAD_DOWN)
        ok()
        repeat(18) { press(KeyEvent.KEYCODE_DPAD_DOWN) }
        repeat(2) { press(KeyEvent.KEYCODE_DPAD_LEFT) }
        for (label in listOf("Forget asked questions", "About and questions", "Check for updates")) {
            moveTo(label, KeyEvent.KEYCODE_DPAD_RIGHT)
            val button = compose.onNode(isFocused()).fetchSemanticsNode()
            assertTrue("'$label' is cut off", button.boundsInRoot.height >= button.size.height - 0.5f)
        }
        picture("large-settings-end")
        moveTo("About", KeyEvent.KEYCODE_DPAD_LEFT)
        ok()
        picture("large-about")
        assertOn("Back")
        ok()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        pass()
        assertEquals(Screen.Home, model.screen)
        moveTo("Update available", KeyEvent.KEYCODE_DPAD_DOWN)
        ok()
        picture("large-update")
        assertOn("Download and install")
    }

    @Test
    fun onlyBrainstormsOwnDownloadsAreAccepted() {
        val release = Updates.read(PretendGitHub.release(12))
        assertEquals(12, release.build)
        assertEquals("0.9.0", release.version)
        assertEquals(listOf("Thousands more questions.", "Updates from inside the game."), release.notes)
        assertTrue(runCatching { Updates.read(PretendGitHub.release(12, "https://example.com/brainstorm.apk")) }.exceptionOrNull() is IOException)
    }
}
