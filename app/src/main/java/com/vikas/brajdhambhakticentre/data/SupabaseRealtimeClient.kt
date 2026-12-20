package com.vikas.brajdhambhakticentre.data

import com.vikas.brajdhambhakticentre.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Listens to Supabase Realtime (Phoenix Channels) over WebSocket for live INSERT/UPDATE/DELETE
 * events on public tables so the Android app refreshes immediately when Admin publishes changes.
 */
class SupabaseRealtimeClient(
    private val scope: CoroutineScope,
    private val onDatabaseChange: () -> Unit
) {
    private val client = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    private var webSocket: WebSocket? = null
    private var heartbeatJob: Job? = null
    private var refCounter = 1

    fun connect() {
        val baseUrl = BuildConfig.SUPABASE_URL.trimEnd('/')
        val anonKey = BuildConfig.SUPABASE_ANON_KEY
        if (!baseUrl.startsWith("http") || anonKey.isBlank()) return

        disconnect()
        val wsBase = baseUrl.replace("https://", "wss://").replace("http://", "ws://")
        val url = "$wsBase/realtime/v1/websocket?apikey=$anonKey&vsn=1.0.0"

        val request = Request.Builder().url(url).build()
        webSocket = client.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    val joinPayload = JSONObject().apply {
                        put("topic", "realtime:public")
                        put("event", "phx_join")
                        put(
                            "payload",
                            JSONObject().apply {
                                put(
                                    "config",
                                    JSONObject().apply {
                                        put(
                                            "postgres_changes",
                                            JSONArray().apply {
                                                put(
                                                    JSONObject().apply {
                                                        put("event", "*")
                                                        put("schema", "public")
                                                    }
                                                )
                                            }
                                        )
                                    }
                                )
                            }
                        )
                        put("ref", (refCounter++).toString())
                    }
                    webSocket.send(joinPayload.toString())

                    heartbeatJob?.cancel()
                    heartbeatJob = scope.launch(Dispatchers.IO) {
                        while (isActive) {
                            delay(25_000L)
                            val hb = JSONObject().apply {
                                put("topic", "phoenix")
                                put("event", "heartbeat")
                                put("payload", JSONObject())
                                put("ref", (refCounter++).toString())
                            }
                            webSocket.send(hb.toString())
                        }
                    }
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    val json = runCatching { JSONObject(text) }.getOrNull() ?: return
                    if (json.optString("event") == "postgres_changes") {
                        onDatabaseChange()
                    }
                }
            }
        )
    }

    fun disconnect() {
        heartbeatJob?.cancel()
        heartbeatJob = null
        webSocket?.close(1000, "Lifecycle stopped")
        webSocket = null
    }
}
