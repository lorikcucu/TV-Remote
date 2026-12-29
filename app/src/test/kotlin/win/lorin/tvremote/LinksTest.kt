package win.lorin.tvremote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinksTest {
    private fun check(input: String, url: String, kind: Links.Kind) =
        assertEquals(Links.Link(url, kind), Links.parse(input))

    @Test
    fun webLinks() {
        check(" https://example.com/a?b=c#d ", "https://example.com/a?b=c#d", Links.Kind.WEB)
        check("example.com", "https://example.com", Links.Kind.WEB)
        check("192.168.1.100:8123/lovelace", "https://192.168.1.100:8123/lovelace", Links.Kind.WEB)
        check("Look at this https://example.com/x now", "https://example.com/x", Links.Kind.WEB)
    }

    @Test
    fun youtube() {
        val watch = "https://www.youtube.com/watch?v=abc-123"
        check("https://youtu.be/abc-123?si=xyz", watch, Links.Kind.YOUTUBE)
        check("https://youtu.be/abc-123?si=xyz&t=42", "$watch&t=42", Links.Kind.YOUTUBE)
        check("https://m.youtube.com/shorts/abc-123", watch, Links.Kind.YOUTUBE)
        check("$watch&t=9s", "$watch&t=9s", Links.Kind.YOUTUBE)
        check("https://www.youtube.com/@someone", "https://www.youtube.com/@someone", Links.Kind.WEB)
        check("https://notyoutube.com/watch?v=a", "https://notyoutube.com/watch?v=a", Links.Kind.WEB)
    }

    @Test
    fun videoFiles() {
        check("http://nas.local/film.mkv?x=1", "http://nas.local/film.mkv?x=1", Links.Kind.VIDEO)
        check("https://example.com/?f=a.mp4", "https://example.com/?f=a.mp4", Links.Kind.WEB)
    }

    @Test
    fun everythingElseIsASearch() {
        assertNull(Links.parse("  "))
        check("cats & dogs", "https://www.google.com/search?q=cats+%26+dogs", Links.Kind.WEB)
        for (bad in listOf("javascript:alert(1)", "file:///sdcard/x", "intent://x#Intent;end")) {
            assertTrue(bad, Links.parse(bad)!!.url.startsWith("https://www.google.com/search?q="))
        }
    }
}
