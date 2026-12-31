package win.lorin.tvremote

import android.accessibilityservice.AccessibilityService
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.EditorInfo
import java.io.IOException
import java.util.Collections
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * Runs whenever its accessibility switch is on, including after the TV restarts.
 *
 * The page sends short text messages, a letter and its values:
 * `m dx dy` move, `t` tap, `d`/`u` press and release, `s dx dy` scroll, `e` scroll ended,
 * `k name` button, `b name` browser button, `r count text` erase that many characters and type,
 * `o link` open, `p` keep awake.
 */
class RemoteService : AccessibilityService() {
    private val main = Handler(Looper.getMainLooper())
    private val clients = Collections.synchronizedSet(HashSet<WebServer.Client>())
    private lateinit var pairing: Pairing
    private lateinit var opener: Opener
    private lateinit var finger: Finger
    // Network writes are not allowed on the main thread. One thread, so messages stay in order.
    // Once the service has stopped, late messages are dropped.
    private val outbox = ThreadPoolExecutor(
        1, 1, 0, TimeUnit.SECONDS, LinkedBlockingQueue(), ThreadPoolExecutor.DiscardPolicy(),
    )
    private var page: PageState? = null // null while our own browser is not on screen
    var cursor: Cursor? = null
        private set
    private var server: WebServer? = null
    private var owner: Any? = null // the phone, or the TV's own remote, that is dragging or scrolling

    private var pressed: WindowMouse? = null // our own window that is being dragged in
    private var scrolling: WindowMouse? = null // our own window that is being scrolled

    override fun onServiceConnected() {
        pairing = Store.pairing(this)
        opener = Opener(this)
        finger = Finger(this) { say("No clicking in this app. Use Arrows, under More › TV") }
        cursor = Cursor(this)
        running = this
        startServer()
    }

