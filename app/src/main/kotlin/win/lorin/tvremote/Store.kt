package win.lorin.tvremote

import android.content.Context
import java.io.File

object Store {
    const val PORT = 8090
    private const val PHONES = "phones"
    private const val BOOKMARKS = "bookmarks"
    private const val DESKTOP = "desktop"

    @Volatile
    private var pairing: Pairing? = null

    fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("remote", Context.MODE_PRIVATE)

    fun bookmarks(context: Context): Bookmarks = prefs(context).let { prefs ->
        Bookmarks(
            load = { prefs.getString(BOOKMARKS, null).orEmpty() },
            save = { prefs.edit().putString(BOOKMARKS, it).apply() },
        )
    }

    fun icons(context: Context) = Icons(File(context.filesDir, "icons"))

    fun desktopSite(context: Context) = prefs(context).getBoolean(DESKTOP, false)

    fun setDesktopSite(context: Context, on: Boolean) = prefs(context).edit().putBoolean(DESKTOP, on).apply()

    /** Shared by the service, which checks PINs, and the screen, which shows them. */
    @Synchronized
    fun pairing(context: Context): Pairing = pairing ?: prefs(context).let { prefs ->
        Pairing(
            load = { prefs.getStringSet(PHONES, emptySet()).orEmpty() },
            save = { prefs.edit().putStringSet(PHONES, it).apply() },
        ).also { pairing = it }
    }
}
