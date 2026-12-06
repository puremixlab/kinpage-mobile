package com.puremixlab.kinpage.android

import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import java.net.URI
import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

internal data class FeedEntry(
    val id: String, val title: String, val body: String, val format: String, val url: String, val publishedAt: Long?,
)

internal data class DownloadedFeed(val title: String, val url: String, val entries: List<FeedEntry>)

internal class FeedReader(private val transport: HttpsTransport = AndroidHttps) {
    fun load(raw: String, discover: Boolean = true): DownloadedFeed {
        val uri = httpsUri(raw.trim()) ?: throw KinpageError(Issue.Feed)
        val first = download(uri.toASCIIString().substringBefore('#'))
        parseFeed(first.second, first.first)?.let { return it }
        if (discover && htmlDocument.containsMatchIn(first.second.take(2048))) {
            val document = Jsoup.parse(first.second, first.first)
            val base = relativeHttps(document.selectFirst("base[href]")?.attr("href").orEmpty(), first.first) ?: first.first
            val links = document.select("link[rel][type][href]").asSequence()
                .filter { element ->
                    element.attr("rel").lowercase().split(Regex("\\s+")).contains("alternate") &&
                        element.attr("type").lowercase().substringBefore(';') in feedTypes
                }
                .mapNotNull { relativeHttps(it.attr("href"), base) }.distinct().take(2).toList()
            val home = first.first.substringBefore('?').let {
                if (!it.endsWith('/') && !it.substringAfterLast('/').contains('.')) "$it/" else it
            }
            val alternatives = (links + relativeHttps("planet.json", home)).filterNotNull().distinct()
            for (url in alternatives.filterNot { it == first.first }) {
                try {
                    val next = download(url)
                    parseFeed(next.second, next.first)?.let { return it }
                } catch (_: KinpageError) {
                    // A page can advertise multiple independent sources.
                }
            }
        }
        throw KinpageError(Issue.Feed)
    }

    private fun download(first: String): Pair<String, String> {
        var url = first
        repeat(5) {
            val response = transport.send(url, mapOf(
                "Accept" to "application/rss+xml, application/atom+xml, application/feed+json, application/json, text/html, */*",
            ), null, 4 * 1024 * 1024)
            if (response.code in 200..299) return url to response.text
            if (response.code !in redirects) throw KinpageError(Issue.Feed)
            url = relativeHttps(response.location.orEmpty(), url)?.substringBefore('#') ?: throw KinpageError(Issue.Feed)
        }
        throw KinpageError(Issue.Feed)
    }

    private companion object {
        val htmlDocument = Regex("<html[\\s>]|<!doctype html|<link[\\s>]", RegexOption.IGNORE_CASE)
        val redirects = setOf(301, 302, 303, 307, 308)
        val feedTypes = setOf("application/rss+xml", "application/atom+xml", "application/feed+json", "application/json")
    }
}

private fun relativeHttps(value: String, base: String): String? {
    val raw = value.trim().takeIf { it.isNotEmpty() } ?: return null
    val resolved = runCatching { URI(base).resolve(raw).toString() }.getOrNull() ?: return null
    return httpsUri(resolved)?.toASCIIString()
}

internal fun parseFeed(raw: String, url: String): DownloadedFeed? {
    val body = raw.trim().removePrefix("\uFEFF").trimStart()
    val parsed = when {
        body.startsWith('{') -> parseJsonFeed(body, url)
        body.startsWith('<') -> parseXmlFeed(body, url)
        else -> null
    } ?: return null
    return DownloadedFeed(parsed.first.ifBlank { URI(url).host }, url, parsed.second.distinctBy { it.id })
}

