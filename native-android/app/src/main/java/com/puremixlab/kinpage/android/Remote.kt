package com.puremixlab.kinpage.android

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URLDecoder
import java.security.SecureRandom
import java.util.Base64
import java.util.Locale
import javax.net.ssl.HttpsURLConnection

private val hexKey = Regex("[a-f0-9]{64}")
private val uuidPattern = Regex("[a-fA-F0-9]{8}(-[a-fA-F0-9]{4}){3}-[a-fA-F0-9]{12}")
private val unsupportedCharacters = Regex("[\\p{Cntrl}\\\\]")
private val cidPattern = Regex("(?:Qm[1-9A-HJ-NP-Za-km-z]{44}|[bBkKzZ][a-zA-Z0-9]{9,255})")
private const val desktopResponseLimit = 256 * 1024
internal const val requestLimit = 1024 * 1024
internal const val photoLimit = 512 * 1024

internal enum class Issue {
    PairLink, PairCode, DeviceLimit, Name, Address, Authentication, Offline, Timeout, Unsupported,
    WrongDesktop, UnknownTask, Conflict, Site, Publication, Response, Photo, Storage, Feed
}

internal class KinpageError(val issue: Issue) : Exception(issue.name)

internal fun httpsUri(raw: String): URI? {
    if (raw.length > 4096 || unsupportedCharacters.containsMatchIn(raw)) return null
    val uri = runCatching { URI(raw) }.getOrNull() ?: return null
    return uri.takeIf {
        it.scheme.equals("https", true) && !it.host.isNullOrEmpty() && it.rawUserInfo == null &&
            (it.port == -1 || it.port in 1..65535)
    }
}

internal fun httpsOrigin(raw: String): String? {
    val uri = httpsUri(raw.trim()) ?: return null
    if (uri.rawPath !in setOf("", "/") || uri.rawQuery != null || uri.rawFragment != null) return null
    val port = if (uri.port in setOf(-1, 443)) "" else ":${uri.port}"
    return "https://${uri.host.lowercase(Locale.ROOT)}$port".takeIf { it.length <= 255 }
}

internal fun uuid(value: String?): String? = value?.takeIf(uuidPattern::matches)?.lowercase(Locale.ROOT)

internal data class PairingOffer(val origin: String, val host: String, val code: String) {
    val identity: String get() = "$origin/remote/v1/desktops/$host"
}

internal fun pairingOffer(raw: String): PairingOffer {
    val value = raw.trim()
    val prefix = "kinpage://pair?"
    if (!value.startsWith(prefix) || value.length > 1024 || '#' in value ||
        unsupportedCharacters.containsMatchIn(value)
    ) throw KinpageError(Issue.PairLink)
    val parts = value.removePrefix(prefix).split('&')
    val fields = try {
        parts.associate { part ->
            val key = part.substringBefore('=')
            key to URLDecoder.decode(part.substringAfter('=', ""), Charsets.UTF_8.name())
        }
    } catch (_: IllegalArgumentException) {
        throw KinpageError(Issue.PairLink)
    }
    if (parts.size != 4 || fields.keys != setOf("v", "relay", "host", "code") || fields["v"] != "1") {
        throw KinpageError(Issue.PairLink)
    }
    return PairingOffer(
        fields["relay"]?.takeIf { it == it.trim() }?.let(::httpsOrigin) ?: throw KinpageError(Issue.PairLink),
        fields["host"]?.takeIf(hexKey::matches) ?: throw KinpageError(Issue.PairLink),
        fields["code"]?.takeIf(hexKey::matches) ?: throw KinpageError(Issue.PairLink),
    )
}

internal fun deviceToken(): String = ByteArray(32).also(SecureRandom()::nextBytes)
    .joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }

internal fun validDeviceName(raw: String): String = raw.trim().takeIf {
    it.isNotEmpty() && it.toByteArray().size <= 160 && it.none { character -> character.isISOControl() }
} ?: throw KinpageError(Issue.Name)

internal sealed interface DesktopConnection {
    val identity: String
    val name: String
    val mobileRoot: String
    fun authorization(): String

    class Relay(
        val origin: String,
        val host: String,
        val desktopId: String,
        override val name: String,
        val token: String,
    ) : DesktopConnection {
        override val identity = "$origin/remote/v1/desktops/$host"
        override val mobileRoot = "$identity/mobile/"
        override fun authorization() = "Bearer $token"
    }

    class Direct(val origin: String, val username: String, val password: String) : DesktopConnection {
        override val identity = origin
        override val name = origin
        override val mobileRoot = "$origin/v0/mobile/"
        override fun authorization(): String {
            val credentials = "$username:$password".toByteArray()
            return "Basic ${Base64.getEncoder().encodeToString(credentials)}"
        }
    }
}

internal fun directConnection(rawOrigin: String, rawName: String, password: String): DesktopConnection.Direct {
    val origin = httpsOrigin(rawOrigin) ?: throw KinpageError(Issue.Address)
    val username = rawName.trim()
    if (username.isEmpty() || password.isEmpty() || ':' in username ||
        username.any(Char::isISOControl) || password.any(Char::isISOControl)
    ) throw KinpageError(Issue.Authentication)
    return DesktopConnection.Direct(origin, username, password)
}

