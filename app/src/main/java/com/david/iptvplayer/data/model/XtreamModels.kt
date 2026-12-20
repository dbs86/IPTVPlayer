package com.david.iptvplayer.data.model

data class XtreamCredentials(
    val server: String,
    val username: String,
    val password: String
)

data class AccountInfo(
    val status: String,
    val expiryDate: String,
    val maxConnections: Int,
    val activeConnections: Int,
    val serverAddress: String
)

data class XtreamSession(
    val credentials: XtreamCredentials,
    val accountInfo: AccountInfo
)
