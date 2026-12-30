package com.repostore.app.auth

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class DeviceFlowTest {
    private var time = 0L
    private val flow = DeviceFlow({ time }) { time += it }

    @Test fun pendingAndSlowDown() = runBlocking {
        val calls = mutableListOf<Long>()
        val replies = listOf(PollReply(error = "authorization_pending"), PollReply(error = "slow_down"),
            PollReply(error = "slow_down", interval = 20), PollReply("ok")).iterator()
        val result = flow.poll(90, 3) {
            calls += time
            replies.next()
        }
        assertEquals("ok", result)
        assertEquals(listOf(3000L, 6000L, 14000L, 34000L), calls)
    }

    @Test fun localExpiryStopsBeforeNextRequest() {
        var count = 0
        val failure = assertThrows(LoginFailure::class.java) {
            runBlocking { flow.poll(9, 5) { count++; PollReply(error = "authorization_pending") } }
        }
        assertEquals(Problem.EXPIRED, failure.reason)
        assertEquals(1, count)
        assertEquals(9000L, time)
    }

    @Test fun terminalErrorsDoNotRetry() {
        for ((error, problem) in mapOf("expired_token" to Problem.EXPIRED,
            "access_denied" to Problem.DENIED, "device_flow_disabled" to Problem.CONFIGURATION,
            "unknown" to Problem.SERVICE)) {
            var calls = 0
            val failure = assertThrows(LoginFailure::class.java) {
                runBlocking { flow.poll(60, 5) { calls++; PollReply(error = error) } }
            }
            assertEquals(problem, failure.reason)
            assertEquals(1, calls)
        }
    }

    @Test fun connectionLossKeepsTheSameChallenge() = runBlocking {
        val connections = mutableListOf<Boolean>()
        var calls = 0
        val result = flow.poll(60, 5, { connections.add(it) }) {
            if (++calls == 1) throw java.io.IOException()
            PollReply("ok")
        }
        assertEquals("ok", result)
        assertEquals(listOf(false, true), connections)
        assertEquals(15000L, time)
    }

    @Test fun offlinePollingStillExpires() {
        var calls = 0
        val failure = assertThrows(LoginFailure::class.java) {
            runBlocking { flow.poll(12, 5) { calls++; throw java.io.IOException() } }
        }
        assertEquals(Problem.EXPIRED, failure.reason)
        assertEquals(1, calls)
        assertEquals(12000L, time)
    }
}
