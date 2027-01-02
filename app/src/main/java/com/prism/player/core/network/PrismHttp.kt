package com.prism.player.core.network

import okhttp3.ConnectionPool
import okhttp3.OkHttpClient

/** Share sockets only. Each client owns its authentication, timeouts and dispatcher. */
internal object PrismHttp {
    private val pool = ConnectionPool()
    fun builder() = OkHttpClient.Builder().connectionPool(pool)
}
