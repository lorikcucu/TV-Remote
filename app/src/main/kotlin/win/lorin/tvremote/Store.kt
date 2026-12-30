package win.lorin.tvremote

import android.content.Context
import java.io.File

object Store {
    const val PORT = 8090
    private const val PHONES = "phones"
    private const val BOOKMARKS = "bookmarks"
    private const val DESKTOP = "desktop"
    private const val FIX_SLOW_VIDEO = "fixSlowVideo"

    @Volatile
    private var pairing: Pairing? = null

    // There is no application context yet while the app itself is being set up.
    fun prefs(context: Context) =
        (context.applicationContext ?: context).getSharedPreferences("remote", Context.MODE_PRIVATE)

    fun bookmarks(context: Context): Bookmarks = prefs(context).let { prefs ->
        Bookmarks(
            load = { prefs.getString(BOOKMARKS, null).orEmpty() },
            save = { prefs.edit().putString(BOOKMARKS, it).apply() },
        )
    }

    fun icons(context: Context) = Icons(File(context.filesDir, "icons"))

    fun desktopSite(context: Context) = prefs(context).getBoolean(DESKTOP, false)

    fun setDesktopSite(context: Context, on: Boolean) = prefs(context).edit().putBoolean(DESKTOP, on).apply()

    /** Off unless someone turns it on; see App. */
    fun fixSlowVideo(context: Context) = prefs(context).getBoolean(FIX_SLOW_VIDEO, false)

    fun setFixSlowVideo(context: Context, on: Boolean) = prefs(context).edit().putBoolean(FIX_SLOW_VIDEO, on).apply()

    /** Shared by the service, which checks PINs, and the screen, which shows them. */
    @Synchronized
    fun pairing(context: Context): Pairing = pairing ?: prefs(context).let { prefs ->
        Pairing(
            load = { prefs.getStringSet(PHONES, emptySet()).orEmpty() },
            save = { prefs.edit().putStringSet(PHONES, it).apply() },
        ).also { pairing = it }
    }
}
