package com.repostore.app.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.repostore.app.AppContainer
import com.repostore.app.auth.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.IOException

enum class Phase { LOADING, LOGIN, WAITING, SIGNED_IN, GUEST }

data class SessionState(
    val phase: Phase = Phase.LOADING,
    val configured: Boolean = true,
    val code: String = "",
    val uri: String = "",
    val profile: Profile? = null,
    val problem: Problem? = null
)

enum class Event { SIGN_IN, COPY, OPEN, CANCEL, GUEST, LOGOUT, BROWSER_ERROR, RETRY }

class SessionViewModel(private val app: AppContainer) : ViewModel() {
    private val login = SessionState(Phase.LOGIN, configured = app.clientId.isNotBlank())
    private val current = MutableStateFlow(SessionState())
    val state = current.asStateFlow()
    private var pendingToken: String? = null
    private var job: Job? = null

    init {
        restore()
        viewModelScope.launch {
            app.api.unauthorized.filter { it }.collect {
                runSession {
                    storage { app.clearSession() }
                    current.value = login.copy(problem = Problem.UNAUTHORIZED)
                }
            }
        }
    }

    private fun restore() = runSession {
        val token = storage { app.tokens.read() }
        if (token == null || !login.configured) current.value = login
        else try { authenticate(token, save = false) }
        catch (_: IOException) { current.value = SessionState(Phase.SIGNED_IN,problem = Problem.NETWORK) }
    }

    private suspend fun authenticate(token: String, save: Boolean) {
        current.value = SessionState()
        // Keep an unverified token in memory only, so Retry can finish this sign-in.
        val user = try {
            app.api.user(token)
        } catch (e: IOException) {
            if (save) pendingToken = token
            throw e
        }
        if (save) storage { app.tokens.save(token) }
        current.value = SessionState(Phase.SIGNED_IN, profile = user)
    }

    private suspend fun <T> storage(action: suspend () -> T): T = withContext(Dispatchers.IO) {
        try { action() } catch (_: Exception) { throw LoginFailure(Problem.STORAGE) }
    }

    private fun runSession(action: suspend () -> Unit) {
        job?.cancel()
        current.value = SessionState()
        job = viewModelScope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ensureActive()
                var reason = when (e) {
                    is LoginFailure -> e.reason
                    is IOException -> Problem.NETWORK
                    else -> Problem.SERVICE
                }
                if (reason == Problem.UNAUTHORIZED || reason == Problem.STORAGE) {
                    try { storage { app.clearSession() } }
                    catch (_: LoginFailure) { reason = Problem.STORAGE }
                }
                current.value = login.copy(problem = reason)
            }
        }
    }

    fun onEvent(event: Event) {
        val retryToken = pendingToken
        pendingToken = null
        when (event) {
            Event.SIGN_IN -> if (login.configured) runSession {
                val challenge = app.api.start()
                current.value = login.copy(phase = Phase.WAITING,
                    code = challenge.userCode, uri = challenge.verificationUri)
                val token = app.flow.poll(challenge.expiresIn, challenge.interval, onConnectionChange = { connected ->
                    current.update { state ->
                        if (!connected) state.copy(problem = Problem.NETWORK)
                        else if (state.problem == Problem.NETWORK) state.copy(problem = null)
                        else state
                    }
                }) {
                    app.api.poll(challenge.deviceCode)
                }
                authenticate(token, save = true)
            }
            Event.LOGOUT -> runSession {
                storage { app.clearSession() }
                current.value = login
            }
            Event.GUEST -> runSession {
                // Preserve offline data across guest launches. Never reuse a signed-in token.
                storage { if (app.tokens.read() != null) app.clearSession() }
                current.value = login.copy(phase = Phase.GUEST)
            }
            Event.CANCEL -> { job?.cancel(); current.value = login }
            Event.RETRY -> if (retryToken != null) runSession {
                authenticate(retryToken, save = true)
            } else if (current.value.phase == Phase.LOGIN && current.value.problem == Problem.NETWORK) {
                onEvent(Event.SIGN_IN)
            } else restore()
            Event.BROWSER_ERROR -> current.update { it.copy(problem = Problem.BROWSER) }
            Event.COPY, Event.OPEN -> Unit // handled by the activity
        }
    }
}
