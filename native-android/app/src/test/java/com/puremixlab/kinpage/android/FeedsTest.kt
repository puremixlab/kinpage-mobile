package com.puremixlab.kinpage.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test

class FeedsTest {
    @Test
    fun discoversAnHttpsFeedAndKeepsOnlyHttpsArticleLinks() {
        val requests = mutableListOf<String>()
        val reader = FeedReader { url, _, _, _ ->
            requests.add(url)
            val reply = if (url.endsWith("/rss.xml")) {
                """
                <rss version="2.0"><channel><title>The Paper</title>
                <item><guid>one</guid><title>A first entry</title><link>/first</link>
                <description><![CDATA[<p>Visible</p><script>discard</script>]]></description></item>
                <item><guid>two</guid><title>Second</title><link>http://news.example/insecure</link></item>
                </channel></rss>
                """.trimIndent()
            } else """<html><link rel="alternate" type="application/rss+xml" href="/rss.xml"></html>"""
            HttpReply(200, reply)
        }
        val result = reader.load("https://news.example/")
        assertEquals(listOf("https://news.example/", "https://news.example/rss.xml"), requests)
        assertEquals("The Paper", result.title)
        assertEquals("https://news.example/first", result.entries.first().url)
        assertFalse(result.entries.first().body.contains("discard"))
        assertEquals("", result.entries.last().url)
    }

    @Test
    fun parsesAtomWithFeedAndEntryRelativePaths() {
        val atom = """
            <feed xmlns="http://www.w3.org/2005/Atom" xml:base="/posts/">
              <title>Letters</title><entry xml:base="2026/">
              <id>letter</id><title>Over the ridge</title><link rel="alternate" href="ridge/"/>
              <updated>2026-12-05T01:00:00Z</updated><content type="text">Plain note</content></entry>
            </feed>
        """.trimIndent()
        val item = parseFeed(atom, "https://news.example/feed")!!.entries.single()
        assertEquals("https://news.example/posts/2026/ridge/", item.url)
        assertEquals("Plain note", item.body)
        assertNotNull(item.publishedAt)
    }
}