internal fun relayConnection(
    origin: String, host: String, desktopId: String?, name: String, token: String,
): DesktopConnection.Relay {
    if (httpsOrigin(origin) != origin || !hexKey.matches(host) || !hexKey.matches(token)) {
        throw KinpageError(Issue.Response)
    }
    return DesktopConnection.Relay(
        origin, host, uuid(desktopId) ?: throw KinpageError(Issue.Response), validDeviceName(name), token,
    )
}

internal data class Site(val id: String, val name: String, val canPublish: Boolean)

internal data class Workspace(val desktopId: String, val sites: List<Site>, val supportsImages: Boolean) {
    fun toJson() = JSONObject().put("desktopId", desktopId).put("publishTasksVersion", 1)
        .put("publishImagesVersion", if (supportsImages) 1 else 0)
        .put("sites", JSONArray(sites.map {
            JSONObject().put("id", it.id).put("name", it.name).put("canPublish", it.canPublish)
        }))
}

internal enum class TaskStatus {
    accepted, publishing, verifying, completed, failed;
    val finished: Boolean get() = this == completed || this == failed
}

internal data class PublishTask(
    val id: String,
    val desktopId: String,
    val siteId: String,
    val siteName: String,
    val articleId: String?,
    val title: String,
    val source: String,
    val status: TaskStatus,
    val version: Long,
    val updatedAt: Long,
    val articleUrl: String?,
    val cid: String?,
    val hosted: Boolean,
    val failure: String?,
    val snapshot: String,
)

internal fun jsonObject(raw: String): JSONObject = try {
    JSONObject(raw)
} catch (_: JSONException) {
    throw KinpageError(Issue.Response)
}

internal fun JSONObject.string(key: String): String? = opt(key) as? String
internal fun JSONObject.wholeNumber(key: String): Long? {
    val number = opt(key) as? Number ?: return null
    val value = number.toLong()
    return value.takeIf { number.toDouble() == value.toDouble() && it in 0..8_640_000_000_000_000L }
}

internal fun JSONArray.objects(): List<JSONObject> = (0 until length()).map {
    optJSONObject(it) ?: throw KinpageError(Issue.Response)
}

internal fun parseWorkspace(json: JSONObject): Workspace {
    val desktopId = uuid(json.string("desktopId")) ?: throw KinpageError(Issue.Unsupported)
    if (json.wholeNumber("publishTasksVersion") != 1L) throw KinpageError(Issue.Unsupported)
    val sites = json.optJSONArray("sites")?.objects() ?: throw KinpageError(Issue.Unsupported)
    return Workspace(desktopId, sites.map {
        Site(
            uuid(it.string("id")) ?: throw KinpageError(Issue.Response),
            it.string("name") ?: throw KinpageError(Issue.Response),
            it.opt("canPublish") as? Boolean ?: throw KinpageError(Issue.Response),
        )
    }, json.wholeNumber("publishImagesVersion") == 1L)
}

internal fun parseTask(json: JSONObject, expectedDesktop: String): PublishTask {
    val desktop = uuid(json.string("desktopId")) ?: throw KinpageError(Issue.Response)
    if (desktop != expectedDesktop) throw KinpageError(Issue.WrongDesktop)
    val source = json.string("source")?.takeIf { it == "desktop" || it == "mobile" }
        ?: throw KinpageError(Issue.Response)
    val status = TaskStatus.entries.find { it.name == json.string("status") } ?: throw KinpageError(Issue.Response)
    val articleId = uuid(json.string("articleId"))
    if ((json.has("articleId") || source == "mobile") && articleId == null) throw KinpageError(Issue.Response)
    val result = json.optJSONObject("result")
    val cid = result?.string("cid")?.takeIf(cidPattern::matches)
    val hosted = result?.optJSONObject("hosted")
    val failure = json.optJSONObject("failure")
    if (status == TaskStatus.failed && (failure?.string("code") == null || failure.string("message") == null)) {
        throw KinpageError(Issue.Response)
    }
    return PublishTask(
        uuid(json.string("taskId")) ?: throw KinpageError(Issue.Response), desktop,
        uuid(json.string("siteId")) ?: throw KinpageError(Issue.Response),
        json.string("siteName") ?: throw KinpageError(Issue.Response), articleId,
        json.string("title") ?: throw KinpageError(Issue.Response), source, status,
        json.wholeNumber("version")?.takeIf { it > 0 } ?: throw KinpageError(Issue.Response),
        json.wholeNumber("updatedAt") ?: throw KinpageError(Issue.Response),
        result?.string("articleUrl")?.let(::httpsUri)?.toASCIIString(), cid,
        cid != null && hosted?.string("cid") == cid && hosted?.wholeNumber("verifiedAt") != null,
        failure?.string("message"), json.toString(),
    )
}

internal data class HttpReply(val code: Int, val text: String, val location: String? = null)

internal fun interface HttpsTransport {
    fun send(url: String, headers: Map<String, String>, body: String?, maxBytes: Int): HttpReply
}

