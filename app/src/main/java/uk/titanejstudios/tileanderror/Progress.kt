package uk.titanejstudios.tileanderror

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject
import java.time.LocalDate

/** The saved progress. This is the only file Google's backup copies (res/xml/backup_rules.xml). */
object Progress {
    private val KEYS = Regex("(p\\d+:)?(rec|opt)|people|who")

    /** What the game may keep here: each player's progress ("rec", "p1:rec") and settings, and who is playing. */
    fun keeps(key: String): Boolean = KEYS.matches(key)

    fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences("progress", Context.MODE_PRIVATE)

    /** True if the current player has cleared today's daily board, so there is nothing to remind anyone about. */
    fun dailyDone(context: Context, today: LocalDate = LocalDate.now()): Boolean = runCatching {
        JSONObject(prefs(context).getString(current(context) + "rec", null) ?: return false).getJSONObject("days").has(today.toString())
    }.getOrDefault(false)

    /** The start of the current player's keys: nothing for the first player, "p1:" and so on for others. */
    private fun current(context: Context): String {
        val who = prefs(context).getString("who", null)?.trim()?.toIntOrNull() ?: 0
        return if (who == 0) "" else "p$who:"
    }
}
