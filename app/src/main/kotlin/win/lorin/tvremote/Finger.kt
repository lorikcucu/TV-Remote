package win.lorin.tvremote

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.accessibilityservice.GestureDescription.StrokeDescription
import android.graphics.Path
import android.graphics.PointF

/**
 * A virtual finger on the TV screen. Android only accepts whole gestures, so a live drag is
 * sent as a chain of short strokes, each continuing the previous one. Main thread only.
 */
class Finger(private val service: AccessibilityService, private val onRefused: () -> Unit) {
    private var down = false
    private var ending = false
    private var busy = false
    private var stroke: StrokeDescription? = null
    private var at = PointF()
    private var target = PointF()
    private var restart: Pair<PointF, PointF>? = null // where to touch down again, and drag to

    val isDown get() = down

    fun tap(x: Float, y: Float) {
        if (down) return
        val tap = StrokeDescription(line(PointF(x, y), PointF(x, y)), 0, TAP_MS)
        service.dispatchGesture(
            GestureDescription.Builder().addStroke(tap).build(),
            object : AccessibilityService.GestureResultCallback() {
                override fun onCancelled(gesture: GestureDescription) = onRefused()
            },
            null,
        )
    }

    fun press(x: Float, y: Float) {
        if (down) return
        down = true
        ending = false
        stroke = null
        at = PointF(x, y)
        target = PointF(x, y)
        pump()
    }

    fun dragTo(x: Float, y: Float) {
        target.set(x, y)
        pump()
    }

    /** Drags by an amount; at the screen's edge the finger lifts and starts again further back. */
    fun scrollBy(dx: Float, dy: Float, width: Float, height: Float) {
        val pending = restart
        if (pending != null) {
            pending.second.offset(dx, dy)
            return
        }
        val x = target.x + dx
        val y = target.y + dy
        if (x in width * EDGE..width * (1 - EDGE) && y in height * EDGE..height * (1 - EDGE)) {
            dragTo(x, y)
        } else {
            val from = PointF(
                if (dx > 0) width * .3f else if (dx < 0) width * .7f else target.x,
                if (dy > 0) height * .3f else if (dy < 0) height * .7f else target.y,
            )
            restart = from to PointF(from.x + dx, from.y + dy)
            ending = true
            pump()
        }
    }

    fun release() {
        restart = null
        if (!down) return
        ending = true
        pump()
    }

    private fun pump() {
        if (!down || busy) return
        val previous = stroke
        if (previous != null && at == target && !ending) return
        val last = ending
        val to = PointF(target.x, target.y)
        val path = line(at, to)
        val next = previous?.continueStroke(path, 0, SEGMENT_MS, !last)
            ?: StrokeDescription(path, 0, SEGMENT_MS, !last)
        busy = true
        val accepted = service.dispatchGesture(
            GestureDescription.Builder().addStroke(next).build(),
            object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gesture: GestureDescription) {
                    busy = false
                    at = to
                    stroke = next
                    if (last) lifted() else pump()
                }

                override fun onCancelled(gesture: GestureDescription) {
                    busy = false
                    restart = null
                    lifted()
                    onRefused()
                }
            },
            null,
        )
        if (!accepted) {
            busy = false
            down = false
            restart = null
        }
    }

    private fun lifted() {
        down = false
        stroke = null
        val (from, to) = restart ?: return
        restart = null
        press(from.x, from.y)
        dragTo(to.x, to.y)
    }

    private fun line(from: PointF, to: PointF) = Path().apply {
        moveTo(from.x, from.y)
        lineTo(to.x, to.y)
    }

    private companion object {
        const val TAP_MS = 50L
        const val SEGMENT_MS = 20L
        const val EDGE = .06f
    }
}
