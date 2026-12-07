package com.puremixlab.kinpage.android

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONObject
import java.io.File
import java.util.UUID

internal data class Draft(
    val id: String,
    val title: String,
    val content: String,
    val photo: String?,
    val updatedAt: Long,
    val siteName: String?,
    val publishedAt: Long?,
    val locked: Boolean,
    val preview: String = content.take(180),
    val charCount: Int = content.trim().length,
    val hasPhoto: Boolean = photo != null,
)

internal data class Publication(
    val draftId: String,
    val identity: String,
    val desktopId: String,
    val siteId: String,
    val siteName: String,
    val title: String,
    val operationId: String,
    val updatedAt: Long,
    val task: PublishTask?,
    val blocked: Issue?,
    val content: String,
    val photo: String?,
) {
    fun body(): String = publicationBody(draftId, siteId, title, content, photo)
}

internal fun publicationBody(
    draftId: String, siteId: String, title: String, markdown: String, photo: String?,
): String {
    val content = if (photo == null) markdown else JSONObject().put("markdown", markdown).put("jpeg", photo)
    return JSONObject().put("siteId", siteId).put("articleId", draftId)
        .put("title", title.trim()).put("content", content).toString()
}

internal data class Subscription(val id: String, val title: String, val url: String, val refreshedAt: Long)
internal data class EntryRef(val subscriptionId: String, val id: String)
internal data class SavedEntry(
    val ref: EntryRef,
    val title: String,
    val source: String,
    val body: String,
    val format: String,
    val url: String,
    val publishedAt: Long?,
    val read: Boolean,
    val starred: Boolean,
)

internal enum class ReadingFilter { All, Unread, Starred }

