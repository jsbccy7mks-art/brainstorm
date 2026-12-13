package com.brainstorm.tv.data

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.UnknownHostException
import java.util.concurrent.Executor
import java.util.concurrent.Executors

/** A published build. [build] is also its Android version code. */
data class Release(val build: Int, val version: String, val apkUrl: String, val sizeBytes: Long, val notes: List<String>)

/** Where releases are read from. Tests put their own in, so that they never touch the internet. */
fun interface Fetcher {
    fun open(url: String): InputStream
}

enum class InstallResult { STARTED, NEEDS_PERMISSION, NO_INSTALLER }

/**
 * Looks at Brainstorm's releases on GitHub, fetches a newer one and hands it to the box to install.
 * It only ever reads: nothing about the players is sent anywhere.
 */
object Updates {
    private const val REPO = "jsbccy7mks-art/brainstorm"
    private const val APK = "brainstorm.apk"
    private const val LATEST = "https://api.github.com/repos/$REPO/releases/latest"
    private const val DOWNLOADS = "https://github.com/$REPO/releases/download/"

    var fetcher: Fetcher = Fetcher(::web)
    var worker: Executor = Executors.newSingleThreadExecutor { Thread(it, "updates").apply { isDaemon = true } }

    private fun web(address: String): InputStream {
        val connection = URL(address).openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 30_000
        connection.setRequestProperty("User-Agent", "Brainstorm-TV")
        if (address == LATEST) connection.setRequestProperty("Accept", "application/vnd.github+json")
        val code = connection.responseCode
        if (code != HttpURLConnection.HTTP_OK) {
            connection.disconnect()
            throw IOException(
                when (code) {
                    404 -> "No release has been published yet."
                    403, 429 -> "GitHub is busy. Try again in an hour."
                    else -> "GitHub answered with error $code. Try again later."
                },
            )
        }
        return connection.inputStream
    }

    fun latest(): Release = read(fetcher.open(LATEST).bufferedReader().use { it.readText() })

    fun read(body: String): Release {
        val json = JSONObject(body)
        val build = json.optString("tag_name").removePrefix("build-").toIntOrNull()
            ?: throw IOException("The newest release is not a Brainstorm build.")
        val assets = json.optJSONArray("assets")
        val apk = (0 until (assets?.length() ?: 0)).map { assets!!.getJSONObject(it) }.firstOrNull { it.optString("name") == APK }
            ?: throw IOException("The newest release has no app attached.")
        val url = apk.optString("browser_download_url")
        if (!url.startsWith(DOWNLOADS)) throw IOException("The download address is not Brainstorm's.")
        val lines = json.optString("body").lines().map { it.trim().replace("**", "") }
        val version = lines.firstOrNull { it.startsWith("## ") }?.removePrefix("## ")?.substringBefore(' ').orEmpty()
        val notes = lines.filter { it.isNotEmpty() && !it.startsWith("#") }.map { it.removePrefix("- ") }
        return Release(build, version.ifEmpty { "build $build" }, url, apk.optLong("size"), notes)
    }

    /** Saves the release in the app's cache. [progress] is told the percentage; [cancelled] stops it. */
    fun download(context: Context, release: Release, cancelled: () -> Boolean, progress: (Int) -> Unit): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val target = File(dir, "brainstorm-${release.build}.apk")
        var done = 0L
        var shown = -1
        fetcher.open(release.apkUrl).use { input ->
            target.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    if (cancelled()) throw IOException("Cancelled")
                    val n = input.read(buffer)
                    if (n < 0) break
                    output.write(buffer, 0, n)
                    done += n
                    val percent = if (release.sizeBytes > 0) (done * 100 / release.sizeBytes).toInt().coerceIn(0, 100) else 0
                    if (percent != shown) {
                        shown = percent
                        progress(percent)
                    }
                }
            }
        }
        // A download that stopped early must never reach the installer.
        if (release.sizeBytes > 0 && done != release.sizeBytes) {
            target.delete()
            throw IOException("The download was cut short.")
        }
        return target
    }

    /** Hands the file to the box, which asks the person to confirm and checks it was signed with the same key. */
    fun install(context: Context, file: File): InstallResult {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            try {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            } catch (e: ActivityNotFoundException) {
                // Some boxes have no shortcut to that page; the screen says where to find it.
            }
            return InstallResult.NEEDS_PERMISSION
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            InstallResult.STARTED
        } catch (e: ActivityNotFoundException) {
            InstallResult.NO_INSTALLER
        }
    }

    /** A message a person can act on, for whatever went wrong. */
    fun explain(error: Throwable): String = when (error) {
        is UnknownHostException -> "Could not reach the internet. Check the box is connected."
        else -> error.message?.takeIf { it.isNotBlank() } ?: "Something went wrong. Try again."
    }
}
