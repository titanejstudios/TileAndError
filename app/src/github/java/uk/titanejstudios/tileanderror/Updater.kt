package uk.titanejstudios.tileanderror

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.concurrent.thread

/**
 * Looks for a newer release on GitHub, at most once a day, and installs it if the player says yes.
 * This is the only thing in the app that uses the internet.
 *
 * An update must come from this repo's releases, match the checksum GitHub lists, be this same app
 * and be signed with the same key. Android checks the signature again and asks the player to confirm.
 */
class Updater(private val activity: MainActivity) {

    class Release(val version: String, val notes: String, val url: String, val size: Long, val sha256: String?)

    /** Where releases come from. The tests swap this for files on the phone. */
    interface Source {
        fun latest(): String
        fun open(url: String): InputStream
    }

    val supported: Boolean get() = enabled

    private val prefs = activity.getSharedPreferences("updates", Context.MODE_PRIVATE)
    @Volatile private var found: Release? = null
    @Volatile private var busy = false

    /** Android reports here how the installation is going, first asking for the player's confirmation. */
    private val status = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
                PackageInstaller.STATUS_PENDING_USER_ACTION ->
                    IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                        ?.let { activity.startActivity(it) }
                PackageInstaller.STATUS_SUCCESS -> Unit
                PackageInstaller.STATUS_FAILURE_ABORTED -> tell("error", notes = "The update was cancelled.")
                else -> {
                    Log.e(TAG, "Install failed: ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
                    tell("error", notes = "Android could not install the update.")
                }
            }
        }
    }

    init {
        ContextCompat.registerReceiver(activity, status, IntentFilter(action()), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    fun close() = activity.unregisterReceiver(status)

    /** Called when the game opens. Quiet if there is nothing new or no connection. */
    fun checkDaily() {
        if (!enabled) return
        val now = System.currentTimeMillis()
        val last = prefs.getLong("checked", 0)
        if (now - last in 0 until DAY) {
            // Already looked today: remember what was found without going online again.
            prefs.getString("release", null)?.let { json -> runCatching { parse(json) }.getOrNull()?.let(::offer) }
        } else {
            check()
        }
    }

    fun check() {
        if (!enabled || busy) return
        busy = true
        thread(name = "update check") {
            try {
                val json = source.latest()
                val release = parse(json)
                prefs.edit().putLong("checked", System.currentTimeMillis()).putString("release", json).apply()
                if (release == null || !offer(release)) tell("none")
            } catch (e: Exception) {
                Log.i(TAG, "Update check: $e")
                tell("failed")
            } finally {
                busy = false
            }
        }
    }

    private fun offer(release: Release): Boolean {
        if (code(release.version) <= code(BuildConfig.VERSION_NAME)) return false
        found = release
        tell("available", release.version, release.notes)
        return true
    }

    fun install() {
        val release = found ?: return
        if (busy) return
        busy = true
        thread(name = "update download") {
            val apk = File(activity.cacheDir, "update.apk")
            try {
                download(release, apk)
                verify(apk)
                tell("installing")
                handOver(apk)
            } catch (e: Exception) {
                Log.e(TAG, "Update: $e")
                tell("error", notes = if (e is Refused) e.message!! else "The download did not finish. Are you online?")
            } finally {
                apk.delete()
                busy = false
            }
        }
    }

    private class Refused(message: String) : Exception(message)

    private fun download(release: Release, apk: File) {
        val hash = MessageDigest.getInstance("SHA-256")
        var done = 0L
        var shown = -1
        source.open(release.url).use { input ->
            apk.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    output.write(buffer, 0, n)
                    hash.update(buffer, 0, n)
                    done += n
                    if (done > MOST_BYTES) throw Refused("The download was not what was expected.")
                    val percent = if (release.size > 0) (done * 100 / release.size).toInt().coerceAtMost(100) else 0
                    if (percent != shown) {
                        shown = percent
                        tell("progress", percent.toString())
                    }
                }
            }
        }
        val sum = hash.digest().joinToString("") { "%02x".format(it) }
        if (release.sha256 != null && !release.sha256.equals(sum, ignoreCase = true)) {
            throw Refused("The download was damaged, so it was not installed.")
        }
    }

    private fun verify(apk: File) {
        val pm = activity.packageManager
        @Suppress("DEPRECATION")
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val theirs = pm.getPackageArchiveInfo(apk.path, flags) ?: throw Refused("The download was damaged, so it was not installed.")
        val ours = pm.getPackageInfo(activity.packageName, flags)
        if (theirs.packageName != ours.packageName) throw Refused("The download was not this app, so it was not installed.")
        val a = signers(theirs)
        if (a.isNotEmpty() && a != signers(ours)) {
            throw Refused("This update has a different signature. Copy your code from Menu > Backup, uninstall, then install the new version from GitHub.")
        }
    }

    private fun signers(info: PackageInfo): Set<String> {
        val list = if (Build.VERSION.SDK_INT >= 28) {
            info.signingInfo?.apkContentsSigners
        } else {
            @Suppress("DEPRECATION")
            info.signatures
        }
        return list.orEmpty().map { it.toCharsString() }.toSet()
    }

    private fun handOver(apk: File) {
        val installer = activity.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(activity.packageName)
        params.setSize(apk.length())
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("update", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            // Android fills in the result, so this has to be changeable. It can only come back to this app.
            val mutable = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            val back = PendingIntent.getBroadcast(
                activity, id, Intent(action()).setPackage(activity.packageName), PendingIntent.FLAG_UPDATE_CURRENT or mutable
            )
            session.commit(back.intentSender)
        }
    }

    private fun tell(state: String, version: String = "", notes: String = "") {
        val args = listOf(state, version, notes).joinToString(",") { JSONObject.quote(it) }
        activity.runOnUiThread { activity.run("window.appUpdate&&appUpdate($args)") }
    }

    private fun action() = "${activity.packageName}.UPDATE_STATUS"

    companion object {
        private const val TAG = MainActivity.TAG
        private const val DAY = 20 * 60 * 60 * 1000L
        private const val MOST_BYTES = 100L * 1024 * 1024
        private const val REPO = "titanejstudios/TileAndError"

        /** Test builds have a different key and name, so they leave updates alone. */
        var enabled = !BuildConfig.DEBUG
        var source: Source = GitHub
        var downloads = "https://github.com/$REPO/releases/download/"

        fun code(version: String): Int {
            val p = version.removePrefix("v").split('.', '-').mapNotNull { it.toIntOrNull() } + listOf(0, 0, 0)
            return p[0] * 10000 + p[1] * 100 + p[2]
        }

        /** Reads GitHub's answer. Null if the release has no APK yet, or one from anywhere else. */
        fun parse(json: String): Release? {
            val release = JSONObject(json)
            val assets = release.getJSONArray("assets")
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                val url = asset.getString("browser_download_url")
                if (!url.endsWith(".apk") || !url.startsWith(downloads)) continue
                val notes = release.optString("body").replace(Regex("(?m)^#+ *|\\*\\*|\r"), "").replace(Regex("(?m)^[-*] "), "• ").trim()
                return Release(
                    release.getString("tag_name").removePrefix("v"),
                    if (notes.length > 900) notes.take(900) + "…" else notes,
                    url,
                    asset.optLong("size"),
                    asset.optString("digest").takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")
                )
            }
            return null
        }
    }

    private object GitHub : Source {
        override fun latest(): String =
            connect("https://api.github.com/repos/$REPO/releases/latest").inputStream.bufferedReader().use { it.readText() }

        override fun open(url: String): InputStream = connect(url).inputStream

        private fun connect(url: String): HttpURLConnection {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 10_000
            c.readTimeout = 20_000
            c.setRequestProperty("User-Agent", "TileAndError/${BuildConfig.VERSION_NAME}")
            if (c.responseCode != 200) throw IOException("GitHub answered ${c.responseCode}")
            return c
        }
    }
}
