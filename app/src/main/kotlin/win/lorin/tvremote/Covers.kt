package win.lorin.tvremote

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.graphics.drawable.BitmapDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.webkit.WebView
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** A dark screen with centred text and buttons that covers the web page. */
abstract class Cover(activity: Activity) : ScrollView(activity) {
    private val density = resources.displayMetrics.density
    private val column = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
    }

    init {
        setBackgroundColor(Look.background)
        isFillViewport = true
        isClickable = true // nothing may reach the page behind it
        defaultFocusHighlightEnabled = false // it would tint the whole screen
        addView(column, LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }

    protected fun clear() = column.removeAllViews()

    protected fun text(content: String, size: Float, color: Int = Look.text) = add(
        TextView(context).apply {
            text = content
            textSize = size
            gravity = Gravity.CENTER
            setTextColor(color)
        },
    )

    protected fun button(name: String, key: Look.Key, action: () -> Unit) =
        add(Look.button(context, name, key, action))

    protected fun add(view: View) =
        column.addView(view, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(12) })

    protected fun dp(size: Int) = (size * density).toInt()
}

/** The browser's first screen: the saved pages, a way to clear browsing data, and a fix for slow videos. */
@SuppressLint("ViewConstructor") // only made in code
class StartPage(
    activity: Activity,
    private val bookmarks: Bookmarks,
    private val icons: Icons,
    private val open: (String) -> Unit,
    private val clearData: () -> Unit,
) : Cover(activity) {
    /** Shows the saved pages as they are now. */
    fun refresh() {
        clear()
        text("TV Remote browser", 28f, Look.title)
        text("Send a link or a search from your phone. Pages you save with ☆ appear here.", 18f)
        val saved = bookmarks.all()
        if (saved.isNotEmpty()) add(GridLayout(context).apply {
            columnCount = COLUMNS
            for (page in saved) addView(entry(page), GridLayout.LayoutParams().apply {
                rowSpec = GridLayout.spec(GridLayout.UNDEFINED, GridLayout.TOP) // one- and two-line names in line
                width = dp(270)
                height = dp(56)
                setMargins(dp(7), dp(7), dp(7), dp(7))
            })
        })
        button("Clear browsing data", Look.Key.QUIET, clearData)
        add(slowVideoButton())
        val version = WebView.getCurrentWebViewPackage()?.versionName ?: "(unknown version)"
        text("Web engine: Android System WebView $version. If sites look broken, update it in the TV's app store.", 14f, Look.quietText)
    }

    private fun slowVideoButton() = Look.button(context, slowVideoLabel(), Look.Key.QUIET) {}.apply {
        setOnClickListener {
            Store.setFixSlowVideo(context, !Store.fixSlowVideo(context))
            text = slowVideoLabel()
            if (slowVideoNeedsRestart()) explainRestart()
        }
    }

    private fun slowVideoLabel() = "Fix slow videos: " + (if (Store.fixSlowVideo(context)) "on" else "off") +
        if (slowVideoNeedsRestart()) " (after a TV restart)" else ""

    private fun slowVideoNeedsRestart() = Store.fixSlowVideo(context) != App.fixingSlowVideo

    private fun explainRestart() {
        val on = Store.fixSlowVideo(context)
        AlertDialog.Builder(context)
            .setTitle("Restart the TV to turn this " + if (on) "on" else "off")
            .setMessage(
                "In the TV's settings, choose System › Restart. On some TVs it is under Device Preferences › About.\n\n" +
                    "Or unplug the TV, wait 10 seconds and plug it in again.\n\n" +
                    "Closing TV Remote or pressing the power button is not enough: the app keeps running." +
                    if (on) "\n\nWhile this is on, 4K videos may look less sharp and HDR may be lost." else "",
            )
            .setPositiveButton("OK", null)
            .show()
    }

    // All the same colour, so that the icons are what tells the pages apart.
    private fun entry(page: Bookmarks.Bookmark) = Look.button(context, page.name, Look.Key.PLAIN) { open(page.url) }.apply {
        val icon = BitmapDrawable(resources, icons.tile(page, dp(36)))
        setCompoundDrawablesRelativeWithIntrinsicBounds(icon, null, null, null)
        compoundDrawablePadding = dp(12)
        setPaddingRelative(dp(10), 0, dp(10), 0)
        gravity = Gravity.CENTER_VERTICAL or Gravity.START
        textSize = 15f
        maxLines = 2
        ellipsize = TextUtils.TruncateAt.END
    }

    private companion object {
        const val COLUMNS = 3
    }
}

/** Says why a page did not open. */
@SuppressLint("ViewConstructor") // only made in code
class ErrorPage(activity: Activity, private val retry: () -> Unit) : Cover(activity) {
    fun say(what: String, why: String) {
        clear()
        text(what, 28f, Look.title)
        text(why, 18f)
        button("Try again", Look.Key.GREEN, retry)
    }
}
