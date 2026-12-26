package uk.titanejstudios.tileanderror

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.webkit.JavascriptInterface

/** What the game can ask the phone to do. The page sees it as `window.TileApp`. */
class GameBridge(private val activity: MainActivity) {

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
    fun tint(rgb: Int) = activity.runOnUiThread { activity.tint(rgb or 0xFF000000.toInt()) }
}
