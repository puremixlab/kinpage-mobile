package com.puremixlab.kinpage.android

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteTest {
    private val desktopId = "e33d3cf0-549d-4e87-b162-05bb53a06b25"
    private val siteId = "2cfe81d0-0e72-48b0-9558-1968e1f17bdd"
    private val draftId = "17775cdf-6f78-4e70-a8f8-0f8e78c77de1"
    private val operationId = "aa2423e6-b8c8-4b9e-a49c-e07dd478c458"
    private val taskId = "cb99fede-9c84-4afa-bbf4-fbc196b971c1"
    private val relay = "https://connect.example"
    private val host = "a".repeat(64)
    private val code = "b".repeat(64)
    private val token = "c".repeat(64)
    private val pairLink = "kinpage://pair?v=1&relay=https%3A%2F%2Fconnect.example&host=$host&code=$code"
    private val connection = DesktopConnection.Relay(relay, host, desktopId, "Desktop", token)

    @Test
    fun pairingRejectsAmbiguousOrUntrustedLinks() {
        val parsed = pairingOffer(pairLink)
        assertEquals("$relay/remote/v1/desktops/$host", parsed.identity)
        assertEquals(code, parsed.code)
        for (invalid in listOf(
            "$pairLink&code=$code", "$pairLink#fragment",
            pairLink.replace("https%3A", "http%3A"),
            pairLink.replace("connect.example", "other%40connect.example"),
            pairLink.replace("connect.example", "connect.example%2Froute"),
            pairLink.replace("v=1", "v=2"), pairLink.replace("v=1", "v=%Q0"),
        )) assertEquals(Issue.PairLink, assertThrows(KinpageError::class.java) { pairingOffer(invalid) }.issue)
    }

    @Test
    fun lostPublicationReceiptReusesTargetOperationAndPhoto() {
        val local = Publication(draftId, connection.identity, desktopId, siteId, "Journal", " Field notes ",
            operationId, 9, null, null, "Body\n", "YXNk")
        val submitBodies = mutableListOf<String>()
        val client = DesktopClient { url, headers, body, _ ->
            assertEquals("${connection.mobileRoot}publish-tasks", url)
            assertEquals("Bearer $token", headers["Authorization"])
            assertEquals(desktopId, headers["X-Kinpage-Desktop-Id"])
            assertEquals(operationId, headers["Idempotency-Key"])
            submitBodies.add(body!!)
            if (submitBodies.size == 1) HttpReply(504, "") else HttpReply(200, sampleTask().toString())
        }
        assertEquals(Issue.Timeout, assertThrows(KinpageError::class.java) {
            client.submit(connection, local)
        }.issue)
        assertEquals(taskId, client.submit(connection, local).id)
        assertEquals(submitBodies.first(), submitBodies.last())
        val sent = JSONObject(submitBodies.last())
        assertEquals(draftId, sent.getString("articleId"))
        assertEquals(siteId, sent.getString("siteId"))
        assertEquals("Field notes", sent.getString("title"))
        assertEquals("Body\n", sent.getJSONObject("content").getString("markdown"))
        assertEquals("YXNk", sent.getJSONObject("content").getString("jpeg"))
    }

    @Test
    fun workspaceAndTaskResponsesArePinnedToDesktop() {
        val wrong = "adf8887b-601d-4e0f-b2a0-115dfa85e935"
        val wrongWorkspace = Workspace(wrong, emptyList(), true).toJson()
        val client = DesktopClient { _, _, _, _ -> HttpReply(200, wrongWorkspace.toString()) }
        assertEquals(Issue.WrongDesktop, assertThrows(KinpageError::class.java) { client.workspace(connection) }.issue)
        assertEquals(Issue.WrongDesktop, assertThrows(KinpageError::class.java) { parseTask(sampleTask(), wrong) }.issue)
    }

    @Test
    fun hostingIsShownForTheVerifiedVersionAndOnlyHttpsCanBeOpened() {
        val cid = "bafybeihdwdcefgh4dqkjv67uzcmw7ojee6xedzdetojuzjevtenxquvyku"
        val result = JSONObject().put("articleUrl", "http://connect.example/blog").put("cid", cid)
            .put("hosted", JSONObject().put("cid", "other").put("verifiedAt", 23))
        val data = sampleTask().put("status", "completed").put("result", result)
        val older = parseTask(data, desktopId)
        assertFalse(older.hosted)
        assertNull(older.articleUrl)
        result.getJSONObject("hosted").put("cid", cid)
        result.put("articleUrl", "https://connect.example/blog/")
        val verified = parseTask(data, desktopId)
        assertTrue(verified.hosted)
        assertEquals("https://connect.example/blog/", verified.articleUrl)
    }

    private fun sampleTask() = JSONObject().put("taskId", taskId).put("desktopId", desktopId)
        .put("siteId", siteId).put("articleId", draftId).put("title", "Field notes")
        .put("siteName", "Journal").put("source", "mobile").put("status", "accepted")
        .put("version", 1).put("updatedAt", 23)
}
