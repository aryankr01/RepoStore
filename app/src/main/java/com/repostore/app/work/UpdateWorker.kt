package com.repostore.app.work

import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import androidx.work.*
import com.repostore.app.*
import com.repostore.app.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class UpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context,params) {
    companion object {
        private const val channel = "updates"
        fun schedule(context: Context) {
            val work = PeriodicWorkRequestBuilder<UpdateWorker>(6,TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(channel,ExistingPeriodicWorkPolicy.KEEP,work)
        }
    }

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val app = (ctx as RepoStoreApp).container
        try {
            val ok = app.store.refreshLibrary()
            val count = app.store.library.first().count { it.update }
            val manager = ctx.getSystemService(NotificationManager::class.java) ?: return Result.success()
            manager.createNotificationChannel(NotificationChannel(channel,ctx.getString(R.string.updates),NotificationManager.IMPORTANCE_DEFAULT))
            if (count == 0) manager.cancel(1)
            else if (Build.VERSION.SDK_INT < 33 || ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
                val open = PendingIntent.getActivity(ctx,0,Intent(ctx,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE)
                manager.notify(1,Notification.Builder(ctx,channel)
                    .setSmallIcon(android.R.drawable.stat_sys_download_done)
                    .setContentTitle(ctx.getString(R.string.app_name))
                    .setContentText(ctx.getString(R.string.available,count))
                    .setContentIntent(open).setAutoCancel(true).build())
            }
            return if (ok || app.api.unauthorized.value) Result.success() else Result.retry()
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { return Result.retry() }
    }
}
