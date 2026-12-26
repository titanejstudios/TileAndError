package uk.titanejstudios.tileanderror

import android.graphics.Bitmap
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Plays the real app on a virtual phone. */
@RunWith(AndroidJUnit4::class)
class GameTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private lateinit var app: ActivityScenario<MainActivity>

    @Before
    fun start() {
        MainActivity.pageErrors.clear()
        Progress.prefs(context).edit().clear().commit()
        app = ActivityScenario.launch(MainActivity::class.java)
        waitFor("the game to load", "location.href.startsWith('https')&&!!window.appBack&&document.readyState==='complete'")
        Progress.prefs(context).edit().clear().commit()
        reloadEmpty()
    }

    @After
    fun stop() {
        app.close()
        assertEquals("script errors", emptyList<String>(), MainActivity.pageErrors.toList())
    }

    @Test
    fun playsABoardAndRestoresProgress() {
        waitFor("the lesson", "!document.querySelector('#tip').hidden&&document.querySelector('#left').innerText==='Lesson'")
        assertEquals("true", js("document.fonts.check('20px Marcellus')&&document.fonts.check('700 20px \"Noto Serif TC\"','\u842c')"))
        picture("1-lesson")
        js("document.querySelector('#tip button').click()")
        waitFor("Play level 1", "document.querySelector('#name').textContent==='Level 1'")
        js("document.querySelector('#tip button').click()")
        js("document.querySelector('#boards').click()")
        js("document.querySelector('[data-open=j-1]').click()")
        waitFor("board 1", "document.querySelector('#name').innerText.includes('First Light')")
        js("document.querySelector('#tip button').click()")
        Thread.sleep(500)
        picture("2-board")

        assertEquals("traditional rules have no undo or shuffle", "true", js("document.querySelector('#undo').hidden&&document.querySelector('#shuffle').hidden"))

        // Clear the board with hints, as a player would.
        val end = System.currentTimeMillis() + 120_000
        while (js("document.querySelector('#end').open") != "true") {
            assertTrue("board 1 was not cleared in time", System.currentTimeMillis() < end)
            js(
                "(()=>{const f=[...document.querySelectorAll('#bar button')].find(b=>b.textContent==='Finish');" +
                    "if(f)return f.click();document.querySelector('#hint').click();" +
                    "document.querySelectorAll('.hint').forEach(e=>e.click())})()"
            )
            Thread.sleep(700)
        }
        Thread.sleep(2500)
        picture("3-cleared")
        assertTrue("progress copied for backup", Progress.prefs(context).getString("rec", "")!!.contains("\"j\":{\"1\":"))

        // A new phone: the web page's own storage is empty, but the backed-up copy is there.
        reloadEmpty()
        waitFor("the next board after restoring", "document.querySelector('#name').innerText.includes('Plum Branch')")
        js("document.querySelector('#boards').click()")
        waitFor("the menu", "document.querySelector('#menu').open")
        Thread.sleep(700)
        assertTrue(js("document.querySelector('#view').innerText").contains("Level 2: Plum Branch"))
        picture("4-menu")

        // Back: from a page in the menu to the menu, then to the game, then out.
        js("document.querySelector('[data-go=settings]').click()")
        Thread.sleep(300)
        picture("5-settings")
        assertTrue("vibration and reminder settings", js("!!document.querySelector('#o-buzz')&&!!document.querySelector('#remind')") == "true")
        assertEquals("true", js("appBack()"))
        assertEquals("\"Menu\"", js("document.querySelector('#mh').textContent"))
        assertEquals("true", js("appBack()"))
        assertEquals("false", js("document.querySelector('#menu').open"))
        assertEquals("false", js("appBack()"))
    }

    @Test
    fun drawsTheBigBoardAndDaily() {
        js("document.querySelector('#tip button').click()")
        js("document.querySelector('#boards').click()")
        js("document.querySelector('[data-b=classic]').click()")
        waitFor("The Turtle", "document.querySelectorAll('.t').length===144")
        Thread.sleep(500)
        picture("6-turtle")
        js("appDaily()")
        waitFor("the daily board", "document.querySelector('#name').innerText.startsWith('Daily')")
    }

    @Test
    fun clearsAPlayLevel() {
        js("document.querySelector('#tip button').click()")
        waitFor("Play level 1", "document.querySelector('#name').textContent==='Level 1'")
        js("document.querySelector('#tip button').click()")
        Thread.sleep(700)
        val end = System.currentTimeMillis() + 120_000
        var taps = 0
        while (js("document.querySelector('#end').open") != "true") {
            assertTrue("Play level 1 was not cleared in time", System.currentTimeMillis() < end)
            js(
                "(()=>{const f=[...document.querySelectorAll('#bar button')].find(b=>b.textContent==='Finish');if(f)return f.click();" +
                    "document.querySelector('#hint').click();document.querySelectorAll('.hint').forEach(e=>e.click())})()"
            )
            Thread.sleep(450)
            if (++taps == 6) picture("7-play")
        }
        assertTrue(js("document.querySelector('#eb').innerText").contains("Next: Level 2"))
        assertTrue("play progress copied for backup", Progress.prefs(context).getString("rec", "")!!.contains("\"ps\":{\"1\":"))
        picture("8-play-cleared")
    }

    @Test
    fun clearsATrayLevel() {
        js("document.querySelector('#tip button').click()")
        js("document.querySelector('#boards').click()")
        js("document.querySelector('[data-open=y-1]').click()")
        waitFor("Tray 1", "document.querySelector('#name').innerText==='Tray 1'")
        js("document.querySelector('#tip button').click()")
        Thread.sleep(700)
        val end = System.currentTimeMillis() + 120_000
        var taps = 0
        while (js("document.querySelector('#end').open") != "true") {
            assertTrue("Tray 1 was not cleared in time", System.currentTimeMillis() < end)
            js("document.querySelector('#hint').click();document.querySelectorAll('.hint').forEach(e=>e.click())")
            Thread.sleep(500)
            if (++taps == 9) picture("8-tray")
        }
        assertTrue(js("document.querySelector('#eb').innerText").contains("Next: Tray 2"))
        assertTrue("tray progress copied for backup", Progress.prefs(context).getString("rec", "")!!.contains("\"ys\":{\"1\":"))
        picture("9-tray-cleared")
    }

    @Test
    fun keepsPlayersApart() {
        js("document.querySelector('#tip button').click()")
        js("document.querySelector('#boards').click();document.querySelector('[data-go=people]').click()")
        js("document.querySelector('#pnew').value='Sam';document.querySelector('[data-do=join]').click()")
        waitFor("Sam's lesson", "document.querySelector('#left').innerText==='Lesson'")
        val saved = Progress.prefs(context)
        assertEquals("1", saved.getString("who", ""))
        assertTrue(saved.getString("people", "")!!.contains("Sam"))
        // A new phone, restored from backup, still knows who was playing.
        reloadEmpty()
        waitFor("the menu to name Sam", "(document.querySelector('#menu').open||document.querySelector('#boards').click(),document.querySelector('#view').innerText.includes('Playing as Sam'))")
        Thread.sleep(500)
        picture("7-players")
    }

    @Test
    fun reminderTimes() {
        val noon = ZonedDateTime.parse("2026-12-26T12:00:00Z")
        assertEquals(ZonedDateTime.parse("2026-12-26T19:00:00Z"), Reminder.next(noon, LocalTime.of(19, 0)))
        assertEquals(ZonedDateTime.parse("2026-12-27T09:30:00Z"), Reminder.next(noon, LocalTime.of(9, 30)))
        val day = LocalDate.of(2026, 12, 26)
        assertFalse(Progress.dailyDone(context, day))
        Progress.prefs(context).edit().putString("rec", "{\"days\":{\"2026-12-26\":1}}").commit()
        assertTrue(Progress.dailyDone(context, day))
        assertFalse(Progress.dailyDone(context, day.plusDays(1)))
        // Someone else is playing, and hasn't done theirs.
        Progress.prefs(context).edit().putString("who", "1").commit()
        assertFalse(Progress.dailyDone(context, day))
    }

    /** Empties the page's own storage and starts it again. The page saves as it closes, so that is stopped first. */
    private fun reloadEmpty() {
        js("localStorage.clear();Storage.prototype.setItem=()=>{};window.old=1;location.reload()")
        waitFor("the page to reload", "!window.old&&!!window.appBack&&document.readyState==='complete'")
        Thread.sleep(500)
    }

    private fun js(script: String): String {
        val done = CountDownLatch(1)
        var result = ""
        app.onActivity { it.web.evaluateJavascript(script) { value -> result = value ?: ""; done.countDown() } }
        assertTrue("no answer from the page: $script", done.await(30, TimeUnit.SECONDS))
        return result
    }

    private fun waitFor(what: String, condition: String) {
        val end = System.currentTimeMillis() + 60_000
        while (js(condition) != "true") {
            assertTrue("waited too long for $what. Errors: ${MainActivity.pageErrors}", System.currentTimeMillis() < end)
            Thread.sleep(250)
        }
    }

    private fun picture(name: String) {
        val shot = instrumentation.uiAutomation.takeScreenshot() ?: return
        File(context.getExternalFilesDir(null), "$name.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
