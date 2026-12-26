package uk.titanejstudios.tileanderror

import android.graphics.Bitmap
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** The update pop-up, using a newer build that tests/phone.sh leaves on the phone in place of GitHub. */
@RunWith(AndroidJUnit4::class)
class UpdateTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val newer get() = File(context.getExternalFilesDir(null), "newer.apk")
    private lateinit var app: ActivityScenario<MainActivity>

    @Before
    fun clean() {
        // Empty the page's own storage, which other tests may have filled, before setting up this one.
        Updater.enabled = false
        open()
        js("localStorage.clear();Storage.prototype.setItem=()=>{}")
        app.close()
        // Let anything the page was still saving land first, so it can't overwrite this test's progress.
        Thread.sleep(1_500)
        Progress.prefs(context).edit().clear().putString("rec", "{\"wins\":3,\"ver\":\"0.9.0\",\"met\":{\"gold\":1},\"j\":{\"1\":1}}").commit()
        Updater.enabled = true
    }

    private fun release(version: String, sha: String?, url: String = Updater.downloads + "v$version/TileAndError.apk") =
        """{"tag_name":"v$version","body":"## New\n- A shiny thing\n- **Another**","assets":[{"browser_download_url":"$url","size":${newer.length()},"digest":${sha?.let { "\"sha256:$it\"" }}}]}"""

    private fun use(json: String) {
        Updater.source = object : Updater.Source {
            override fun latest() = json
            override fun open(url: String): InputStream = newer.inputStream()
        }
    }

    @Test
    fun readsReleasesSafely() {
        val good = Updater.parse(release("1.2.3", "ab"))!!
        assertEquals("1.2.3", good.version)
        assertEquals("New\n• A shiny thing\n• Another", good.notes)
        assertNull("an APK from somewhere else", Updater.parse(release("1.2.3", null, "https://example.com/x.apk")))
        assertNull("a release with no APK yet", Updater.parse("""{"tag_name":"v2.0.0","assets":[]}"""))
        assertTrue(Updater.code("1.10.0") > Updater.code("1.9.9"))
    }

    @Test
    fun quietWhenOfflineOrUpToDate() {
        Updater.source = object : Updater.Source {
            override fun latest(): String = throw IOException("offline")
            override fun open(url: String): InputStream = throw IOException("offline")
        }
        open()
        // Coming from 0.9.0, the first thing to appear is What's new, once.
        waitFor("what's new", "document.querySelector('#end').open&&document.querySelector('#eh').textContent.startsWith('What')")
        picture("7-whats-new")
        js("document.querySelector('#eb button').click()")
        Thread.sleep(1500)
        assertEquals("false", js("document.querySelector('#end').open"))
        use(release("0.0.1", null))
        js("document.querySelector('#boards').click();document.querySelector('[data-go=settings]').click();document.querySelector('[data-do=check]').click()")
        waitFor("up to date message", "document.querySelector('#toast').textContent.includes('latest version')")
        app.close()
    }

    @Test
    fun checksEveryTimeItOpens() {
        val checks = AtomicInteger()
        Updater.source = object : Updater.Source {
            override fun latest(): String { checks.incrementAndGet(); return release("0.0.1", null) }
            override fun open(url: String): InputStream = newer.inputStream()
        }
        upToDate()
        for (times in 1..3) {
            open()
            Thread.sleep(1500)
            assertEquals("checks after opening $times times", times, checks.get())
            assertEquals("nothing pops up", "false", js("document.querySelector('#end').open"))
            app.close()
        }
    }

    @Test
    fun refusesADamagedDownload() {
        use(release("99.0.0", "0".repeat(64)))
        upToDate()
        open()
        waitFor("the pop-up", "document.querySelector('#end').open&&document.querySelector('#eh').textContent.includes('99.0.0 is ready')")
        js("document.querySelector('#eb button').click()")
        waitFor("the refusal", "document.querySelector('#et').textContent.includes('damaged')")
        app.close()
    }

    /** Run last and on its own by phone.sh, which answers Android's confirmation. Installing ends this process. */
    @Test
    fun installsTheUpdate() {
        val sha = MessageDigest.getInstance("SHA-256").digest(newer.readBytes()).joinToString("") { "%02x".format(it) }
        use(release("99.0.0", sha))
        upToDate()
        open()
        waitFor("the pop-up by itself", "document.querySelector('#end').open&&document.querySelector('#eh').textContent.includes('99.0.0 is ready')")
        Thread.sleep(3_000)
        js("document.querySelector('#eb button').click()")
        Thread.sleep(120_000)
    }

    /** As if this version's news has been seen, so an update is offered straight away. */
    private fun upToDate() {
        Progress.prefs(context).edit().putString("rec", "{\"wins\":3,\"ver\":\"${BuildConfig.VERSION_NAME}\",\"met\":{\"gold\":1},\"j\":{\"1\":1}}").commit()
    }

    private fun open() {
        app = ActivityScenario.launch(MainActivity::class.java)
        waitFor("the game", "location.href.startsWith('https')&&!!window.appBack&&document.readyState==='complete'")
    }

    private fun js(script: String): String {
        val done = CountDownLatch(1)
        var result = ""
        app.onActivity { it.web.evaluateJavascript(script) { value -> result = value ?: ""; done.countDown() } }
        assertTrue("no answer from the page", done.await(30, TimeUnit.SECONDS))
        return result
    }

    private fun waitFor(what: String, condition: String) {
        val end = System.currentTimeMillis() + 45_000
        while (js(condition) != "true") {
            if (System.currentTimeMillis() > end) {
                fail("waited too long for $what. Dialog: ${js("document.querySelector('#end')?.open+' '+document.querySelector('#end')?.innerText")}")
            }
            Thread.sleep(200)
        }
    }

    private fun picture(name: String) {
        val shot = instrumentation.uiAutomation.takeScreenshot() ?: return
        File(context.getExternalFilesDir(null), "$name.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val small = Bitmap.createScaledBitmap(shot.copy(Bitmap.Config.ARGB_8888, false), 400, 400 * shot.height / shot.width, true)
        File(context.getExternalFilesDir(null), "$name.jpg").outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 60, it) }
    }
}
