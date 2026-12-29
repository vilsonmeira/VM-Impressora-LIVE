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

    fun connect(url: String, onStatus: (String) -> Unit, onEvent: (String, String, String, String) -> Unit) {
        disconnect()
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("wss://") && !cleanUrl.startsWith("ws://")) {
            onStatus("Informe um endereço WebSocket ws:// ou wss://")
            return
        }
        val request = Request.Builder().url(cleanUrl).build()
        socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: okhttp3.Response) {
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
                main.post { onStatus("ERRO NA PONTE: " + (t.message ?: "sem conexão")) }
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                main.post { onStatus("PONTE DESCONECTADA") }
            }
        })
    }

    fun disconnect() {
        socket?.close(1000, "App desconectado")
        socket = null
    }
}
