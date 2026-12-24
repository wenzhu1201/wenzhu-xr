package com.wenzhu.lanagent.net

import android.util.Log
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.net.SocketTimeoutException

/**
 * 自己找电脑：电脑端的「文竹 PC」每 3 秒在局域网里喊一声，
 * 这里听着就行——装到别人的头显上也不用问他要 IP。
 *
 * 找得到就告诉调用方 IP 和端口；6 秒没听见就当没找到，继续用上次的地址。
 */
object Beacon {
    private const val PORT = 8771
    private const val WAIT_MS = 6000L

    fun find(onFound: (String, Int) -> Unit) {
        Thread {
            var sock: DatagramSocket? = null
            try {
                sock = DatagramSocket(null)
                sock.reuseAddress = true
                sock.broadcast = true
                sock.bind(InetSocketAddress(PORT))
                sock.soTimeout = 1200
                val buf = ByteArray(512)
                val deadline = System.currentTimeMillis() + WAIT_MS
                while (System.currentTimeMillis() < deadline) {
                    val pkt = DatagramPacket(buf, buf.size)
                    try {
                        sock.receive(pkt)
                    } catch (e: SocketTimeoutException) {
                        continue
                    }
                    val text = String(pkt.data, 0, pkt.length)
                    val o = runCatching { JSONObject(text) }.getOrNull() ?: continue
                    if (o.optString("magic") != "LANAGENT") continue
                    val ip = pkt.address?.hostAddress ?: continue
                    val port = o.optInt("port", 8770)
                    Log.i("WenzhuBeacon", "找到电脑 $ip:$port")
                    onFound(ip, port)
                    return@Thread
                }
                Log.i("WenzhuBeacon", "没听见广播，用上次的地址")
            } catch (e: Exception) {
                Log.w("WenzhuBeacon", "找电脑失败：${e.javaClass.simpleName} ${e.message}")
            } finally {
                runCatching { sock?.close() }
            }
        }.apply { isDaemon = true; name = "wenzhu-beacon" }.start()
    }
}
