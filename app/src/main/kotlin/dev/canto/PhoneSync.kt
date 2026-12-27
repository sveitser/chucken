package dev.canto

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

/** Keeps this phone the same as your other devices, if you want. */
class PhoneSync(private val context: Context, progress: Progress, scope: CoroutineScope, network: Network? = null) {
    private val sync = Sync(scope, progress, Files(File(context.noBackupFilesDir, "sync")), System::currentTimeMillis, Dispatchers.Default, network) { _state.value = it }

    /** Null when it is off. */
    private val _state: MutableStateFlow<SyncState?> = MutableStateFlow(sync.state)
    val state: StateFlow<SyncState?> = _state

    init {
        progress.onChange = sync::changed
    }

    fun invite() = sync.invite()

    fun join(link: String) = sync.join(link)

    fun turnOff() = sync.turnOff()

    fun onStart() = sync.start()

    /** What is not sent yet is sent as soon as there is a connection, also when the app is closed. */
    fun onStop() {
        sync.stop()
        if (state.value == null) return
        val request = OneTimeWorkRequestBuilder<SyncWork>().setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED)).build()
        WorkManager.getInstance(context).enqueueUniqueWork("sync", ExistingWorkPolicy.REPLACE, request)
    }

    suspend fun finish() = sync.finish()

    private class Files(private val folder: File) : SyncShelf {
        private val name = File(folder, "group")
        private val files = File(folder, "files")

        override var group: String?
            get() = name.takeIf { it.exists() }?.readText()
            set(value) {
                if (value == null) return run { name.delete() }
                folder.mkdirs()
                // Not half of it, should the phone turn off now.
                File(folder, "new").apply { writeText(value) }.renameTo(name)
            }

        private suspend fun <T> disk(block: () -> T) = withContext(Dispatchers.IO) { block() }

        override suspend fun get(name: String) = disk { File(files, name).takeIf { it.exists() }?.readText() }

        override suspend fun put(name: String, text: String) = disk {
            files.mkdirs()
            File(files, name).writeText(text)
        }

        override suspend fun keep(names: Set<String>) = disk { files.listFiles().orEmpty().filter { it.name !in names }.forEach { it.delete() } }
    }
}

class SyncWork(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = withContext(Dispatchers.Main) {
        if ((applicationContext as CantoApp).sync.finish()) Result.success() else Result.retry()
    }
}
