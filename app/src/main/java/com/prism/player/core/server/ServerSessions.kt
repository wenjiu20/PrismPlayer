package com.prism.player.core.server

import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.prism.player.BuildConfig
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Request
import java.security.MessageDigest
import java.util.UUID

internal class ClientIdentity(private val installation: String, model: String, version: String) {
    private fun clean(value: String) = value.filter { it in ' '..'~' && it != '"' && it != '\\' }.trim()
    val device = clean(model).ifBlank { "Android" }
    private val release = clean(version)

    fun id(serverId: String, username: String): String {
        val key = "$installation:$serverId:${username.trim().lowercase()}"
        return MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }

    fun header(serverId: String, username: String, token: String? = null): String {
        val base = "MediaBrowser Client=\"Prism\", Device=\"$device\", DeviceId=\"${id(serverId, username)}\", Version=\"$release\""
        return if (token.isNullOrBlank()) base else "$base, Token=\"${clean(token)}\""
    }
}

internal class SessionInterceptor(private val reject: (String, String) -> Unit) : Interceptor {
    class Account(val id: String)

    override fun intercept(chain: Interceptor.Chain): okhttp3.Response {
        val request = chain.request()
        val response = chain.proceed(request)
        val account = request.tag(Account::class.java)
        if (account != null && response.code == 401 && response.request.url == request.url) {
            request.header("X-Emby-Token")?.let { reject(account.id, it) }
        }
        return response
    }
}

internal object ServerSessions {
    private lateinit var app: Application
    val repo by lazy { ServerRepository(app) }
    val identity by lazy {
        val prefs = app.getSharedPreferences("prism_install", Context.MODE_PRIVATE)
        val installation = prefs.getString("device_install_id", null) ?: UUID.randomUUID().toString().also {
            prefs.edit().putString("device_install_id", it).apply()
        }
        ClientIdentity(installation, "${Build.MANUFACTURER} ${Build.MODEL}", BuildConfig.VERSION_NAME)
    }

    fun init(application: Application) { app = application }

    fun authorize(builder: Request.Builder, server: MediaServerConfig) {
        val name = if (server.protocol == ServerProtocol.EMBY) "X-Emby-Authorization" else "Authorization"
        builder.header(name, identity.header(server.id, server.username, server.accessToken))
            .header("X-Emby-Token", server.accessToken)
            .header("User-Agent", com.prism.player.core.network.PrismUserAgent.forServer(server.customUserAgent, server.customHttpHeaders))
            .tag(SessionInterceptor.Account::class.java, SessionInterceptor.Account(server.id))
    }

    fun imageAccount(url: HttpUrl): MediaServerConfig? {
        val id = url.fragment?.removePrefix("prism-account=")
        return repo.servers.value.singleOrNull { server ->
            server.protocol == ServerProtocol.FEINIU && server.accessToken.isNotBlank() &&
                (id == null || id == server.id) && server.allLines().any { line ->
                    if (line.isEmpty()) return@any false
                    val root = (FeiniuMediaClient.apiRoot(line) + "/api/v1/sys/img/").toHttpUrlOrNull()
                    root != null && root.scheme == url.scheme && root.host == url.host &&
                        root.port == url.port && url.encodedPath.startsWith(root.encodedPath)
                }
        }
    }

    // Serialize with UI edits. Only the first rejection of the current token can notify.
    fun reject(id: String, token: String) {
        if (token.isBlank()) return
        Handler(Looper.getMainLooper()).post {
            val server = repo.servers.value.firstOrNull { it.id == id && it.accessToken == token }
                ?: return@post
            repo.upsert(server.copy(accessToken = ""), replaceSession = true)
            Toast.makeText(app, "「${server.name}」登录已失效，请在资源页编辑服务器并重新登录", Toast.LENGTH_LONG).show()
        }
    }
}
