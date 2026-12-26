package uk.titanejstudios.tileanderror

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewCompat

/**
 * Shows the game (assets/index.html) full screen. Everything the page asks of the phone goes
 * through [GameBridge]. The page itself can never go online: only the GitHub version's [Updater] does.
 */
class MainActivity : ComponentActivity() {

    lateinit var web: WebView
        private set
    private lateinit var root: FrameLayout
    private var updater: Updater? = null
    private var pageReady = false
    private var openDaily = false
    private var wantedReminder = ""

    private val askNotifications =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) Reminder.set(this, wantedReminder)
            run("window.appReminder&&appReminder()")
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val clear = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(clear, clear)

        root = FrameLayout(this).apply { setBackgroundColor(getColor(R.color.felt_deep)) }
        setContentView(root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val i = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or
                    WindowInsetsCompat.Type.displayCutout() or
                    WindowInsetsCompat.Type.ime()
            )
            v.setPadding(i.left, i.top, i.right, i.bottom)
            WindowInsetsCompat.CONSUMED
        }

        if (webViewTooOld()) {
            showUpdateNotice()
            return
        }

        openDaily = intent?.getBooleanExtra(Reminder.EXTRA_DAILY, false) == true && savedInstanceState == null
        Reminder.schedule(this)
        updater = Updater(this)
        startWeb()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!pageReady) {
                    moveTaskToBack(true)
                    return
                }
                web.evaluateJavascript("window.appBack?appBack():false") { handled ->
                    if (handled != "true") moveTaskToBack(true)
                }
            }
        })
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun startWeb() {
        pageReady = false
        val assets = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()

        web = WebView(this).apply {
            setBackgroundColor(getColor(R.color.felt_deep))
            overScrollMode = WebView.OVER_SCROLL_NEVER
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.blockNetworkLoads = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mediaPlaybackRequiresUserGesture = false
            // The game has its own large print setting, and its boards are sized to the screen.
            settings.textZoom = 100
            addJavascriptInterface(GameBridge(this@MainActivity, updater!!), "TileApp")
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                    assets.shouldInterceptRequest(request.url)

                // The game can reload itself, but nothing can take the player anywhere else.
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                    request.url.toString().substringBefore('#') != GAME

                override fun onPageFinished(view: WebView, url: String) {
                    pageReady = true
                    updater?.checkOnOpen()
                    if (openDaily) {
                        openDaily = false
                        run("window.appDaily&&appDaily()")
                    }
                }

                // If Android closes the drawing process to free memory, start it again: the game is saved.
                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                    root.removeAllViews()
                    view.destroy()
                    startWeb()
                    return true
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(m: ConsoleMessage): Boolean {
                    if (m.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                        pageErrors += "${m.message()} (line ${m.lineNumber()})"
                        Log.e(TAG, "${m.message()} (line ${m.lineNumber()})")
                    }
                    return true
                }
            }
        }
        val fill = ViewGroup.LayoutParams.MATCH_PARENT
        root.addView(web, FrameLayout.LayoutParams(fill, fill))
        web.loadUrl(GAME)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (!intent.getBooleanExtra(Reminder.EXTRA_DAILY, false)) return
        if (pageReady) run("window.appDaily&&appDaily()") else openDaily = true
    }

    override fun onResume() {
        super.onResume()
        if (::web.isInitialized) web.onResume()
        if (pageReady) updater?.checkOnReturn()
    }

    override fun onPause() {
        if (::web.isInitialized) web.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        updater?.close()
        if (::web.isInitialized) {
            root.removeAllViews()
            web.destroy()
        }
        super.onDestroy()
    }

    fun run(script: String) {
        if (::web.isInitialized) web.evaluateJavascript(script, null)
    }

    fun tint(colour: Int) = root.setBackgroundColor(colour)

    /** Turns the reminder on at [time] ("19:00") or off (""), asking to send notifications if needed. */
    fun setReminder(time: String) {
        wantedReminder = time
        if (time.isNotEmpty() && !Reminder.allowed(this) && Build.VERSION.SDK_INT >= 33) {
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        Reminder.set(this, time)
        run("window.appReminder&&appReminder()")
    }

    private fun webViewTooOld(): Boolean {
        val version = WebViewCompat.getCurrentWebViewPackage(this)?.versionName ?: return false
        return (version.substringBefore('.').toIntOrNull() ?: return false) < OLDEST_WEBVIEW
    }

    private fun showUpdateNotice() {
        android.app.AlertDialog.Builder(this)
            .setMessage(R.string.webview_old)
            .setPositiveButton(R.string.webview_update) { _, _ ->
                val page = "market://details?id=com.google.android.webview"
                runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(page))) }
                finish()
            }
            .setOnCancelListener { finish() }
            .show()
    }

    companion object {
        const val TAG = "TileAndError"
        const val GAME = "https://appassets.androidplatform.net/assets/index.html"
        /** The game's colours use a CSS feature that arrived in this version (March 2024). */
        const val OLDEST_WEBVIEW = 123
        /** Script errors since the app started, read by the tests. */
        val pageErrors = java.util.Collections.synchronizedList(mutableListOf<String>())
    }
}
