package dev.canto

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

data class Request(val method: String, val url: String, /** Of the [body]. */ val type: String? = null, val body: String? = null)

/** [status] is 0 without a connection. */
data class Reply(val status: Int, val text: String)

/** The way to Google on this device. */
interface Google {
    /** What says that the user agreed, or null if they have to be asked (again). [refused] is one that is not good any more. */
    @Throws(SyncException::class, CancellationException::class)
    suspend fun token(refused: String?): String?

    /** Sends the [token] along as the header Authorization: Bearer. */
    @Throws(CancellationException::class)
    suspend fun send(request: Request, token: String): Reply
}

/** The folder in the user's Google Drive that only this app sees. */
class GoogleDrive(private val google: Google) : Drive {
    @Serializable
    private class Item(val id: String, val name: String, val md5Checksum: String)

    @Serializable
    private class Page(val files: List<Item>, val nextPageToken: String? = null)

    private fun Item.file() = DriveFile(id, name, md5Checksum)

    override suspend fun list(): List<DriveFile> = buildList {
        var next: String? = null
        do {
            val page = JSON.decode<Page>(ask(Request("GET", "$API?spaces=appDataFolder&pageSize=1000&fields=nextPageToken,files($FIELDS)" + next?.let { "&pageToken=$it" }.orEmpty())))
            addAll(page.files.map { it.file() })
            next = page.nextPageToken
        } while (next != null)
    }

    override suspend fun read(file: DriveFile) = ask(Request("GET", "$API/${file.id}?alt=media"))

    override suspend fun write(old: DriveFile?, name: String, text: String): DriveFile {
        val request = if (old == null) {
            val about = """{"name":"$name","parents":["appDataFolder"]}"""
            val parts = listOf(about, text).joinToString("") { "--$BOUNDARY\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$it\r\n" }
            Request("POST", "$UPLOAD?uploadType=multipart&fields=$FIELDS", "multipart/related; boundary=$BOUNDARY", "$parts--$BOUNDARY--")
        } else {
            Request("PATCH", "$UPLOAD/${old.id}?uploadType=media&fields=$FIELDS", "application/json; charset=UTF-8", text)
        }
        return JSON.decode<Item>(ask(request)).file()
    }

    private inline fun <reified T> Json.decode(text: String): T = try {
        decodeFromString(text)
    } catch (e: IllegalArgumentException) {
        throw SyncException(SyncProblem.Other, e.message)
    }

    private suspend fun ask(request: Request): String {
        val token = google.token(null) ?: throw SyncException(SyncProblem.SignIn)
        var reply = google.send(request, token)
        if (reply.status == 401) reply = google.send(request, google.token(token) ?: throw SyncException(SyncProblem.SignIn))
        if (reply.status in 200..299) return reply.text
        throw SyncException(
            when {
                reply.status == 0 -> SyncProblem.Offline
                reply.status == 401 || "insufficientPermissions" in reply.text || "ACCESS_TOKEN_SCOPE_INSUFFICIENT" in reply.text -> SyncProblem.SignIn
                "storageQuotaExceeded" in reply.text -> SyncProblem.Full
                else -> SyncProblem.Other
            },
            "${reply.status} ${reply.text.take(300)}",
        )
    }

    companion object {
        const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"
        private const val API = "https://www.googleapis.com/drive/v3/files"
        private const val UPLOAD = "https://www.googleapis.com/upload/drive/v3/files"
        private const val FIELDS = "id,name,md5Checksum"

        /** Counts only at the start of a line, and JSON has no line breaks in its texts. */
        private const val BOUNDARY = "chucken-file"
        private val JSON = Json { ignoreUnknownKeys = true }
    }
}

/** The apps as Google knows them, from console.cloud.google.com. They are no secret. Where one is missing, syncing is not offered. */
object GoogleClients {
    /** Google knows the Android app by its name and signature. */
    const val ANDROID = false
    const val IOS = ""
    const val WEB = ""
}
