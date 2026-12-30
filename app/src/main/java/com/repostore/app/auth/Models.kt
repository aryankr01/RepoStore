package com.repostore.app.auth

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
class DeviceChallenge(
    @SerialName("device_code") val deviceCode: String,
    @SerialName("user_code") val userCode: String,
    @SerialName("verification_uri") val verificationUri: String,
    @SerialName("expires_in") val expiresIn: Long,
    val interval: Long = 5
)

@Serializable
class PollReply(
    @SerialName("access_token") val accessToken: String? = null,
    val error: String? = null,
    val interval: Long = 0
)

@Serializable
data class Profile(val login: String, @SerialName("avatar_url") val avatar: String)
