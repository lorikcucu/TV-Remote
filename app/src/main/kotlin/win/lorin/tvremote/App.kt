package win.lorin.tvremote

import android.app.Application
import android.content.Context
import android.content.res.Configuration

/**
 * Fixes slow videos in the browser, for TVs where that setting is on.
 *
 * On a TV, WebView shows a video directly on the screen, but gives that up for good once the video was scrolled away,
 * faded or behind a blur. It then copies every frame, which takes some TVs up to 3 seconds and holds up the cursor too.
 * When WebView doesn't know that it runs on a TV, it draws videos in a way that has neither problem.
 */
class App : Application() {
    override fun attachBaseContext(base: Context) {
        fixingSlowVideo = Store.fixSlowVideo(base)
        super.attachBaseContext(if (fixingSlowVideo) hideTv(base) else base)
    }

    // WebView looks at its own package's context, which it gets from here. It does so once, when it is first used.
    override fun createPackageContext(packageName: String, flags: Int): Context =
        super.createPackageContext(packageName, flags).let { if (fixingSlowVideo) hideTv(it) else it }

    private fun hideTv(context: Context): Context {
        val notTv = Configuration().apply { uiMode = Configuration.UI_MODE_TYPE_NORMAL }
        return context.createConfigurationContext(notTv)
    }

    companion object {
        /**
         * What the setting was when the app started, which is what counts until it starts again. Closing the app is
         * not enough for that: the accessibility service keeps it running.
         */
        var fixingSlowVideo = false
            private set
    }
}
