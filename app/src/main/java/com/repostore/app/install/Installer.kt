package com.repostore.app.install

import android.app.PendingIntent
import android.content.*
import android.content.pm.PackageInstaller
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import com.repostore.app.*
import com.repostore.app.data.db.*
import com.repostore.app.data.repository.*
import com.repostore.app.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.File

data class InstallRequest(val repo: String, val release: Release, val apk: Asset)
enum class Stage { Downloading, Verifying, Permission, Installing, Installed, Failed }
data class Transfer(
    val request: InstallRequest, val stage: Stage = Stage.Downloading,
    val bytes: Long = 0, val total: Long = 0, val speed: Long = 0,
    val canContinue: Boolean = false, val hash: String = "", val verified: Boolean = false, val error: Int? = null
)
private class InstallError(val messageId: Int) : Exception()

class Installer(private val context: Context, private val store: StoreRepository) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val downloader = Downloader()
    private val pm = context.packageManager
    private var job: Job? = null
    private var permission: CompletableDeferred<Unit>? = null
    private val queue = ArrayDeque<InstallRequest>()
    val state = MutableStateFlow<Transfer?>(null)
    val confirmation = MutableStateFlow<Intent?>(null)

    fun start(items: List<InstallRequest>) {
        if (state.value?.stage in listOf(Stage.Downloading,Stage.Verifying,Stage.Installing,Stage.Permission)) return
        queue.clear()
        queue.addAll(items)
        next()
    }

    fun retry() {
        state.value?.takeIf { it.stage == Stage.Failed }?.let { queue.addFirst(it.request); next() }
    }

    fun skipFailed() {
        if (state.value?.stage == Stage.Failed && queue.isNotEmpty()) next()
    }

    fun cancel() {
        if (state.value?.stage == Stage.Installing) return
        queue.clear()
        job?.cancel()
        state.value = null
    }

    fun confirmationFailed() { state.update { it?.copy(stage = Stage.Failed,canContinue = queue.isNotEmpty(),error = R.string.install_error) } }

    fun resume() {
        store.rescan()
        if (pm.canRequestPackageInstalls()) permission?.complete(Unit)
    }

    private fun wifi(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        return cm.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    }

    private fun next() {
        val item = queue.removeFirstOrNull() ?: return
        state.value = Transfer(item)
        job = scope.launch {
            var file: File? = null
            try {
                if (!pm.canRequestPackageInstalls()) {
                    val signal = CompletableDeferred<Unit>()
                    permission = signal
                    state.value = Transfer(item,Stage.Permission)
                    signal.await()
                    state.value = Transfer(item)
                }
                val wifiOnly = store.settings.options.first().wifi
                if (wifiOnly && !wifi()) throw InstallError(R.string.need_wifi)
                val apk = File.createTempFile("release-", ".apk",context.cacheDir)
                file = apk
                val hash = downloader.download(item.apk,apk) { bytes,total,speed ->
                    if (wifiOnly && !wifi()) throw InstallError(R.string.need_wifi)
                    state.update { if (it?.request == item) it.copy(bytes=bytes,total=total,speed=speed) else it }
                }
                state.value = Transfer(item,Stage.Verifying,hash=hash)
                val verified = downloader.verify(item.apk,item.release.assets,hash)
                val info = withContext(Dispatchers.IO) { pm.getPackageArchiveInfo(apk.path,0) }
                    ?: throw InstallError(R.string.invalid_apk)
                val prior = store.dao.installed().first().find { it.repoId == item.repo }
                if (prior != null && prior.packageName != info.packageName) throw InstallError(R.string.wrong_package)
                state.value = Transfer(item,Stage.Installing,hash=hash,verified=verified)
                withContext(Dispatchers.IO) { commit(item,apk,info.packageName) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val error = when (e) {
                    is InstallError -> e.messageId
                    is MissingHash -> R.string.missing_hash
                    is Mismatch -> R.string.mismatch
                    is NoSpace -> R.string.storage_full
                    else -> if (e.message?.contains("ENOSPC") == true) R.string.storage_full else R.string.install_error
                }
                state.value = Transfer(item,Stage.Failed,canContinue=queue.isNotEmpty(),error=error)
            } finally {
                file?.delete()
                permission = null
            }
        }
    }

    private suspend fun commit(item: InstallRequest, file: File, pkg: String) {
        val installer = pm.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(pkg)
        params.setSize(file.length())
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                session.openWrite("base.apk",0,file.length()).use { out ->
                    file.inputStream().use { it.copyTo(out) }
                    session.fsync(out)
                }
                store.dao.put(PendingInstall(id,item.repo,pkg,item.release.tag))
                val result = Intent(context,InstallReceiver::class.java).setAction("install.$id")
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                session.commit(PendingIntent.getBroadcast(context,id,result,flags).intentSender)
            }
        } catch (e: Exception) {
            runCatching { installer.abandonSession(id) }
            store.dao.finish(id)
            throw e
        }
    }

    suspend fun result(intent: Intent) {
        val id = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID,-1)
        val row = store.dao.pending(id) ?: return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS,PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            @Suppress("DEPRECATION")
            val action = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
            if (action != null) { confirmation.value = action; return }
        }
        val error = when (status) {
            PackageInstaller.STATUS_SUCCESS -> null
            PackageInstaller.STATUS_FAILURE_ABORTED -> R.string.cancelled
            PackageInstaller.STATUS_FAILURE_CONFLICT -> R.string.signature
            PackageInstaller.STATUS_FAILURE_STORAGE -> R.string.storage_full
            PackageInstaller.STATUS_FAILURE_INVALID, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> R.string.invalid_apk
            else -> R.string.install_error
        }
        if (error == null) {
            store.dao.put(InstalledAppEntity(row.repoId,row.packageName,row.tag,System.currentTimeMillis()))
            store.rescan()
        }
        store.dao.finish(id)
        state.update { it?.copy(stage = if (error == null) Stage.Installed else Stage.Failed,canContinue=queue.isNotEmpty(),error=error) }
        if (error == null) next()
    }
}

class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext as RepoStoreApp
        CoroutineScope(Dispatchers.Main).launch {
            try { app.container.installer.result(intent) }
            catch (e: Exception) { app.container.installer.confirmationFailed() }
            finally { pending.finish() }
        }
    }
}