    override fun onDestroy() {
        running = null
        main.removeCallbacksAndMessages(null)
        server?.stop()
        cursor?.remove()
        outbox.shutdownNow()
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    fun disconnectAll() = synchronized(clients) { clients.toList() }.forEach { it.close() }

    /** Shows a short message on the phones. Main thread only. */
    fun say(text: String) = broadcast("say $text")

    /** Tells the phones what our own browser shows; null when it is not on screen. Main thread only. */
    fun showPage(state: PageState?) {
        if (state == page) return
        page = state
        broadcast(pageMessage())
        chooseKeyboard()
    }

    /**
     * The TV's own keyboard would only cover the page while a phone is there to type with. Without a phone, or in
     * other apps, it opens as usual.
     */
    private fun chooseKeyboard() {
        val phone = page != null && clients.isNotEmpty()
        softKeyboardController.showMode = if (phone) SHOW_MODE_HIDDEN else SHOW_MODE_AUTO
    }

    private fun pageMessage() = "page " + page?.encode().orEmpty()

    private fun broadcast(message: String) {
        val all = synchronized(clients) { clients.toList() }
        outbox.execute { for (client in all) deliver(client, message) }
    }

    private fun deliver(client: WebServer.Client, message: String) {
        try {
            client.send(message)
        } catch (_: IOException) {
            // The phone went away; it asks again when it reconnects.
        }
    }

    private fun startServer() {
        val page = assets.open("index.html").use { it.readBytes() }
        val next = WebServer(Store.PORT, page, ::onMessage, ::onClosed)
        try {
            next.start()
            server = next
        } catch (e: IOException) {
            Log.w(TAG, "Port ${Store.PORT} is busy, trying again", e)
            main.postDelayed(::startServer, 5_000)
        }
    }

    private fun onClosed(client: WebServer.Client) {
        clients -= client
        main.post {
            if (owner === client) letGo()
            chooseKeyboard()
        }
    }

    // Runs on that phone's own thread, so replying here is fine.
    private fun onMessage(client: WebServer.Client, message: String) {
        val command = message.substringBefore(' ')
        val value = message.substringAfter(' ', "")
        if (!client.paired) {
            when (command) {
                "token" -> if (pairing.knows(value)) welcome(client, value) else client.send("pin")
                "pin" -> when (val result = pairing.tryPin(value)) {
                    is Pairing.Result.Ok -> welcome(client, result.token)
                    Pairing.Result.Wrong -> client.send("pin Wrong PIN")
                    Pairing.Result.Hidden -> client.send("pin Open TV Remote on the TV first, then enter its PIN")
                    Pairing.Result.Locked -> client.send("pin Too many tries. Wait a minute, then use the new PIN")
                }
            }
            return
        }
        when (command) {
            "p" -> Unit
            "o" -> client.send("say " + opener.open(value))
            "r" -> if (!type(value)) client.send("nofield")
            "b" -> main.post { browser(value) }
            "k" -> if (value == "esc") main.post(::escape) else if (!button(value)) client.send("nofield")
            else -> main.post { pointer(client, command, value) }
        }
    }

    private fun welcome(client: WebServer.Client, token: String) {
        client.paired = true
        clients += client
        client.send("ok $token")
        main.post {
            chooseKeyboard()
            val message = pageMessage()
            outbox.execute { deliver(client, message) }
        }
    }

    private fun browser(name: String) {
        val open = WindowMouse.current?.browser
        if (open != null) open.command(name) else if (name == "start") opener.openStartPage()
    }

    /** Moves, clicks, drags or scrolls for a phone or the TV's own remote. Main thread only. */
    fun pointer(client: Any, command: String, value: String = "") {
        val cursor = cursor ?: return
        if (owner != null && owner !== client) return
        val window = WindowMouse.current
        if (window != null && !finger.isDown) return pointInWindow(window, cursor, client, command, value)
        when (command) {
            "m" -> {
                val (dx, dy) = pair(value) ?: return
                cursor.moveBy(dx, dy)
                if (owner != null) finger.dragTo(cursor.x, cursor.y)
            }
            "t" -> {
                cursor.show()
                cursor.flash()
                finger.tap(cursor.x, cursor.y)
            }
            "d" -> {
                owner = client
                cursor.show()
                cursor.setPressed(true)
                finger.press(cursor.x, cursor.y)
            }
            "s" -> {
                val (dx, dy) = pair(value) ?: return
                cursor.show()
                if (owner == null) {
                    owner = client
                    finger.press(cursor.x, cursor.y)
                }
                finger.scrollBy(dx, dy, cursor.width, cursor.height)
            }
            "u", "e" -> letGo()
        }
    }

    /** One of our own windows is on screen, where clicking works on every TV. */
    private fun pointInWindow(
        window: WindowMouse, cursor: Cursor, client: Any, command: String, value: String,
    ) {
        when (command) {
            "m" -> {
                val (dx, dy) = pair(value) ?: return
                cursor.moveBy(dx, dy)
                if (pressed != null) window.dragTo(cursor.x, cursor.y)
            }
            "t" -> if (pressed == null && scrolling == null) {
                cursor.show()
                cursor.flash()
                val (x, y) = cursor.x to cursor.y
                window.press(x, y)
                main.postDelayed({ window.release(x, y) }, 40)
            }
            "d" -> if (pressed == null && scrolling == null) {
                owner = client
                pressed = window
                cursor.show()
                cursor.setPressed(true)
                window.press(cursor.x, cursor.y)
            }
            "s" -> {
                val (dx, dy) = pair(value) ?: return
                cursor.show()
                if (pressed == null) {
                    owner = client
                    scrolling = window
                    window.scroll(cursor.x, cursor.y, dx, dy)
                }
            }
            "u", "e" -> letGo()
        }
    }

    private fun letGo() {
        pressed?.release(cursor?.x ?: 0f, cursor?.y ?: 0f)
        pressed = null
        scrolling?.endScroll(glide = owner is WebServer.Client)
        scrolling = null
        owner = null
        cursor?.setPressed(false)
        finger.release()
    }

    private fun pair(value: String): Pair<Float, Float>? {
        val x = value.substringBefore(' ').toFloatOrNull() ?: return null
        val y = value.substringAfter(' ', "").toFloatOrNull() ?: return null
        if (!x.isFinite() || !y.isFinite()) return null
        return x.coerceIn(-4000f, 4000f) to y.coerceIn(-4000f, 4000f)
    }

    private fun type(change: String): Boolean {
        val field = inputMethod?.takeIf { it.currentInputStarted }?.currentInputConnection ?: return false
        val erase = change.substringBefore(' ').toIntOrNull()?.coerceIn(0, 1000) ?: return true
        val text = change.substringAfter(' ', "")
        if (erase > 0) field.deleteSurroundingText(erase, 0)
        if (text.isNotEmpty()) field.commitText(text, 1, null)
        return true
    }

    /** False only when the button needs a text field and none is selected. */
    private fun button(name: String): Boolean {
        when (name) {
            "back" -> performGlobalAction(GLOBAL_ACTION_BACK)
            "home" -> performGlobalAction(GLOBAL_ACTION_HOME)
            "up" -> performGlobalAction(GLOBAL_ACTION_DPAD_UP)
            "down" -> performGlobalAction(GLOBAL_ACTION_DPAD_DOWN)
            "left" -> performGlobalAction(GLOBAL_ACTION_DPAD_LEFT)
            "right" -> performGlobalAction(GLOBAL_ACTION_DPAD_RIGHT)
            "ok" -> performGlobalAction(GLOBAL_ACTION_DPAD_CENTER)
            "volup" -> volume(AudioManager.ADJUST_RAISE)
            "voldown" -> volume(AudioManager.ADJUST_LOWER)
            "play" -> audio().run {
                dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
                dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
            }
            "erase", "enter" -> return edit(name)
        }
        return true
    }

    private fun escape() {
        if (WindowMouse.current?.escape() != true) say("Esc only works in TV Remote's browser")
    }

    private fun edit(name: String): Boolean {
        val method = inputMethod?.takeIf { it.currentInputStarted } ?: return false
        val field = method.currentInputConnection ?: return false
        val action = (method.currentInputEditorInfo?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
        if (name == "enter" && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
            field.performEditorAction(action)
            return true
        }
        val key = if (name == "enter") KeyEvent.KEYCODE_ENTER else KeyEvent.KEYCODE_DEL
        field.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
        field.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
        return true
    }

    private fun audio() = getSystemService(AudioManager::class.java)

    private fun volume(direction: Int) =
        audio().adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)

    companion object {
        private const val TAG = "TvRemote"

        @Volatile
        var running: RemoteService? = null
            private set
    }
}
