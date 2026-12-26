package dev.canto

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** Keeps this phone the same as your other devices, if you want. */
class PhoneSync(private val context: Context, private val progress: Progress, private val scope: CoroutineScope, private val google: Google = PlayServices(context)) {
    /** Not in any backup: a phone set up from one is another device. That it is there says that syncing is on. */
    private val folder = File(context.noBackupFilesDir, "sync")
    private val name = File(folder, "device")

    /** Null when it is off. */
    private val _state = MutableStateFlow<SyncState?>(null)
    val state: StateFlow<SyncState?> = _state

    private var syncing: Syncing? = null
    private var open = false

    init {
        if (name.exists()) begin()
        progress.onChange = { syncing?.changed() }
    }

    private fun begin() {
        val syncer = Syncer(GoogleDrive(google), name.readText(), Files(File(folder, "files")), progress, Dispatchers.Default)
        _state.value = SyncState()
        syncing = Syncing(scope, syncer, System::currentTimeMillis) { if (syncing != null) _state.value = it }
        if (open) syncing!!.start()
    }

    /** You agreed on this phone. */
    fun turnOn() {
        if (syncing != null) return syncing!!.run { changed() }
        folder.mkdirs()
        name.writeText(UUID.randomUUID().toString())
        begin()
    }

    /** What is in Drive stays there, for your other devices. */
    fun turnOff() {
        syncing?.stop()
        syncing = null
        _state.value = null
        folder.deleteRecursively()
    }

    fun onStart() {
        open = true
        syncing?.start()
    }

    /** What is not sent yet is sent as soon as there is a connection, also when the app is closed. */
    fun onStop() {
        open = false
        syncing?.stop() ?: return
        val request = OneTimeWorkRequestBuilder<SyncWork>().setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED)).build()
        WorkManager.getInstance(context).enqueueUniqueWork("sync", ExistingWorkPolicy.REPLACE, request)
    }

    /** Says whether that is all for now. */
    suspend fun once(): Boolean {
        (syncing ?: return true).once()
        return state.value?.problem.let { it == null || it == SyncProblem.SignIn || it == SyncProblem.Full }
    }

    private class Files(private val folder: File) : SyncCache {
        override fun get(md5: String) = File(folder, md5).takeIf { it.exists() }?.readText()?.takeIf { md5(it) == md5 }

        override fun put(md5: String, text: String) {
            folder.mkdirs()
            File(folder, md5).writeText(text)
        }

        override fun keep(md5s: Set<String>) {
            folder.listFiles().orEmpty().filter { it.name !in md5s }.forEach { it.delete() }
        }
    }
}

class SyncWork(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = withContext(Dispatchers.Main) {
        if ((applicationContext as CantoApp).sync.once()) Result.success() else Result.retry()
    }
}

/** Asks Google's services on the phone, which remember that you agreed. */
class PlayServices(private val context: Context) : Google {
    private val client by lazy { Identity.getAuthorizationClient(context) }

    private suspend fun authorize() = client.authorize(AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(GoogleDrive.SCOPE))).build()).await()

    /** What to show you before syncing can start, or null if you agreed already. */
    suspend fun question(): PendingIntent? = authorize().takeIf { it.hasResolution() }?.pendingIntent

    /** Whether you agreed, from what came back. */
    fun agreed(answer: Intent?): Boolean = try {
        answer != null && client.getAuthorizationResultFromIntent(answer).granted()
    } catch (e: ApiException) {
        Log.w("Canto", "Not signed in", e)
        false
    }

    private fun AuthorizationResult.granted() = GoogleDrive.SCOPE in grantedScopes

    override suspend fun token(refused: String?): String? = try {
        if (refused != null) client.clearToken(ClearTokenRequest.builder().setToken(refused).build()).await()
        authorize().takeIf { !it.hasResolution() }?.accessToken
    } catch (e: ApiException) {
        Log.w("Canto", "No token", e)
        when (e.statusCode) {
            CommonStatusCodes.SIGN_IN_REQUIRED, CommonStatusCodes.RESOLUTION_REQUIRED -> null
            CommonStatusCodes.NETWORK_ERROR, CommonStatusCodes.TIMEOUT -> throw SyncException(SyncProblem.Offline, e.message)
            else -> throw SyncException(SyncProblem.Other, e.message)
        }
    }

    override suspend fun send(request: Request, token: String): Reply = withContext(Dispatchers.IO) {
        try {
            val connection = URL(request.url).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 15_000
                connection.readTimeout = 30_000
                connection.requestMethod = request.method
                connection.setRequestProperty("Authorization", "Bearer $token")
                request.type?.let { connection.setRequestProperty("Content-Type", it) }
                request.body?.let { body ->
                    connection.doOutput = true
                    connection.outputStream.use { it.write(body.toByteArray()) }
                }
                val status = connection.responseCode
                Reply(status, (if (status < 400) connection.inputStream else connection.errorStream)?.use { it.readBytes().decodeToString() }.orEmpty())
            } finally {
                connection.disconnect()
            }
        } catch (e: IOException) {
            Log.i("Canto", "No connection: $e")
            Reply(0, "")
        }
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { waiting ->
    addOnCompleteListener { task ->
        val error = task.exception
        when {
            task.isCanceled -> waiting.cancel()
            error != null -> waiting.resumeWithException(error)
            else -> waiting.resume(task.result)
        }
    }
}
