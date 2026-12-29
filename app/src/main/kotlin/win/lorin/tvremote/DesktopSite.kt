package win.lorin.tvremote

/** Makes websites send the version they made for computers. */
object DesktopSite {
    /** How many CSS pixels wide a desktop page is laid out. */
    const val WIDTH = 1280

    private val platform = Regex("""\([^)]*Android[^)]*\)""")
    private val phoneParts = Regex("""\s(Version/\S+|Mobile)(?=\s)""")

    /** The WebView's own user agent, with its real version, as the same engine sends it on a Linux computer. */
    fun userAgent(own: String) = own.replaceFirst(platform, "(X11; Linux x86_64)").replace(phoneParts, "")
}
