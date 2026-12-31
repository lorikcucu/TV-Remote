package win.lorin.tvremote

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.net.http.SslError
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup.LayoutParams
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebIconDatabase
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.window.OnBackInvokedDispatcher
import kotlin.math.roundToInt

/** A full-screen browser. As it is our own window, the phone's mouse works fully in it. */
class BrowserActivity : Activity() {
    private lateinit var root: FrameLayout
    private lateinit var web: WebView
    private lateinit var start: StartPage
    private lateinit var error: ErrorPage
    private lateinit var progress: ProgressBar
    private lateinit var zoomLabel: TextView
    private var desktopZoom = 100
    private var switchingDesktop = false
    // The WebView lays the page out for the scale before the latest one, so it needs one more change once it has
    // drawn. A page is never shown narrower than the screen, so the missing percent does not show.
    private val settleDesktop = Runnable { if (Store.desktopSite(this)) web.setInitialScale(desktopScale() - 1) }
    private var zoomNote = "" // what the label says before the zoom level
    private val hideZoom = Runnable { zoomLabel.visibility = View.GONE }
    private var target: String? = null // the page asked for last, which the WebView may not name yet; null once it failed
    private var failed: String? = null // the page that could not be opened, while the error is on screen
    private var loading = false
    private var fullscreen: View? = null
    private var leaveFullscreen: WebChromeClient.CustomViewCallback? = null
    private var leftFullscreenAt = 0L
    private var icon: Bitmap? = null // of the page on screen
    private val bookmarks by lazy { Store.bookmarks(this) }
    private val icons by lazy { Store.icons(this) }
    private val mouse by lazy { WindowMouse(this) }
    private val remote by lazy { RemoteMouse(this) }

    val isFullscreen get() = fullscreen != null

