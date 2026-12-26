package uk.titanejstudios.tileanderror

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject
import java.time.LocalDate

/** The saved progress. This is the only file Google's backup copies (res/xml/backup_rules.xml). */
object Progress {
    val KEYS = setOf("rec", "opt")

    fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences("progress", Context.MODE_PRIVATE)

    /** True if today's daily board has been cleared, so there is nothing to remind anyone about. */
    fun dailyDone(context: Context, today: LocalDate = LocalDate.now()): Boolean = runCatching {
        JSONObject(prefs(context).getString("rec", null) ?: return false).getJSONObject("days").has(today.toString())
    }.getOrDefault(false)
}
