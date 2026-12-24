package com.wenzhu.lanagent.net

import android.os.Handler
import android.os.Looper
import android.util.Base64
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString.Companion.toByteString
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class ChatLine(val who: String, val text: String)   // who: me / ai / tool

/**
 * 头显只干一件事：把话送上去、把回话接下来。
 * 识别、思考、合成全在大脑那边，头显这边不做任何模型计算。
 * 断线自动重连（大脑重启、WiFi 抖动都靠它）。
 */
object Brain {
    private val main = Handler(Looper.getMainLooper())
    private val http = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private var ws: WebSocket? = null

    @Volatile private var want = false
    @Volatile private var lastIp = "192.168.31.160"
    @Volatile private var lastPort = 8770
    @Volatile private var lastToken = ""

    @Volatile var connected = false
        private set

    @Volatile var lastError = ""

    var onState: ((String) -> Unit)? = null
    var onLine: ((ChatLine) -> Unit)? = null
    var onAudio: ((ByteArray, String) -> Unit)? = null
    var onReady: ((String) -> Unit)? = null            // 参数是模型名
    var onNodes: ((List<String>) -> Unit)? = null
    var onWake: ((Boolean) -> Unit)? = null            // 被叫醒 / 睡下
    var onConnected: ((Boolean) -> Unit)? = null

    private fun ui(block: () -> Unit) = main.post { block() }

    private val retry = object : Runnable {
        override fun run() {
            if (want) open()
        }
    }

    /** 连上（或换个地址重连）。失败会自动重试，不用用户再点。 */
    fun connect(ip: String, port: Int, token: String) {
        lastIp = ip
        lastPort = port
        lastToken = token
        want = true
        main.removeCallbacks(retry)
        open()
    }

    private fun open() {
        try {
            ws?.cancel()
        } catch (_: Exception) {
        }
        val req = Request.Builder().url("ws://$lastIp:$lastPort/ws/headset?token=$lastToken").build()
        ws = http.newWebSocket(req, listener)
    }

    fun shutdown() {
        want = false
        main.removeCallbacks(retry)
        try {
            ws?.close(1000, "bye")
        } catch (_: Exception) {
        }
        ws = null
        connected = false
    }

    private val listener = object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            ui { onState?.invoke("idle") }
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            val o = try {
                JSONObject(text)
            } catch (e: Exception) {
                return
            }
            when (o.optString("type")) {
                "ready" -> {
                    connected = true
                    val model = o.optString("model")
                    ui {
                        onConnected?.invoke(true)
                        onReady?.invoke(model)
                        onNodes?.invoke(namesOf(o))
                    }
                }
                "wake" -> {
                    val on = o.optBoolean("on")
                    ui { onWake?.invoke(on) }
                }
                "nodes" -> ui { onNodes?.invoke(namesOf(o)) }
                "state" -> {
                    val s = o.optString("state")
                    ui { onState?.invoke(s) }
                }
                "status" -> {
                    val t = o.optString("text")
                    if (t.isNotEmpty()) ui { onLine?.invoke(ChatLine("tool", t)) }
                }
                "asr" -> {
                    val t = o.optString("text")
                    if (t.isNotEmpty()) ui { onLine?.invoke(ChatLine("me", t)) }
                }
                "reply" -> {
                    val t = o.optString("text")
                    ui { onLine?.invoke(ChatLine("ai", t)) }
                    val a = o.optString("audio")
                    if (a.isNotEmpty()) {
                        val bytes = Base64.decode(a, Base64.DEFAULT)
                        val mime = o.optString("mime").ifEmpty { "audio/mpeg" }
                        ui { onAudio?.invoke(bytes, mime) }
                    }
                }
            }
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            connected = false
            lastError = t.message ?: t.javaClass.simpleName
            ui {
                onConnected?.invoke(false)
                onState?.invoke("offline")
            }
            if (want) main.postDelayed(retry, 3000)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            connected = false
            ui {
                onConnected?.invoke(false)
                onState?.invoke("offline")
            }
            if (want) main.postDelayed(retry, 3000)
        }
    }

    private fun namesOf(o: JSONObject): List<String> {
        val arr = o.optJSONArray("pcs") ?: return emptyList()
        val out = ArrayList<String>()
        for (i in 0 until arr.length()) {
            val p = arr.optJSONObject(i) ?: continue
            val name = p.optString("name")
            if (name.isNotEmpty()) out.add(if (p.optBoolean("online")) "$name ·在线" else "$name ·离线")
        }
        return out
    }

    fun ask(text: String) {
        ws?.send(JSONObject().put("type", "ask").put("text", text).toString())
    }

    fun asrStart() {
        ws?.send(JSONObject().put("type", "asr_start").put("sr", 16000).toString())
    }

    fun asrChunk(pcm: ByteArray) {
        ws?.send(pcm.toByteString())
    }

    fun asrEnd() {
        ws?.send(JSONObject().put("type", "asr_end").put("sr", 16000).toString())
    }

    /** 头显自己认出了「文竹文竹」，告诉大脑我醒了（别等听写完再判断）。 */
    fun kwsWake() {
        ws?.send(JSONObject().put("type", "wake_kws").toString())
    }

    /** 一整句话直接丢上去：开头一帧 JSON，中间若干二进制，最后一帧 JSON。 */
    fun sendUtterance(pcm: ByteArray) {
        val s = ws
        if (s == null || !connected || pcm.isEmpty()) {
            android.util.Log.w("Brain", "这句没发出去：连接=$connected 字节=${pcm.size}")
            return
        }
        try {
            s.send(JSONObject().put("type", "asr_start").put("sr", 16000).toString())
            var i = 0
            while (i < pcm.size) {
                val n = minOf(8192, pcm.size - i)
                s.send(pcm.copyOfRange(i, i + n).toByteString())
                i += n
            }
            s.send(JSONObject().put("type", "asr_end").put("sr", 16000).toString())
            android.util.Log.i("Brain", "已上传 ${pcm.size / 32}ms 语音")
        } catch (e: Exception) {
            android.util.Log.e("Brain", "上传出错", e)
        }
    }
}
