package win.lorin.tvremote

import android.view.Choreographer
import android.view.KeyEvent

/**
 * Makes the TV's own remote a mouse on web pages: the arrows move the cursor, or scroll at the top and bottom of the
 * screen, and OK clicks. Main thread only.
 */
class RemoteMouse(private val browser: BrowserActivity) {
    private val density = browser.resources.displayMetrics.density
    private var held: Int? = null // the key that is down
    private var heldSince = 0L
    private var lastFrame = 0L
    private val frame = Choreographer.FrameCallback(::onFrame)

    /** True when the key was used, so the page must not get it. */
    fun key(event: KeyEvent): Boolean {
        val key = event.keyCode
        if (event.action == KeyEvent.ACTION_UP) {
            if (key != held) return false
            release()
            // Not before the key is up: a list that the click opens would otherwise get the rest of this press.
            if (key !in ARROWS && !event.isCanceled) click()
            return true
        }
        if (key == held) return true // Android repeats a held key
        if (!browser.takesMouse(key) || RemoteService.running == null) return false
        if (event.repeatCount == 0) press(key)
        return true
    }

    /** Also needed when the window loses the keys: it is not told when they come up. */
    fun release() {
        if (held == null) return
        held = null
        Choreographer.getInstance().removeFrameCallback(frame)
        RemoteService.running?.pointer(this, "e")
    }

    private fun press(key: Int) {
        release()
        held = key
        if (key !in ARROWS) return
        move(Glide.STEP, Glide.SCROLL_STEP)
        heldSince = System.nanoTime()
        lastFrame = heldSince
        Choreographer.getInstance().postFrameCallback(frame)
    }

    private fun onFrame(now: Long) {
        val distance = Glide.speed((now - heldSince) / 1_000_000) * (now - lastFrame) / 1e9f
        lastFrame = now
        if (distance > 0) move(distance, distance)
        if (held != null) Choreographer.getInstance().postFrameCallback(frame)
    }

    private fun move(distance: Float, scroll: Float) {
        val service = RemoteService.running ?: return release()
        val (x, y) = ARROWS[held] ?: return
        // In full screen there is nothing to scroll, and some players take a swipe as a command.
        if (y != 0 && !browser.isFullscreen && service.cursor?.atEdge(y) == true) {
            service.pointer(this, "s", "0 ${-y * scroll * density}")
        } else {
            service.pointer(this, "m", "${x * distance * density} ${y * distance * density}")
        }
    }

    private fun click() {
        val service = RemoteService.running ?: return
        // The hidden cursor may still be on the button that started full screen, and clicking that would end it.
        // The middle is where players pause.
        if (browser.isFullscreen) service.cursor?.run { if (!isVisible) center() }
        service.pointer(this, "t")
    }

    companion object {
        private val ARROWS = mapOf(
            KeyEvent.KEYCODE_DPAD_LEFT to (-1 to 0),
            KeyEvent.KEYCODE_DPAD_RIGHT to (1 to 0),
            KeyEvent.KEYCODE_DPAD_UP to (0 to -1),
            KeyEvent.KEYCODE_DPAD_DOWN to (0 to 1),
        )

        /** Some remotes send Enter for OK. While [typing], Enter belongs to the text field. */
        fun uses(key: Int, typing: Boolean) = key in ARROWS || key == KeyEvent.KEYCODE_DPAD_CENTER ||
            !typing && (key == KeyEvent.KEYCODE_ENTER || key == KeyEvent.KEYCODE_NUMPAD_ENTER)
    }
}
