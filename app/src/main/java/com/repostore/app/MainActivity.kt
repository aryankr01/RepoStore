package com.repostore.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Build
import android.view.WindowManager.LayoutParams
import android.provider.Settings
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.*
import kotlinx.coroutines.launch
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import android.graphics.Color.TRANSPARENT
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.repostore.app.ui.navigation.Root
import com.repostore.app.ui.screens.*
import com.repostore.app.ui.theme.RepoStoreTheme

class MainActivity : ComponentActivity() {
    private companion object {
        val launchGate = ColdStartGate()
    }

    private val app get() = (application as RepoStoreApp).container
    private val notifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    private var startedStore = false

    override fun onResume() {
        super.onResume()
        if (startedStore) app.installer.resume()
    }

    private fun external(action: Action, vm: StoreViewModel) {
        runCatching {
            val intent = when (action) {
                Action.Click.Permission -> Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:$packageName"))
                Action.Click.Notifications -> {
                    if (Build.VERSION.SDK_INT >= 33) notifications.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    return
                }
                Action.Click.ViewRelease -> {
                    val tag = vm.state.value.updateTag ?: return
                    val repo = com.repostore.app.domain.SelfUpdate.REPO
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/$repo/releases/tag/$tag"))
                }
                is Action.Readme -> Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/${action.repo}#readme"))
                is Action.Remove -> Intent(Intent.ACTION_DELETE,Uri.parse("package:${action.pkg}"))
                is Action.Open -> checkNotNull(packageManager.getLaunchIntentForPackage(action.pkg))
                else -> return vm.onAction(action)
            }
            startActivity(intent)
        }.onFailure { vm.onAction(Action.Click.Failed) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val coldStart = launchGate.claim(savedInstanceState != null)
        val report = CrashReport.read(this)
        if (report == null) {
            startStore(coldStart)
            return
        }
        android.app.AlertDialog.Builder(this)
            .setTitle("RepoStore stopped unexpectedly")
            .setMessage(report)
            .setPositiveButton("Try again") { _, _ ->
                CrashReport.dismiss(this)
                com.repostore.app.work.UpdateWorker.schedule(this)
                startStore()
                if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) app.installer.resume()
            }
            .setNeutralButton("Copy report", null)
            .setOnCancelListener { finish() }
            .show().getButton(android.app.AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                getSystemService(ClipboardManager::class.java)?.setPrimaryClip(
                    ClipData.newPlainText("RepoStore diagnostic", report))
            }
    }

    private fun startStore(coldStart: Boolean = false) {
        startedStore = true
        val clearBars = SystemBarStyle.dark(TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = clearBars, navigationBarStyle = clearBars)
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= 30)
                    LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                else LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        if (Build.VERSION.SDK_INT >= 29) {
            window.isNavigationBarContrastEnforced = false
            if (Build.VERSION.SDK_INT < 35) {
                @Suppress("DEPRECATION")
                window.isStatusBarContrastEnforced = false
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                app.installer.confirmation.collect { intent ->
                    if (intent != null) {
                        app.installer.confirmation.value = null
                        runCatching { startActivity(intent) }.onFailure { app.installer.confirmationFailed() }
                    }
                }
            }
        }
        setContent {
            val vm: SessionViewModel = viewModel { SessionViewModel((application as RepoStoreApp).container) }
            val state = vm.state.collectAsStateWithLifecycle().value
            val store: StoreViewModel = viewModel { StoreViewModel(app) }
            val data = store.state.collectAsStateWithLifecycle().value
            LaunchedEffect(data.transfer?.stage) {
                if (data.transfer?.stage == com.repostore.app.install.Stage.Installed && Build.VERSION.SDK_INT >= 33) {
                    val prefs = getSharedPreferences("prompts", MODE_PRIVATE)
                    if (!prefs.getBoolean("asked",false)) {
                        prefs.edit().putBoolean("asked",true).apply()
                        notifications.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }
            LaunchedEffect(state.phase) {
                when (state.phase) {
                    Phase.SIGNED_IN, Phase.GUEST -> store.enter(state.phase == Phase.SIGNED_IN)
                    Phase.LOGIN -> store.leave()
                    else -> Unit
                }
            }
            RepoStoreTheme {
                Root(state,data,coldStart=coldStart,dispatch = { external(it,store) },session = { event ->
                    when (event) {
                        Event.COPY -> getSystemService(ClipboardManager::class.java)?.setPrimaryClip(
                            ClipData.newPlainText(getString(R.string.code), state.code))
                        Event.OPEN -> runCatching {
                            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(state.uri)))
                        }.onFailure { vm.onEvent(Event.BROWSER_ERROR) }
                        else -> vm.onEvent(event)
                    }
                })
            }
        }
    }
}