    @SuppressLint("SetJavaScriptEnabled") // it is a browser
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        web = WebView(this).apply {
            setBackgroundColor(Color.WHITE)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.builtInZoomControls = true // the phone's zoom buttons need this
            settings.displayZoomControls = false
            webViewClient = Pages()
            webChromeClient = Chrome()
            setDownloadListener { _, _, _, _, _ -> say("TV Remote can't download files") }
        }
        @Suppress("DEPRECATION") // without this the WebView doesn't load site icons
        WebIconDatabase.getInstance().open("")
        start = StartPage(this, bookmarks, icons, ::open, ::askToClear)
        error = ErrorPage(this, ::reload)
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            progressTintList = ColorStateList.valueOf(Look.Key.GREEN.fill)
        }
        val density = resources.displayMetrics.density
        zoomLabel = TextView(this).apply {
            textSize = 20f
            setTextColor(Look.title)
            setBackgroundColor(Look.label)
            val side = (14 * density).toInt()
            setPadding(side, side / 2, side, side / 2)
        }
        root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(web, LayoutParams(MATCH_PARENT, MATCH_PARENT))
            for (cover in listOf(start, error)) addView(cover, LayoutParams(MATCH_PARENT, MATCH_PARENT))
            val height = (4 * density).toInt()
            addView(progress, FrameLayout.LayoutParams(MATCH_PARENT, height, Gravity.TOP))
            // Away from the very edge, which some TVs cut off.
            val margin = (32 * density).toInt()
            addView(
                zoomLabel,
                FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.TOP or Gravity.END)
                    .apply { setMargins(margin, margin, margin, margin) },
            )
            for (cover in listOf(start, error, progress, zoomLabel)) cover.visibility = View.GONE
        }
        setContentView(root)
        onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, ::goBack)
        applyDesktop()
        open(intent.dataString ?: START)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        endFullscreen()
        open(intent.dataString ?: START)
    }

    override fun onResume() {
        super.onResume()
        web.onResume()
        WindowMouse.current = mouse
        update()
    }

    override fun onPause() {
        if (WindowMouse.current === mouse) {
            WindowMouse.current = null
            RemoteService.running?.showPage(null)
        }
        web.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        web.removeCallbacks(settleDesktop)
        root.removeAllViews()
        web.destroy()
        super.onDestroy()
    }

    override fun dispatchKeyEvent(event: KeyEvent) = remote.key(event) || super.dispatchKeyEvent(event)

    override fun onWindowFocusChanged(focused: Boolean) {
        super.onWindowFocusChanged(focused)
        if (!focused) remote.release()
    }

    /** Whether this key of the TV's remote works the mouse now. On our own screens the arrows go from button to button. */
    fun takesMouse(key: Int) = !isCovered() && RemoteMouse.uses(key, typing = web.onCheckIsTextEditor())

    private fun isCovered() = start.visibility == View.VISIBLE || error.visibility == View.VISIBLE

    private fun open(url: String) {
        target = url
        web.loadUrl(url)
    }

    private fun goBack() = when {
        fullscreen != null -> endFullscreen()
        // A second quick press was meant for full screen too, not for leaving the page.
        SystemClock.uptimeMillis() - leftFullscreenAt < DOUBLE_PRESS_MS -> Unit
        canGoBack() -> pageBack()
        else -> finish()
    }

    /** One of the phone's browser buttons. */
    fun command(name: String) {
        when (name) {
            "back" -> pageBack()
            "forward" -> web.goForward()
            "reload" -> if (loading) web.stopLoading() else reload()
            "zoomin" -> zoomTo(Zoom.up(zoom()))
            "zoomout" -> zoomTo(Zoom.down(zoom()))
            "start" -> if (!atStart()) open(START)
            "star" -> star()
            "desktop" -> {
                Store.setDesktopSite(this, !Store.desktopSite(this))
                applyDesktop()
                switchingDesktop = !atStart()
                if (!atStart()) reload()
                showZoom(if (Store.desktopSite(this)) "Desktop on  " else "Desktop off  ")
            }
        }
        update()
    }

    /** Leaves full screen, or passes Esc to the page. Never leaves the page itself. */
    fun escape() {
        if (fullscreen != null) return endFullscreen()
        dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ESCAPE))
        dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ESCAPE))
    }

    /** True when the page before is still loaded behind the error message. */
    private fun coversPage() = failed != null && failed != web.url

    private fun canGoBack() = coversPage() || web.canGoBack()

    private fun pageBack() {
        if (coversPage()) {
            failed = null
            target = web.url
            update()
        } else {
            web.goBack()
        }
    }

    private fun reload() = failed?.let(::open) ?: web.reload()

    private fun atStart() = failed == null && web.url.let { it == null || it == START }

    private fun star() {
        val url = failed ?: web.url
        if (url == null || atStart()) return
        val saved = bookmarks.toggle(url, if (failed == null) web.title.orEmpty() else "")
        if (saved) icon?.let { icons.save(url, it) } else icons.remove(url)
        say(if (saved) "Saved to the start page" else "Removed from the start page")
    }

    private fun applyDesktop() {
        val desktop = Store.desktopSite(this)
        // Null and 0 bring back the WebView's own choices.
        web.settings.useWideViewPort = !desktop // otherwise pages choose a layout as narrow as the screen
        web.settings.userAgentString = if (desktop) DesktopSite.userAgent(WebSettings.getDefaultUserAgent(this)) else null
        desktopZoom = 100
        if (desktop) scaleDesktop() else web.setInitialScale(0)
    }

    private fun desktopScale() = resources.displayMetrics.widthPixels * desktopZoom / DesktopSite.WIDTH

    private fun scaleDesktop() {
        web.setInitialScale(desktopScale())
        web.removeCallbacks(settleDesktop)
        web.postDelayed(settleDesktop, SETTLE_MS)
    }

    @Suppress("DEPRECATION") // the replacement only reports changes, not the scale a page opened with
    private fun zoom() = if (Store.desktopSite(this)) desktopZoom
    else (web.scale / resources.displayMetrics.density * 100).roundToInt()

    private fun zoomTo(percent: Int) {
        if (atStart() || failed != null) return
        if (Store.desktopSite(this)) {
            // As on a computer: the page is laid out again, so a smaller zoom fits more on the screen.
            desktopZoom = percent
            scaleDesktop()
        } else {
            web.zoomBy(percent.toFloat() / zoom())
        }
        showZoom("")
    }

    /** Shows the zoom level in the corner for a moment. */
    private fun showZoom(note: String) {
        zoomNote = note
        zoomLabel.visibility = View.VISIBLE
        writeZoom()
        zoomLabel.removeCallbacks(hideZoom)
        zoomLabel.postDelayed(hideZoom, ZOOM_LABEL_MS)
    }

    private fun writeZoom() {
        zoomLabel.text = if (atStart() || failed != null) zoomNote.trim() else "$zoomNote${zoom()}%"
    }

    private fun askToClear() {
        AlertDialog.Builder(this)
            .setTitle("Clear browsing data?")
            .setMessage("This signs you out of websites and removes what they stored. Your saved pages stay.")
            .setPositiveButton("Clear") { _, _ ->
                CookieManager.getInstance().run {
                    removeAllCookies(null)
                    flush()
                }
                WebStorage.getInstance().deleteAllData()
                web.clearCache(true)
                web.clearHistory()
                update()
                say("Browsing data cleared")
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun say(text: String) {
        RemoteService.running?.say(text)
    }

    private fun fail(url: String, reason: String) {
        failed = url
        target = null
        loading = false
        error.say("Can't open ${Uri.parse(url).host ?: url}", reason)
        update()
    }

    /** Matches the start page, error message, loading bar and phone to what the WebView is doing. */
    private fun update() {
        val atStart = atStart()
        if (atStart && start.visibility != View.VISIBLE) start.refresh()
        cover(start, atStart)
        cover(error, failed != null)
        progress.visibility = if (loading && !atStart && fullscreen == null) View.VISIBLE else View.GONE
        if (WindowMouse.current !== mouse) return
        val url = if (atStart) "" else failed ?: web.url.orEmpty()
        RemoteService.running?.showPage(
            PageState(
                url = url,
                title = if (atStart) "Start page" else if (failed != null) "" else web.title.orEmpty(),
                loading = loading && !atStart,
                canGoBack = canGoBack(),
                canGoForward = web.canGoForward(),
                bookmarked = url in bookmarks,
                desktop = Store.desktopSite(this),
            ),
        )
    }

    private fun cover(view: View, visible: Boolean) {
        if (visible == (view.visibility == View.VISIBLE)) return
        view.visibility = if (visible) View.VISIBLE else View.GONE
        // The TV remote's arrows must not reach a page that is covered.
        val covered = isCovered()
        web.isFocusable = !covered
        web.isFocusableInTouchMode = !covered
        // Views that have not been laid out yet can't be selected, so this waits for that.
        val next = if (visible) view else if (covered) null else web
        next?.post { next.requestFocus() }
    }

    private fun endFullscreen() {
        val view = fullscreen ?: return
        fullscreen = null
        leftFullscreenAt = SystemClock.uptimeMillis()
        window.clearFlags(FLAG_KEEP_SCREEN_ON)
        root.removeView(view)
        web.visibility = View.VISIBLE
        leaveFullscreen?.onCustomViewHidden()
        leaveFullscreen = null
    }

    private inner class Pages : WebViewClient() {
        // Web pages must not be able to start other apps on the TV.
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val web = request.url.scheme?.lowercase() in setOf("http", "https")
            if (web && request.isForMainFrame) target = request.url.toString()
            return !web
        }

        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
            failed = null
            target = url
            icon = null
            update()
        }

        override fun onPageFinished(view: WebView, url: String) {
            loading = false
            // A reload brings back the scale from before the switch.
            if (switchingDesktop && Store.desktopSite(this@BrowserActivity)) scaleDesktop()
            switchingDesktop = false
            update()
        }

        override fun onScaleChanged(view: WebView, old: Float, new: Float) = writeZoom()

        override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) = update()

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (request.isForMainFrame) fail(request.url.toString(), reason(error))
        }

        override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
            handler.cancel()
            // Pictures and frames with a bad certificate just stay empty.
            if (error.url == target) fail(error.url, "Its security certificate isn't valid, so it was not opened.")
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            finish() // the page ran out of memory; without this the whole remote would stop
            return true
        }

        private fun reason(error: WebResourceError) = when (error.errorCode) {
            ERROR_HOST_LOOKUP -> "Check the address, and that the TV is online."
            ERROR_CONNECT -> "The TV couldn't connect to it."
            ERROR_TIMEOUT -> "It took too long to answer."
            else -> error.description.toString()
        }
    }

    private inner class Chrome : WebChromeClient() {
        override fun onProgressChanged(view: WebView, percent: Int) {
            loading = percent < 100 && target != null // a refused certificate never gets to 100
            progress.progress = percent
            update()
        }

        override fun onReceivedIcon(view: WebView, icon: Bitmap) {
            this@BrowserActivity.icon = icon
            // It can arrive after the page was saved, or have changed since.
            view.url?.let { if (it in bookmarks) icons.save(it, icon) }
        }

        override fun onReceivedTitle(view: WebView, title: String?) {
            val url = view.url
            if (url != null && title != null && failed == null) bookmarks.titled(url, title)
            update()
        }

        override fun onShowCustomView(view: View, callback: CustomViewCallback) {
            endFullscreen()
            fullscreen = view
            leaveFullscreen = callback
            web.visibility = View.INVISIBLE
            // WebView asks for this itself, but Android ignores it while the WebView is hidden.
            window.addFlags(FLAG_KEEP_SCREEN_ON)
            root.addView(view, LayoutParams(MATCH_PARENT, MATCH_PARENT))
        }

        override fun onHideCustomView() = endFullscreen()

        // Protected video only; never the camera or microphone.
        override fun onPermissionRequest(request: PermissionRequest) {
            val video = PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID
            if (video in request.resources) request.grant(arrayOf(video)) else request.deny()
        }
    }

    private companion object {
        const val DOUBLE_PRESS_MS = 800L
        const val START = "about:blank" // the start page covers it, so Back and Forward work there too
        const val ZOOM_LABEL_MS = 2_000L
        const val SETTLE_MS = 100L
    }
}