internal object AndroidHttps : HttpsTransport {
    override fun send(url: String, headers: Map<String, String>, body: String?, maxBytes: Int): HttpReply {
        val target = httpsUri(url) ?: throw KinpageError(Issue.Address)
        val connection = target.toURL().openConnection() as HttpsURLConnection
        connection.instanceFollowRedirects = false
        connection.useCaches = false
        connection.connectTimeout = 12_000
        connection.readTimeout = 12_000
        headers.forEach(connection::setRequestProperty)
        try {
            if (body != null) {
                val bytes = body.toByteArray()
                if (bytes.size > requestLimit) throw KinpageError(Issue.Publication)
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setFixedLengthStreamingMode(bytes.size)
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(bytes) }
            }
            val code = connection.responseCode
            val location = connection.getHeaderField("Location")
            if (code !in 200..299) return HttpReply(code, "", location)
            val deadline = System.nanoTime() + 12_000_000_000L
            val text = connection.inputStream.use { stream ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val count = stream.read(buffer)
                    if (count < 0) break
                    if (System.nanoTime() > deadline) throw KinpageError(Issue.Timeout)
                    if (output.size() + count > maxBytes) throw KinpageError(Issue.Response)
                    output.write(buffer, 0, count)
                }
                output.toString(Charsets.UTF_8.name())
            }
            return HttpReply(code, text, location)
        } catch (_: SocketTimeoutException) {
            throw KinpageError(Issue.Timeout)
        } catch (_: IOException) {
            throw KinpageError(Issue.Offline)
        } finally {
            connection.disconnect()
        }
    }
}

internal class DesktopClient(private val transport: HttpsTransport = AndroidHttps) {
    fun pair(offer: PairingOffer, token: String, name: String): DesktopConnection.Relay {
        val body = JSONObject().put("code", offer.code).put("name", validDeviceName(name))
        val reply = transport.send(
            offer.identity + "/pair", headers("Bearer $token"), body.toString(), 4096,
        )
        when (reply.code) {
            403 -> throw KinpageError(Issue.PairCode)
            409 -> throw KinpageError(Issue.DeviceLimit)
        }
        val result = checked(reply)
        if (result.string("hostId") != offer.host) throw KinpageError(Issue.WrongDesktop)
        return relayConnection(offer.origin, offer.host, result.string("desktopId"), result.string("name").orEmpty(), token)
    }

    fun workspace(desktop: DesktopConnection): Workspace {
        val workspace = parseWorkspace(checked(request(desktop, "workspace")))
        if (desktop is DesktopConnection.Relay && workspace.desktopId != desktop.desktopId) {
            throw KinpageError(Issue.WrongDesktop)
        }
        return workspace
    }

    fun tasks(desktop: DesktopConnection, desktopId: String): List<PublishTask> {
        val json = checked(request(desktop, "publish-tasks?limit=50", desktopId))
        return (json.optJSONArray("tasks")?.objects() ?: throw KinpageError(Issue.Response))
            .map { parseTask(it, desktopId) }
    }

    fun task(desktop: DesktopConnection, desktopId: String, id: String): PublishTask {
        if (uuid(id) == null) throw KinpageError(Issue.UnknownTask)
        val json = checked(request(desktop, "publish-tasks/$id", desktopId), Issue.UnknownTask)
        return parseTask(json, desktopId).also { if (it.id != id) throw KinpageError(Issue.Response) }
    }

    fun submit(desktop: DesktopConnection, publication: Publication): PublishTask {
        if (desktop.identity != publication.identity) throw KinpageError(Issue.WrongDesktop)
        val reply = request(desktop, "publish-tasks", publication.desktopId, publication.operationId, publication.body())
        val json = checked(reply)
        if (reply.code !in setOf(200, 202)) throw KinpageError(Issue.Response)
        val task = parseTask(json, publication.desktopId)
        if (task.articleId != uuid(publication.draftId) || task.siteId != uuid(publication.siteId) || task.source != "mobile") {
            throw KinpageError(Issue.Response)
        }
        return task
    }

    private fun request(
        desktop: DesktopConnection, path: String, desktopId: String? = null,
        operationId: String? = null, body: String? = null,
    ): HttpReply {
        val headers = headers(desktop.authorization()).toMutableMap()
        desktopId?.let { headers["X-Kinpage-Desktop-Id"] = it }
        operationId?.let { headers["Idempotency-Key"] = it }
        return transport.send(desktop.mobileRoot + path, headers, body, desktopResponseLimit)
    }

    private fun headers(authorization: String) = mapOf(
        "Authorization" to authorization, "Accept" to "application/json", "Cache-Control" to "no-store",
    )

    private fun checked(reply: HttpReply, missing: Issue = Issue.Unsupported): JSONObject {
        if (reply.code in 200..299) return jsonObject(reply.text)
        throw KinpageError(when (reply.code) {
            401, 403 -> Issue.Authentication
            404 -> missing
            409 -> Issue.Conflict
            410 -> Issue.Site
            412 -> Issue.WrongDesktop
            413, 422 -> Issue.Publication
            503 -> Issue.Offline
            504 -> Issue.Timeout
            else -> Issue.Response
        })
    }
}
