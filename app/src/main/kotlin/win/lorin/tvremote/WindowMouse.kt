package win.lorin.tvremote

import android.app.Activity
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager.LayoutParams
import android.view.inspector.WindowInspector
import kotlin.math.abs

/**
 * Clicks, drags and scrolling for one of our own windows, where Android needs no permission.
 * They are sent as touch. Hover is left out: WebView accepts it but does not pass it on to pages.
 * Main thread only.
 */
class WindowMouse(private val activity: Activity) {
    private val slop = ViewConfiguration.get(activity).scaledTouchSlop
    private var touched: View? = null // the window the finger went down in; the rest of the touch belongs to it
    private var downAt = 0L
    private var scrollX = 0f
    private var scrollY = 0f
    private var scrolled = 0f
    private var scrolling = false

    val browser get() = activity as? BrowserActivity

    /** Scrolls like a finger on the page, so it glides on after a quick flick. */
    fun scroll(x: Float, y: Float, dx: Float, dy: Float) {
        if (!scrolling) {
            scrolling = true
            scrolled = 0f
            scrollX = x
            scrollY = y
            press(x, y)
        }
        scrollX += dx
        scrollY += dy
        scrolled += abs(dx) + abs(dy)
        dragTo(scrollX, scrollY)
    }

    /** Without [glide] the page stops at once. */
    fun endScroll(glide: Boolean) {
        if (!scrolling) return
        scrolling = false
        // A very short scroll would otherwise count as a tap on whatever is under the cursor.
        touch(if (glide && scrolled > slop * 2) MotionEvent.ACTION_UP else MotionEvent.ACTION_CANCEL, scrollX, scrollY)
    }

    fun press(x: Float, y: Float) {
        downAt = SystemClock.uptimeMillis()
        touched = popup() ?: activity.window.decorView
        touch(MotionEvent.ACTION_DOWN, x, y)
    }

    fun dragTo(x: Float, y: Float) = touch(MotionEvent.ACTION_MOVE, x, y)

    fun release(x: Float, y: Float) = touch(MotionEvent.ACTION_UP, x, y)

    /** False when this window has no use for Esc. */
    fun escape(): Boolean {
        val popup = popup()
        if (popup != null) {
            popup.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ESCAPE))
            popup.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ESCAPE))
            return true
        }
        return browser?.run { escape(); true } ?: false
    }

    /** The newest message box or drop-down list over the activity. Android gives each one a window of its own. */
    private fun popup(): View? = WindowInspector.getGlobalWindowViews().lastOrNull {
        val params = it.layoutParams as? LayoutParams
        params != null && it.windowVisibility == View.VISIBLE &&
            // Leaves out activities, and the cursor, which is a system window.
            params.type in LayoutParams.TYPE_BASE_APPLICATION + 1..LayoutParams.LAST_SUB_WINDOW &&
            params.flags and LayoutParams.FLAG_NOT_TOUCHABLE == 0
    }

    private fun touch(action: Int, x: Float, y: Float) {
        val window = touched ?: return
        val corner = IntArray(2).also(window::getLocationOnScreen)
        val event = MotionEvent.obtain(
            downAt, SystemClock.uptimeMillis(), action, x - corner[0], y - corner[1], 0,
        )
        event.source = InputDevice.SOURCE_TOUCHSCREEN
        window.dispatchTouchEvent(event)
        event.recycle()
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) touched = null
    }

    companion object {
        /** The window of ours that is on screen now, if any. */
        var current: WindowMouse? = null
    }
}
