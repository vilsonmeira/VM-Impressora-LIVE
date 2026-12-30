package br.com.vm.impressoralive

import android.os.Handler
import android.os.Looper
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class TikTokBridgeClient {
    private val client = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()
    private var socket: WebSocket? = null
    private val main = Handler(Looper.getMainLooper())
    private var manualDisconnect = false
    private var lastUrl: String? = null
    private var lastUsername: String = ""
    private var lastOnStatus: ((String) -> Unit)? = null
    private var lastOnEvent: ((String, String, String, String) -> Unit)? = null
    private var reconnectDelayMs = 3000L

    private fun scheduleReconnect() {
        val url = lastUrl ?: return
        val onStatus = lastOnStatus ?: return
        val onEvent = lastOnEvent ?: return
        if (manualDisconnect) return
        main.post { onStatus("RECONECTANDO automaticamente...") }
        main.postDelayed({
            if (!manualDisconnect) connect(url, lastUsername, onStatus, onEvent)
        }, reconnectDelayMs)
        reconnectDelayMs = minOf(reconnectDelayMs * 2, 30000L)
    }

    fun connect(url: String, tiktokUsername: String = "", onStatus: (String) -> Unit, onEvent: (String, String, String, String) -> Unit) {
        manualDisconnect = false
        lastUrl = url
        lastUsername = tiktokUsername
        lastOnStatus = onStatus
        lastOnEvent = onEvent
        socket?.close(1000, "Reconectando")
        socket = null
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("wss://") && !cleanUrl.startsWith("ws://")) {
            onStatus("Informe um endereço WebSocket ws:// ou wss://")
            return
        }
        val request = Request.Builder().url(cleanUrl).build()
        socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: okhttp3.Response) {
                reconnectDelayMs = 3000L
                if (lastUsername.isNotBlank()) {
                    webSocket.send(JSONObject().put("type", "set_username").put("username", lastUsername).toString())
                }
                main.post { onStatus("PONTE CONECTADA • aguardando TikTok") }
            }
            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val json = JSONObject(text)
                    if (json.optString("type") == "status") {
                        main.post {
                            onStatus(when (json.optString("status")) {
                                "live_connected" -> "AO VIVO • imprimindo eventos"
                                "waiting_live" -> "PONTE CONECTADA • aguardando você entrar ao vivo"
                                "bridge_connected" -> "PONTE CONECTADA • aguardando TikTok"
                                "disconnected" -> "LIVE ENCERRADA • aguardando a próxima"
                                else -> json.optString("status", "Conectado")
                            })
                        }
                    } else if (json.optString("type") == "event") {
                        val kind = json.optString("event")
                        val user = json.optString("username", "TikTok")
                        val detail = when (kind) {
                            "gift" -> json.optString("gift", "Presente")
                            "comment" -> json.optString("text", "Comentário")
                            "like" -> "Curtidas: " + json.optInt("count", 1)
                            "follow" -> "NOVO SEGUIDOR"
                            "member" -> "ENTROU NA LIVE"
                            "share" -> "COMPARTILHOU A LIVE"
                            else -> kind.uppercase()
                        }
                        main.post { onEvent(user, kind, detail, json.optString("avatar", "")) }
                    }
                } catch (_: Exception) { }
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: okhttp3.Response?) {
                scheduleReconnect()
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (manualDisconnect) {
                    main.post { onStatus("DESLIGADO") }
                } else {
                    scheduleReconnect()
                }
            }
        })
    }

    fun disconnect() {
        manualDisconnect = true
        socket?.close(1000, "App desconectado")
        socket = null
    }
}
