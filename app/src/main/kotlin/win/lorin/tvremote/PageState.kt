package win.lorin.tvremote

/** What the phone shows about the page in TV Remote's own browser. */
data class PageState(
    val url: String = "",
    val title: String = "",
    val loading: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val bookmarked: Boolean = false,
    val desktop: Boolean = false,
) {
    /** One line of tab-separated values. A page chooses its own title, so it must not be able to add any. */
    fun encode(): String {
        val flags = listOf(loading, canGoBack, canGoForward, bookmarked, desktop).joinToString("") { if (it) "1" else "0" }
        return listOf(flags, clean(url, 4_000), clean(title, 200)).joinToString("\t")
    }

    private fun clean(text: String, max: Int) = text.replace(Regex("""\p{Cntrl}+"""), " ").trim().take(max)
}
