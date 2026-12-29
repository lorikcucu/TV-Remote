package win.lorin.tvremote

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

/** Opens links in the right app: our own browser, or the apps for YouTube and video files. */
class Opener(private val context: Context) {
    /** Returns a message for the phone. */
    fun open(input: String): String {
        val link = Links.parse(input) ?: return "Nothing to open"
        val opened = when (link.kind) {
            Links.Kind.YOUTUBE -> start(link.url, "com.google.android.youtube.tv")
            Links.Kind.VIDEO -> start(link.url, "org.videolan.vlc", "video/*")
            Links.Kind.WEB -> false
        } || start(link.url, context.packageName)
        return if (opened) "Sent to TV" else "No app on the TV can open this link"
    }

    /** Opens our own browser without a link, which shows its start page. */
    fun openStartPage() = context.startActivity(
        Intent(context, BrowserActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )

    private fun start(url: String, app: String, type: String? = null): Boolean {
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(Uri.parse(url), type)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (app == context.packageName) intent.setClass(context, BrowserActivity::class.java) else intent.setPackage(app)
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }
}
