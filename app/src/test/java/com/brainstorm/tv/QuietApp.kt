package com.brainstorm.tv

import android.app.Application
import com.brainstorm.tv.data.Fetcher
import com.brainstorm.tv.data.Updates
import java.io.ByteArrayInputStream
import java.io.IOException
import java.net.UnknownHostException
import java.util.concurrent.Executor

/** Stands in for GitHub, so that no test ever touches the internet. */
object PretendGitHub {
    val apk = ByteArray(300_000) { (it % 251).toByte() }

    /** The build on offer, or null for no internet at all. */
    var build: Int? = null
    /** How many of the APK's bytes arrive. */
    var arrives = apk.size

    fun release(number: Int, url: String = "https://github.com/jsbccy7mks-art/brainstorm/releases/download/build-$number/brainstorm.apk") =
        """{"tag_name":"build-$number","body":"## 0.9.0\n\n- **Thousands** more questions.\n- Updates from inside the game.",
            "assets":[{"name":"notes.txt","size":3},{"name":"brainstorm.apk","size":${apk.size},"browser_download_url":"$url"}]}"""

    fun open(address: String) = when {
        build == null -> throw UnknownHostException("api.github.com")
        address.startsWith("https://api.github.com/") -> ByteArrayInputStream(release(build!!).toByteArray())
        address.endsWith("/brainstorm.apk") -> ByteArrayInputStream(apk.copyOf(arrives))
        else -> throw IOException("Unexpected address $address")
    }
}

/** The app as tests start it: updates come from [PretendGitHub], and at once. */
class QuietApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Runs before each test's own rules, so one test's pretend release never leaks into the next.
        PretendGitHub.build = null
        PretendGitHub.arrives = PretendGitHub.apk.size
        Updates.fetcher = Fetcher(PretendGitHub::open)
        Updates.worker = Executor { it.run() }
    }
}
