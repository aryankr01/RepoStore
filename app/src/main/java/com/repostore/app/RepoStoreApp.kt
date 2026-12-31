package com.repostore.app

import android.app.Application
import androidx.room.Room
import com.repostore.app.data.db.StoreDb
import com.repostore.app.data.repository.*
import com.repostore.app.install.Installer
import com.repostore.app.work.UpdateWorker
import android.os.SystemClock
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.request.CachePolicy
import com.repostore.app.auth.DeviceFlow
import com.repostore.app.auth.TokenStore
import com.repostore.app.data.api.GitHubApi
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class RepoStoreApp : Application(), ImageLoaderFactory {
    val container by lazy { AppContainer(this) }
    override fun onCreate() {
        super.onCreate()
        CrashReport.install(this)
        if (CrashReport.read(this) == null) UpdateWorker.schedule(this)
    }
    override fun newImageLoader() = container.images
}

class AppContainer(app: Application) {
    val updatePrefs = app.getSharedPreferences("self_update", 0)
    val clientId = BuildConfig.GITHUB_CLIENT_ID
    private val http = OkHttpClient.Builder().followRedirects(false)
        .callTimeout(30, TimeUnit.SECONDS).build()
    private val db = Room.databaseBuilder(app,StoreDb::class.java,"store.db").build()
    val flow = DeviceFlow(SystemClock::elapsedRealtime) { delay(it) }
    val tokens = TokenStore(app)
    val api = GitHubApi(http,clientId,db.dao(),tokens)
    val store = StoreRepository(app,api,db.dao(),Settings(app))
    val installer = Installer(app,store)
    val images = ImageLoader.Builder(app).okHttpClient(http)
        .diskCachePolicy(CachePolicy.DISABLED).build()

    suspend fun clearSession() {
        images.memoryCache?.clear()
        tokens.clear()
        api.reset()
    }
}
