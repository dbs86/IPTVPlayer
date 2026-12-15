package com.david.iptvplayer.data

import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** Turns an exception into something worth showing on a TV screen. */
fun Throwable.userMessage(): String = when (this) {
    is UnknownHostException -> "Can't reach the server. Check the address and your connection."
    is SocketTimeoutException -> "The server took too long to respond."
    is IllegalArgumentException -> "That server address doesn't look right."
    else -> message ?: "Something went wrong."
}
