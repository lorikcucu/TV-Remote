package win.lorin.tvremote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserTest {
    private var stored = ""
    private val bookmarks = Bookmarks({ stored }, { stored = it })

    @Test
    fun `saving a page twice removes it`() {
        assertTrue(bookmarks.toggle("https://a.example/", "A"))
        assertTrue(bookmarks.toggle("https://b.example/", "B"))
        assertTrue("https://a.example/" in bookmarks)
        assertFalse(bookmarks.toggle("https://a.example/", "A"))
        assertEquals(listOf(Bookmarks.Bookmark("https://b.example/", "B")), bookmarks.all())
    }

    @Test
    fun `a page title cannot add bookmarks`() {
        bookmarks.toggle("https://a.example/", "A\nhttps://evil.example/\tBank")
        assertEquals(1, bookmarks.all().size)
        assertFalse("https://evil.example/" in bookmarks)
    }

    @Test
    fun `a page without a title is saved under its address`() {
        bookmarks.toggle("https://a.example/", " ")
        assertEquals("a.example", bookmarks.all().single().name)
    }

    @Test
    fun `a page saved too early gets its title later, and keeps it`() {
        val url = "https://www.a.example/news"
        bookmarks.toggle(url, "www.a.example/news") // what the WebView says before it knows the title
        assertEquals("a.example/news", bookmarks.all().single().name)
        bookmarks.titled(url, "Today's news")
        bookmarks.titled(url, "Another title")
        bookmarks.titled("https://b.example/", "Not saved")
        assertEquals(listOf("Today's news"), bookmarks.all().map { it.name })
    }

    @Test
    fun `the letter comes from the name, or from the site when there is none`() {
        fun letter(url: String, title: String) = Bookmarks.Bookmark(url, title).letter
        assertEquals("W", letter("https://a.example/", "\"wikipedia\""))
        assertEquals("B", letter("https://www.bbc.example/", "https://www.bbc.example/"))
        assertEquals("É", letter("https://a.example/", "école"))
        assertEquals("?", letter("https://a.example/", "★"))
    }

    @Test
    fun `page state is one line of three values`() {
        val state = PageState("https://a.example/", "A\tB\nC", loading = true, canGoForward = true)
        assertEquals("10100\thttps://a.example/\tA B C", state.encode())
        assertEquals("00000\t\t", PageState().encode())
    }

    @Test
    fun `a very long address still fits in one message`() {
        val state = PageState("https://a.example/" + "é".repeat(100_000), "é".repeat(100_000))
        assertTrue(state.encode().toByteArray().size < 65_536)
    }

    @Test
    fun `zoom goes through round levels and stops at the ends`() {
        assertEquals(listOf(110, 90), listOf(Zoom.up(100), Zoom.down(100)))
        assertEquals(listOf(125, 100), listOf(Zoom.up(117), Zoom.down(104))) // after a page zoomed by itself
        assertEquals(listOf(400, 50), listOf(Zoom.up(400), Zoom.down(50)))
    }

    @Test
    fun `a short press of an arrow is one step, and holding it speeds up to a limit`() {
        assertEquals(0f, Glide.speed(150))
        assertTrue(Glide.speed(200) > 0f)
        assertTrue(Glide.speed(700) > Glide.speed(200))
        assertEquals(Glide.speed(1_200), Glide.speed(60_000))
    }

    @Test
    fun `desktop user agent keeps the engine and drops Android`() {
        val own = "Mozilla/5.0 (Linux; Android 13; TV Box Build/T1; wv) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Version/4.0 Chrome/140.0.7339.51 Mobile Safari/537.36"
        assertEquals(
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.7339.51 Safari/537.36",
            DesktopSite.userAgent(own),
        )
    }
}
