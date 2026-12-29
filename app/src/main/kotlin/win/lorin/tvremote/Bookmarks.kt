package win.lorin.tvremote

/** The pages saved for the browser's start page, oldest first. */
class Bookmarks(private val load: () -> String, private val save: (String) -> Unit) {
    data class Bookmark(val url: String, val title: String) {
        /** The page's title, or its address when it has none. */
        val name get() = if (title == url) url.substringAfter("://").removePrefix("www.").removeSuffix("/") else title

        /** Stands in for the site's icon. */
        val letter: String
            get() {
                val at = name.indices.firstOrNull { Character.isLetterOrDigit(name.codePointAt(it)) } ?: return "?"
                return String(Character.toChars(name.codePointAt(at))).uppercase()
            }
    }

    fun all(): List<Bookmark> = load().lines().filter { it.isNotBlank() }
        .map { Bookmark(it.substringBefore('\t'), it.substringAfter('\t', "")) }

    operator fun contains(url: String) = all().any { it.url == url }

    /** Adds the page, or removes it when it is already saved. True when it is now saved. */
    fun toggle(url: String, title: String): Boolean {
        val before = all()
        val rest = before.filterNot { it.url == url }
        val added = rest.size == before.size
        store(if (added) rest + Bookmark(url, clean(url, title)) else rest)
        return added
    }

    /** Names a page that was saved before its title was known. */
    fun titled(url: String, title: String) {
        val all = all()
        val name = clean(url, title)
        if (name == url || all.none { it.url == url && it.title == url }) return
        store(all.map { if (it.url == url) Bookmark(url, name) else it })
    }

    private fun store(pages: List<Bookmark>) = save(pages.joinToString("\n") { "${it.url}\t${it.title}" })

    /** One line; the address when there is no title, or when the WebView passes off the address as one. */
    private fun clean(url: String, title: String): String {
        val name = title.replace(Regex("""\p{Cntrl}+"""), " ").trim()
        return if (name.isEmpty() || '/' in name && name.substringAfter("://") in url) url else name
    }
}
