package com.repostore.app.auth

import java.io.IOException

enum class Problem { EXPIRED, DENIED, CONFIGURATION, NETWORK, STORAGE, UNAUTHORIZED, BROWSER, SERVICE }
class LoginFailure(val reason: Problem) : Exception()

class DeviceFlow(
    private val now: () -> Long,
    private val sleep: suspend (Long) -> Unit
) {
    suspend fun poll(
        expiresIn: Long,
        interval: Long,
        onConnectionChange: (Boolean) -> Unit = {},
        request: suspend () -> PollReply
    ): String {
        val deadline = now() + expiresIn * 1000
        var seconds = interval.coerceAtLeast(1)
        while (true) {
            val left = deadline - now()
            if (left <= 0) throw LoginFailure(Problem.EXPIRED)
            sleep(minOf(left, seconds * 1000))
            if (now() >= deadline) throw LoginFailure(Problem.EXPIRED)
            val reply = try {
                request()
            } catch (_: IOException) {
                onConnectionChange(false)
                seconds = maxOf(seconds, minOf(seconds * 2, 30L))
                continue
            }
            onConnectionChange(true)
            reply.accessToken?.takeIf { it.isNotBlank() }?.let { return it }
            when (reply.error) {
                "authorization_pending" -> continue
                "slow_down" -> seconds = maxOf(seconds + 5, reply.interval)
                "expired_token" -> throw LoginFailure(Problem.EXPIRED)
                "access_denied" -> throw LoginFailure(Problem.DENIED)
                "incorrect_client_credentials", "device_flow_disabled" -> throw LoginFailure(Problem.CONFIGURATION)
                else -> throw LoginFailure(Problem.SERVICE)
            }
        }
    }
}
