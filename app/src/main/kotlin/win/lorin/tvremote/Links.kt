package win.lorin.tvremote

import java.net.URLEncoder

/** Turns whatever the phone sent into a web address the TV can open. */
object Links {
    enum class Kind { YOUTUBE, VIDEO, WEB }

    data class Link(val url: String, val kind: Kind)

    private val httpUrl = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)
    private val bareAddress = Regex("""^(localhost|[\w-]+(\.[\w-]+)+)(:\d{1,5})?([/?#]\S*)?$""")
    private val hostPart = Regex("""^https?://(?:[^/?#]*@)?([^/?#:]+)""", RegexOption.IGNORE_CASE)
    private val videoFile = Regex("""\.(mp4|mkv|webm|avi|mov|m3u8|mpd)$""", RegexOption.IGNORE_CASE)
    private val youtubePath = Regex("""^/(?:shorts|live|embed)/([\w-]+)""")

    /** Only http(s) ever comes out of here; anything else becomes a web search. */
    fun parse(input: String): Link? {
        val text = input.trim()
        if (text.isEmpty()) return null
        val url = httpUrl.find(text)?.value
            ?: if (bareAddress.matches(text)) "https://$text"
            else "https://www.google.com/search?q=" + URLEncoder.encode(text, "UTF-8")

        val host = hostPart.find(url)?.groupValues?.get(1)?.lowercase() ?: return null
        val path = url.substringAfter("://").substringBefore('#').substringBefore('?')
            .let { if ('/' in it) "/" + it.substringAfter('/') else "/" }

        youtubeVideo(host, path, url)?.let { return Link(it, Kind.YOUTUBE) }
        return Link(url, if (videoFile.containsMatchIn(path)) Kind.VIDEO else Kind.WEB)
    }

    private fun youtubeVideo(host: String, path: String, url: String): String? {
        val bare = host.removePrefix("www.").removePrefix("m.")
        val id = when (bare) {
            "youtu.be" -> path.trim('/').takeIf { it.isNotEmpty() }
            "youtube.com" -> youtubePath.find(path)?.groupValues?.get(1)
                ?: return if (path == "/watch" || path == "/playlist") url else null
            else -> null
        } ?: return null
        val start = Regex("""[?&](t=[\w]+)""").find(url)?.groupValues?.get(1)
        return "https://www.youtube.com/watch?v=$id" + if (start != null) "&$start" else ""
    }
}
