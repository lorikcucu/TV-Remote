package win.lorin.tvremote

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.widget.Button

/** The colours of the TV screens. The phone page has the same ones at the top of index.html. */
object Look {
    val background = Color.rgb(21, 22, 29)
    val text = Color.WHITE
    val quietText = Color.rgb(180, 183, 198)
    val title = Color.rgb(245, 192, 43)
    val line = Color.rgb(61, 64, 82)
    val label = Color.argb(230, 42, 44, 57)

    /** Each kind of button has its own colour, like the coloured keys of a TV remote. */
    enum class Key(val fill: Int, val text: Int) {
        GREEN(Color.rgb(47, 180, 87), Color.rgb(4, 33, 13)),
        YELLOW(Color.rgb(245, 192, 43), Color.rgb(43, 31, 0)),
        PLAIN(Color.rgb(42, 44, 57), Color.WHITE),
        QUIET(Color.rgb(21, 22, 29), Color.rgb(180, 183, 198)),
    }

    fun button(context: Context, name: String, key: Key, action: () -> Unit) = Button(context).apply {
        val density = resources.displayMetrics.density
        fun shape(fill: Int, edge: Int) = GradientDrawable().apply {
            cornerRadius = 12 * density
            setColor(fill)
            setStroke((3 * density).toInt(), edge)
        }
        text = name
        isAllCaps = false
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(ColorStateList.valueOf(key.text))
        stateListAnimator = null
        background = StateListDrawable().apply {
            // The white edge shows which button the TV's own remote is on.
            addState(intArrayOf(android.R.attr.state_pressed), shape(key.fill and 0x00FFFFFF or (0xB0 shl 24), Color.WHITE))
            addState(intArrayOf(android.R.attr.state_focused), shape(key.fill, Color.WHITE))
            addState(intArrayOf(), shape(key.fill, if (key == Key.PLAIN || key == Key.QUIET) line else key.fill))
        }
        val side = (24 * density).toInt()
        setPadding(side, side / 3, side, side / 3)
        setOnClickListener { action() }
    }
}
