package uk.titanejstudios.tileanderror

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.webkit.JavascriptInterface
import android.widget.Toast
import androidx.webkit.WebViewCompat

/** What the game can ask the phone to do. The page sees it as `window.TileApp`. */
class GameBridge(private val activity: MainActivity, private val updater: Updater) {

    private val progress = Progress.prefs(activity)

    private val vibrator: Vibrator =
        if (Build.VERSION.SDK_INT >= 31) {
            (activity.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            activity.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }

    /** Keeps a copy of the progress and settings where Google's backup can include it. */
    @JavascriptInterface
    fun save(key: String, json: String) {
        if (key in Progress.KEYS) progress.edit().putString(key, json).apply()
    }

    @JavascriptInterface
    fun load(key: String): String = if (key in Progress.KEYS) progress.getString(key, "") ?: "" else ""

    @JavascriptInterface
    fun buzz(kind: String) {
        if (!vibrator.hasVibrator()) return
        val effect = if (Build.VERSION.SDK_INT >= 29) {
            VibrationEffect.createPredefined(
                when (kind) {
                    "big" -> VibrationEffect.EFFECT_DOUBLE_CLICK
                    "no" -> VibrationEffect.EFFECT_TICK
                    else -> VibrationEffect.EFFECT_CLICK
                }
            )
        } else {
            VibrationEffect.createOneShot(if (kind == "big") 60L else 18L, VibrationEffect.DEFAULT_AMPLITUDE)
        }
        vibrator.vibrate(effect)
    }

    @JavascriptInterface
    fun copy(text: String) = activity.runOnUiThread {
        val clipboard = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Tile & Error", text))
    }

    @JavascriptInterface
    fun share(text: String) = activity.runOnUiThread {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        activity.startActivity(Intent.createChooser(send, null))
    }

    /** The reminder's time ("19:00"), or "" when it is off or notifications are blocked. */
    @JavascriptInterface
    fun reminder(): String = if (Reminder.allowed(activity)) Reminder.time(activity) else ""

    @JavascriptInterface
    fun setReminder(time: String) = activity.runOnUiThread { activity.setReminder(time) }

    @JavascriptInterface
    fun version(): String = BuildConfig.VERSION_NAME

    @JavascriptInterface
    fun canUpdate(): Boolean = updater.supported

    @JavascriptInterface
    fun checkUpdate() = updater.check()

    @JavascriptInterface
    fun startUpdate() = updater.install()

    /** Opens an email to the studio with the useful details filled in. Nothing is sent until the player sends it. */
    @JavascriptInterface
    fun report() = activity.runOnUiThread {
        val webView = WebViewCompat.getCurrentWebViewPackage(activity)?.versionName ?: "unknown"
        val details = "\n\n\nWhat happened, and which board were you on?\n\n\n---\n" +
            "Tile & Error ${BuildConfig.VERSION_NAME} (${BuildConfig.FLAVOR})\n" +
            "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}, WebView $webView"
        val uri = "mailto:Titanejstudios@proton.com?subject=" + Uri.encode("Tile & Error: a problem") + "&body=" + Uri.encode(details.trimStart())
        try {
            activity.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse(uri)))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(activity, R.string.no_email, Toast.LENGTH_LONG).show()
        }
    }

    @JavascriptInterface
    fun tint(rgb: Int) = activity.runOnUiThread { activity.tint(rgb or 0xFF000000.toInt()) }
}