// The release variant opens the existing Expo SQLite file in place. The debug package has its own sandbox.
internal class LocalStore(context: Context) : SQLiteOpenHelper(
    context, File(context.filesDir, "SQLite/kinpage.db").absolutePath, null, 4,
) {
    init {
        File(context.filesDir, "SQLite").mkdirs()
        setWriteAheadLoggingEnabled(true)
    }

    override fun onConfigure(db: SQLiteDatabase) = db.setForeignKeyConstraintsEnabled(true)

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE drafts (
                id TEXT PRIMARY KEY NOT NULL, title TEXT NOT NULL DEFAULT '', content TEXT NOT NULL DEFAULT '',
                updatedAt INTEGER NOT NULL, desktopOrigin TEXT, siteId TEXT, siteName TEXT, cid TEXT, publishedAt INTEGER
            )
        """.trimIndent())
        db.execSQL("""
            CREATE TABLE subscriptions (
                id TEXT PRIMARY KEY NOT NULL, title TEXT NOT NULL, url TEXT UNIQUE NOT NULL, refreshedAt INTEGER NOT NULL
            )
        """.trimIndent())
        db.execSQL("""
            CREATE TABLE entries (
                subscriptionId TEXT NOT NULL REFERENCES subscriptions(id) ON DELETE CASCADE,
                entryId TEXT NOT NULL, title TEXT NOT NULL, content TEXT NOT NULL, format TEXT NOT NULL,
                url TEXT NOT NULL, publishedAt INTEGER, sortAt INTEGER NOT NULL, readAt INTEGER,
                starred INTEGER NOT NULL DEFAULT 0, PRIMARY KEY (subscriptionId, entryId)
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX entries_by_date ON entries(sortAt DESC)")
        db.execSQL("CREATE INDEX entries_by_source_date ON entries(subscriptionId, sortAt DESC)")
        onUpgrade(db, 1, 4)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) db.execSQL("""
            CREATE TABLE publish_intents (
                draftId TEXT PRIMARY KEY NOT NULL REFERENCES drafts(id) ON DELETE CASCADE,
                desktopId TEXT NOT NULL, operationId TEXT UNIQUE NOT NULL, snapshot TEXT, blockedCode TEXT
            )
        """.trimIndent())
        if (oldVersion < 3) db.execSQL("ALTER TABLE drafts ADD COLUMN imageBase64 TEXT")
        if (oldVersion < 4) {
            db.execSQL("CREATE TABLE cached_workspaces (identity TEXT PRIMARY KEY NOT NULL, snapshot TEXT NOT NULL)")
            db.execSQL("""
                CREATE TABLE cached_tasks (
                    identity TEXT NOT NULL, desktopId TEXT NOT NULL, taskId TEXT NOT NULL,
                    updatedAt INTEGER NOT NULL, version INTEGER NOT NULL, finished INTEGER NOT NULL, snapshot TEXT NOT NULL,
                    PRIMARY KEY (identity, desktopId, taskId)
                )
            """.trimIndent())
        }
    }

    fun drafts(): List<Draft> = readableDatabase.queryRows("""
        SELECT id, title, '' AS content, NULL AS imageBase64, updatedAt, siteId, siteName, publishedAt,
               substr(content, 1, 180) AS preview, length(trim(content)) AS charCount,
               (imageBase64 IS NOT NULL) AS hasPhoto FROM drafts ORDER BY updatedAt DESC, id
    """.trimIndent(), read = Cursor::draft)

    fun draft(id: String): Draft? = readableDatabase.queryRows("""
        SELECT *, substr(content, 1, 180) AS preview, length(trim(content)) AS charCount,
               (imageBase64 IS NOT NULL) AS hasPhoto FROM drafts WHERE id = ?
    """.trimIndent(), arrayOf(id), Cursor::draft).firstOrNull()

    fun createDraft(from: Draft? = null): Draft {
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val title = from?.title.orEmpty()
        val content = from?.content.orEmpty()
        writableDatabase.insertOrThrow("drafts", null, values(
            "id" to id, "title" to title, "content" to content, "imageBase64" to from?.photo, "updatedAt" to now,
        ))
        return Draft(id, title, content, from?.photo, now, null, null, false)
    }

    fun editDraft(id: String, title: String, content: String) {
        val updated = writableDatabase.update("drafts", values(
            "title" to title, "content" to content, "updatedAt" to System.currentTimeMillis(),
        ), "id = ? AND siteId IS NULL", arrayOf(id))
        if (updated != 1) throw KinpageError(Issue.Conflict)
    }

    fun attachPhoto(id: String, photo: String?) {
        val updated = writableDatabase.update("drafts", values(
            "imageBase64" to photo, "updatedAt" to System.currentTimeMillis(),
        ), "id = ? AND siteId IS NULL", arrayOf(id))
        if (updated != 1) throw KinpageError(Issue.Conflict)
    }

    fun deleteDraft(id: String) {
        val updated = writableDatabase.delete("drafts", """
            id = ? AND NOT EXISTS (
                SELECT 1 FROM publish_intents WHERE draftId = drafts.id AND snapshot IS NULL AND blockedCode IS NULL
            )
        """.trimIndent(), arrayOf(id))
        if (updated != 1) throw KinpageError(Issue.Conflict)
    }

    fun confirm(draftId: String, desktop: DesktopConnection, workspace: Workspace, site: Site) {
        val db = writableDatabase
        db.atomically {
            val draft = draft(draftId) ?: throw KinpageError(Issue.Publication)
            val current = workspace(desktop.identity)
            if (current?.desktopId != workspace.desktopId) throw KinpageError(Issue.WrongDesktop)
            val target = current.sites.find { it.id == site.id && it.canPublish } ?: throw KinpageError(Issue.Site)
            if (draft.locked || draft.title.isBlank() || draft.content.isBlank() || draft.title.trim().toByteArray().size > 1024) {
                throw KinpageError(Issue.Publication)
            }
            if (draft.photo != null && !current.supportsImages) throw KinpageError(Issue.Unsupported)
            if (publicationBody(draftId, site.id, draft.title, draft.content, draft.photo).toByteArray().size > requestLimit) {
                throw KinpageError(Issue.Publication)
            }
            check(db.update("drafts", values(
                "desktopOrigin" to desktop.identity, "siteId" to target.id, "siteName" to target.name,
                "updatedAt" to System.currentTimeMillis(),
            ), "id = ? AND siteId IS NULL", arrayOf(draftId)) == 1)
            db.insertOrThrow("publish_intents", null, values(
                "draftId" to draftId, "desktopId" to workspace.desktopId, "operationId" to UUID.randomUUID().toString(),
            ))
        }
    }

    fun publications(): List<Publication> = readableDatabase.queryRows("""
        $publicationSummary ORDER BY d.updatedAt DESC, d.id
    """.trimIndent(), read = Cursor::publication)

    fun publication(id: String): Publication? = readableDatabase.queryRows("""
        SELECT $publicationFields, d.content, d.imageBase64 $publicationJoin WHERE d.id = ?
    """.trimIndent(), arrayOf(id), Cursor::publication).firstOrNull()

    fun rememberPublication(local: Publication, task: PublishTask) {
        if (task.desktopId != local.desktopId || task.siteId != uuid(local.siteId) ||
            task.articleId != uuid(local.draftId) || task.source != "mobile"
        ) throw KinpageError(Issue.Response)
        val db = writableDatabase
        db.atomically {
            val current = publication(local.draftId) ?: return@atomically
            if (current.operationId != local.operationId) return@atomically
            if (current.task != null && current.task.id != task.id) throw KinpageError(Issue.Response)
            if (current.task?.let { it.status.finished || it.version >= task.version } == true) return@atomically
            db.update("publish_intents", values("snapshot" to task.snapshot, "blockedCode" to null),
                "operationId = ?", arrayOf(local.operationId))
            if (task.status == TaskStatus.completed) {
                db.update("drafts", values("publishedAt" to task.updatedAt, "cid" to task.cid),
                    "id = ?", arrayOf(local.draftId))
            }
            cacheTask(db, local.identity, task)
        }
    }

    fun blockPublication(operationId: String, issue: Issue) {
        writableDatabase.update("publish_intents", values("blockedCode" to issue.name),
            "operationId = ? AND snapshot IS NULL", arrayOf(operationId))
    }

    fun workspace(identity: String): Workspace? = readableDatabase.queryRows(
        "SELECT snapshot FROM cached_workspaces WHERE identity = ?", arrayOf(identity),
    ) { parseWorkspace(jsonObject(str("snapshot"))) }.firstOrNull()

    fun cacheWorkspace(identity: String, workspace: Workspace) {
        writableDatabase.insertWithOnConflict("cached_workspaces", null, values(
            "identity" to identity, "snapshot" to workspace.toJson().toString(),
        ), SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun tasks(identity: String, desktopId: String): List<PublishTask> = readableDatabase.queryRows("""
        SELECT snapshot FROM cached_tasks WHERE identity = ? AND desktopId = ?
        ORDER BY updatedAt DESC, taskId LIMIT 100
    """.trimIndent(), arrayOf(identity, desktopId)) { parseTask(jsonObject(str("snapshot")), desktopId) }

    fun cacheTasks(identity: String, desktopId: String, tasks: List<PublishTask>) {
        val db = writableDatabase
        db.atomically {
            tasks.forEach { cacheTask(db, identity, it) }
            db.execSQL("""
                DELETE FROM cached_tasks WHERE identity = ? AND desktopId = ? AND taskId IN (
                    SELECT taskId FROM cached_tasks WHERE identity = ? AND desktopId = ?
                    ORDER BY updatedAt DESC, taskId LIMIT -1 OFFSET 100
                )
            """.trimIndent(), arrayOf(identity, desktopId, identity, desktopId))
        }
    }

    private fun cacheTask(db: SQLiteDatabase, identity: String, task: PublishTask) {
        val key = arrayOf(identity, task.desktopId, task.id)
        val fields = values("snapshot" to task.snapshot, "version" to task.version,
            "updatedAt" to task.updatedAt, "finished" to task.status.finished)
        val inserted = db.insertWithOnConflict("cached_tasks", null, ContentValues(fields).apply {
            put("identity", identity)
            put("desktopId", task.desktopId)
            put("taskId", task.id)
        }, SQLiteDatabase.CONFLICT_IGNORE)
        if (inserted == -1L) db.update("cached_tasks", fields,
            "identity = ? AND desktopId = ? AND taskId = ? AND finished = 0 AND version < ?",
            key + task.version.toString())
    }

    fun subscriptions(): List<Subscription> = readableDatabase.queryRows(
        "SELECT * FROM subscriptions ORDER BY refreshedAt DESC, title",
    ) { Subscription(str("id"), str("title"), str("url"), long("refreshedAt")) }

    fun saveFeed(feed: DownloadedFeed, refreshId: String?) {
        val db = writableDatabase
        val now = System.currentTimeMillis()
        db.atomically {
            val id = refreshId ?: db.queryRows(
                "SELECT id FROM subscriptions WHERE url = ?", arrayOf(feed.url),
            ) { str("id") }.firstOrNull()
            val details = values("title" to feed.title, "refreshedAt" to now)
            val subscriptionId = if (id == null) {
                UUID.randomUUID().toString().also {
                    details.put("id", it)
                    details.put("url", feed.url)
                    db.insertOrThrow("subscriptions", null, details)
                }
            } else {
                if (db.update("subscriptions", details, "id = ?", arrayOf(id)) == 0) return@atomically
                id
            }
            feed.entries.forEachIndexed { index, entry ->
                val fields = values("title" to entry.title, "content" to entry.body, "format" to entry.format, "url" to entry.url)
                if (entry.publishedAt != null) {
                    fields.put("publishedAt", entry.publishedAt)
                    fields.put("sortAt", entry.publishedAt)
                }
                val key = arrayOf(subscriptionId, entry.id)
                if (db.update("entries", fields, "subscriptionId = ? AND entryId = ?", key) == 0) {
                    fields.put("subscriptionId", subscriptionId)
                    fields.put("entryId", entry.id)
                    fields.put("sortAt", entry.publishedAt ?: now - index)
                    db.insertOrThrow("entries", null, fields)
                }
            }
            db.execSQL("""
                DELETE FROM entries WHERE subscriptionId = ? AND starred = 0 AND entryId IN (
                    SELECT entryId FROM entries WHERE subscriptionId = ? AND starred = 0
                    ORDER BY sortAt DESC, entryId LIMIT -1 OFFSET 150
                )
            """.trimIndent(), arrayOf(subscriptionId, subscriptionId))
        }
    }

    fun deleteSubscription(id: String) {
        writableDatabase.delete("subscriptions", "id = ?", arrayOf(id))
    }

    fun entries(filter: ReadingFilter, source: String?): List<SavedEntry> {
        val selection = when (filter) {
            ReadingFilter.All -> "1 = 1"
            ReadingFilter.Unread -> "e.readAt IS NULL"
            ReadingFilter.Starred -> "e.starred = 1"
        }
        val selectedSource = if (source == null) "" else "AND e.subscriptionId = ?"
        return readableDatabase.queryRows("""
            SELECT $entryFields, substr(e.content, 1, 160) AS body $entryJoin
            WHERE $selection $selectedSource ORDER BY e.sortAt DESC, e.entryId, e.subscriptionId
        """.trimIndent(), source?.let { arrayOf(it) }, Cursor::entry)
    }

    fun entry(key: EntryRef): SavedEntry? = readableDatabase.queryRows("""
        SELECT $entryFields, e.content AS body $entryJoin WHERE e.subscriptionId = ? AND e.entryId = ?
    """.trimIndent(), arrayOf(key.subscriptionId, key.id), Cursor::entry).firstOrNull()

    fun setRead(key: EntryRef, read: Boolean) = updateEntry(key, values("readAt" to if (read) System.currentTimeMillis() else null))
    fun setStarred(key: EntryRef, starred: Boolean) = updateEntry(key, values("starred" to starred))

    private fun updateEntry(key: EntryRef, fields: ContentValues) {
        writableDatabase.update("entries", fields, "subscriptionId = ? AND entryId = ?", arrayOf(key.subscriptionId, key.id))
    }
}

private const val publicationFields = """
    d.id AS draftId, d.title, d.desktopOrigin, d.siteId, d.siteName, d.updatedAt,
    p.desktopId, p.operationId, p.snapshot, p.blockedCode
"""
private const val publicationJoin = "FROM publish_intents AS p JOIN drafts AS d ON d.id = p.draftId"
private const val publicationSummary = "SELECT $publicationFields, '' AS content, NULL AS imageBase64 $publicationJoin"
private const val entryFields = """
    e.subscriptionId, e.entryId, s.title AS sourceTitle, e.title, e.format, e.url, e.publishedAt, e.readAt, e.starred
"""
private const val entryJoin = "FROM entries AS e JOIN subscriptions AS s ON s.id = e.subscriptionId"

private fun Cursor.draft() = Draft(
    str("id"), str("title"), str("content"), nullable("imageBase64"), long("updatedAt"), nullable("siteName"),
    nullableLong("publishedAt"), nullable("siteId") != null, str("preview"),
    long("charCount").toInt(), long("hasPhoto") == 1L,
)

private fun Cursor.publication(): Publication {
    val desktop = uuid(str("desktopId")) ?: throw KinpageError(Issue.Storage)
    val blocked = when (val code = nullable("blockedCode")) {
        "article_conflict" -> Issue.Conflict
        "invalid_publication" -> Issue.Publication
        "site_unavailable" -> Issue.Site
        null -> null
        else -> Issue.entries.find { it.name == code } ?: Issue.Response
    }
    return Publication(
        str("draftId"), str("desktopOrigin"), desktop, str("siteId"), str("siteName"),
        str("title"), str("operationId"), long("updatedAt"),
        nullable("snapshot")?.let { parseTask(jsonObject(it), desktop) }, blocked, str("content"), nullable("imageBase64"),
    )
}

private fun Cursor.entry() = SavedEntry(
    EntryRef(str("subscriptionId"), str("entryId")), str("title"), str("sourceTitle"), str("body"),
    str("format"), str("url"), nullableLong("publishedAt"), nullableLong("readAt") != null, long("starred") == 1L,
)

private fun Cursor.str(column: String): String = getString(getColumnIndexOrThrow(column))
private fun Cursor.nullable(column: String): String? = getString(getColumnIndexOrThrow(column))
private fun Cursor.long(column: String): Long = getLong(getColumnIndexOrThrow(column))
private fun Cursor.nullableLong(column: String): Long? {
    val index = getColumnIndexOrThrow(column)
    return if (isNull(index)) null else getLong(index)
}

private fun values(vararg fields: Pair<String, Any?>) = ContentValues().apply {
    for ((key, value) in fields) {
        when (value) {
            null -> putNull(key)
            is String -> put(key, value)
            is Long -> put(key, value)
            is Int -> put(key, value)
            is Boolean -> put(key, value)
            else -> error("Unsupported column type")
        }
    }
}

private fun <T> SQLiteDatabase.queryRows(
    query: String, args: Array<String>? = null, read: Cursor.() -> T,
): List<T> = rawQuery(query, args).use { cursor ->
    buildList { while (cursor.moveToNext()) add(cursor.read()) }
}

private fun <T> SQLiteDatabase.atomically(work: () -> T): T {
    beginTransaction()
    return try {
        work().also { setTransactionSuccessful() }
    } finally {
        endTransaction()
    }
}