private fun parseJsonFeed(raw: String, url: String): Pair<String, List<FeedEntry>>? {
    val json = runCatching { JSONObject(raw) }.getOrNull() ?: return null
    val items = json.optJSONArray("items")
    if (json.string("version")?.startsWith("https://jsonfeed.org/version/") == true && items != null) {
        return label(json.string("title").orEmpty()) to items.entries().mapNotNull { entry ->
            story(entry.string("id").orEmpty(), label(entry.string("title").orEmpty()),
                entry.string("content_text").orEmpty().trim()
                    .ifBlank { htmlText(entry.string("content_html").orEmpty()) }
                    .ifBlank { entry.string("summary").orEmpty() },
                "text", relativeHttps((entry.string("url") ?: entry.string("external_url")).orEmpty(), url).orEmpty(),
                date(entry.string("date_published") ?: entry.string("date_modified")),
            )
        }
    }
    val articles = json.optJSONArray("articles") ?: return null
    val name = json.string("name")?.takeIf { it.isNotBlank() } ?: return null
    return label(name) to articles.entries().mapNotNull { entry ->
        val id = entry.string("id").orEmpty()
        val markdown = entry.string("content").orEmpty()
        val articlePath = entry.string("link")?.takeIf { it.isNotBlank() }
            ?: id.takeIf { it.isNotEmpty() }?.let { URI(null, null, "/$it/", null).rawPath }
        val articleUrl = relativeHttps(entry.string("externalLink").orEmpty(), url)
            ?: relativeHttps(articlePath.orEmpty().let { if (it.startsWith("//")) it else it.removePrefix("/") }, url)
        val time = entry.opt("created") ?: entry.opt("modified")
        story(id, label(entry.string("title").orEmpty()),
            markdown.ifBlank { htmlText(entry.string("contentRendered").orEmpty()) },
            if (markdown.isBlank()) "text" else "markdown", articleUrl.orEmpty(),
            if (time is Number) ((time.toDouble() + 978307200) * 1000)
                .takeIf { it.isFinite() && kotlin.math.abs(it) <= 8.64e15 }?.toLong() else date(time as? String),
        )
    }
}

private fun parseXmlFeed(raw: String, url: String): Pair<String, List<FeedEntry>>? {
    val root = Jsoup.parse(raw, url, Parser.xmlParser()).children().firstOrNull() ?: return null
    val kind = root.localName()
    val atom = kind == "feed"
    if (!atom && kind != "rss" && kind != "rdf") return null
    val channel = if (atom) root else root.child("channel") ?: return null
    val base = channel.feedBase(root.feedBase(url))
    val parent = if (kind == "rdf") root else channel
    val itemName = if (atom) "entry" else "item"
    return label(channel.field("title")) to parent.children().asSequence()
        .filter { it.localName() == itemName }.take(100).mapNotNull { entry ->
            val entryBase = entry.feedBase(base)
            val link = if (atom) entry.children().firstOrNull {
                it.localName() == "link" && it.attr("rel").let { rel -> rel.isEmpty() || rel == "alternate" }
            } else null
            val path = link?.attr("href") ?: entry.field("link")
            val text = entry.children().firstOrNull { it.tagName().equals("content:encoded", true) }
                ?: entry.child("content") ?: entry.child("description") ?: entry.child("summary")
            val body = text?.let {
                val value = if (it.children().isEmpty()) it.wholeText() else it.html()
                if (it.attr("type") == "text") value.trim() else htmlText(value)
            }.orEmpty()
            val timestamp = if (atom) entry.field("published").ifBlank { entry.field("updated") }
                else entry.field("pubdate").ifBlank { entry.field("date") }
            story(entry.field(if (atom) "id" else "guid"), label(entry.field("title")), body, "text",
                relativeHttps(path, link?.feedBase(entryBase) ?: entryBase).orEmpty(), date(timestamp))
        }.toList()
}

private fun Element.localName() = tagName().lowercase(Locale.ROOT).substringAfterLast(':')
private fun Element.child(name: String): Element? = children().firstOrNull { it.localName() == name }
private fun Element.field(name: String) = child(name)?.wholeText()?.trim().orEmpty()
private fun Element.feedBase(base: String) = relativeHttps(attr("xml:base"), base) ?: base
private fun JSONArray.entries(): List<JSONObject> = (0 until minOf(100, length())).mapNotNull(::optJSONObject)

private fun story(id: String, title: String, body: String, format: String, url: String, date: Long?): FeedEntry? {
    if (title.isEmpty() && body.isEmpty() && url.isEmpty()) return null
    val key = id.ifBlank { url.ifBlank { JSONArray(listOf(title, date, body.take(120))).toString() } }
    return FeedEntry(key.take(2048), title, body.take(60_000), format, url, date)
}

private fun date(value: String?): Long? {
    val raw = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return runCatching { Instant.parse(raw).toEpochMilli() }.getOrNull()
        ?: runCatching { ZonedDateTime.parse(raw, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() }.getOrNull()
        ?: runCatching { ZonedDateTime.parse(raw).toInstant().toEpochMilli() }.getOrNull()
}

private fun label(raw: String): String = htmlText(raw).replace(Regex("\\s+"), " ").take(240)

private fun htmlText(raw: String): String {
    val body = Jsoup.parseBodyFragment(raw.take(120_000)).body()
    body.select("script,style,head,template,noscript,svg").remove()
    return body.wholeText().lines().joinToString("\n") { it.trim() }
        .replace(Regex("\n{3,}"), "\n\n").trim()
}
