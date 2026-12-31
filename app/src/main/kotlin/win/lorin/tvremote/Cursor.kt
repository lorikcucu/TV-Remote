package win.lorin.tvremote

import android.accessibilityservice.AccessibilityService
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.os.Build
import android.view.Choreographer
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams

/** The arrow drawn on top of every app. Main thread only. */
class Cursor(service: AccessibilityService) {
    private val windows = service.getSystemService(WindowManager::class.java)
    private val density = service.resources.displayMetrics.density
    private val view = Arrow(service, density)
    private var frameWaiting = false
    private var attached = false
    private val hide = Runnable { view.visibility = View.INVISIBLE }

    val width: Float
    val height: Float
    var x: Float
        private set
    var y: Float
        private set

    init {
        val bounds = windows.maximumWindowMetrics.bounds
        width = bounds.width().toFloat()
        height = bounds.height().toFloat()
        x = width / 2
        y = height / 2
    }

    private val params = LayoutParams(
        (SIZE_DP * density).toInt(),
        (SIZE_DP * density).toInt(),
        LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCHABLE or
            LayoutParams.FLAG_LAYOUT_IN_SCREEN or LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.LEFT
        fitInsetsTypes = 0
        title = "TV Remote cursor"
        if (Build.VERSION.SDK_INT >= 34) setCanPlayMoveAnimation(false)
    }

    val isVisible get() = attached && view.visibility == View.VISIBLE

    /** True when it can't go any further up (-1) or down (1). */
    fun atEdge(direction: Int) = if (direction < 0) y <= 0f else y >= height - 1

    fun center() {
        x = width / 2
        y = height / 2
    }

    fun moveBy(dx: Float, dy: Float) {
        x = (x + dx).coerceIn(0f, width - 1)
        y = (y + dy).coerceIn(0f, height - 1)
        show()
    }

    fun show() {
        view.visibility = View.VISIBLE
        view.removeCallbacks(hide)
        view.postDelayed(hide, HIDE_AFTER_MS)
        if (frameWaiting) return
        frameWaiting = true
        // Several phone messages can arrive per frame; the window moves once.
        Choreographer.getInstance().postFrameCallback {
            frameWaiting = false
            params.x = x.toInt()
            params.y = y.toInt()
            if (attached) windows.updateViewLayout(view, params) else windows.addView(view, params)
            attached = true
        }
    }

    fun setPressed(pressed: Boolean) {
        view.alpha = if (pressed) .6f else 1f
    }

    fun flash() {
        setPressed(true)
        view.postDelayed({ setPressed(false) }, 90)
    }

    fun remove() {
        view.removeCallbacks(hide)
        if (attached) windows.removeView(view)
        attached = false
    }

    private class Arrow(service: AccessibilityService, density: Float) : View(service) {
        private val shape = Path().apply {
            moveTo(1f, 1f)
            lineTo(1f, 21f)
            lineTo(6f, 16.4f)
            lineTo(9.4f, 24f)
            lineTo(13f, 22.4f)
            lineTo(9.6f, 15f)
            lineTo(16.4f, 15f)
            close()
        }
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = 1.6f
            strokeJoin = Paint.Join.ROUND
        }
        private val scale = density

        override fun onDraw(canvas: Canvas) {
            canvas.scale(scale, scale)
            canvas.drawPath(shape, fill)
            canvas.drawPath(shape, edge)
        }
    }

    private companion object {
        const val SIZE_DP = 26
        const val HIDE_AFTER_MS = 6_000L
    }
}
