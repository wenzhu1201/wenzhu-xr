package com.wenzhu.lanagent.net

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * 头显里的「设置」只做切换，不写死任何模型名：
 * 列表和当前值全都问大脑要（别人装的是他自己的模型，我们事先不知道）。
 *
 * 只碰三个接口：/api/llm/scan（有哪些模型）、/api/llm（换成哪个）、/api/asr（换耳朵）。
 * 扫硬盘、填 Key、指路径这些重活留在电脑端控制台。
 */
object Settings {
    private val JSON = "application/json; charset=utf-8".toMediaType()
    private val http = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private fun call(ip: String, port: Int, path: String, body: JSONObject? = null): JSONObject {
        try {
            val b = Request.Builder().url("http://$ip:$port$path")
            val req = if (body == null) b.get().build()
            else b.post(body.toString().toRequestBody(JSON)).build()
            http.newCall(req).execute().use { r ->
                val text = r.body?.string().orEmpty()
                return try {
                    JSONObject(text)
                } catch (e: Exception) {
                    JSONObject().put("ok", false).put("error", "大脑回了看不懂的东西：${text.take(100)}")
                }
            }
        } catch (e: Exception) {
            return JSONObject().put("ok", false).put("error", "连不上大脑：${e.message ?: e.javaClass.simpleName}")
        }
    }

    data class Model(val host: String, val baseUrl: String, val name: String)
    data class Ear(val backend: String, val model: String, val label: String, val baseUrl: String = "")

    /** 现在在用哪个大模型。 */
    fun currentLlm(ip: String, port: Int): String =
        call(ip, port, "/api/llm").optJSONObject("current")?.optString("model").orEmpty()

    /** 两台机器上现成的 ollama 模型（别人只有一个 host 也没关系）。 */
    fun llmModels(ip: String, port: Int): List<Model> {
        val out = ArrayList<Model>()
        val hosts = call(ip, port, "/api/llm/scan").optJSONArray("hosts") ?: return out
        for (i in 0 until hosts.length()) {
            val h = hosts.optJSONObject(i) ?: continue
            val host = h.optString("label")
            val base = h.optString("base_url")
            val arr = h.optJSONArray("models") ?: continue
            for (j in 0 until arr.length()) {
                val m = arr.optJSONObject(j)?.optString("name").orEmpty()
                if (m.isNotEmpty()) out.add(Model(host, base, m))
            }
        }
        return out
    }

    /** 换成这个模型（本机 ollama，不探云端——云端要填 Key，那属于电脑端的事）。 */
    fun applyLlm(ip: String, port: Int, baseUrl: String, model: String): JSONObject =
        call(ip, port, "/api/llm", JSONObject()
            .put("provider", "ollama")
            .put("base_url", baseUrl)
            .put("model", model))

    /** 现在用哪个耳朵，和可选的几档。 */
    fun ears(ip: String, port: Int): Pair<String, List<Ear>> {
        val o = call(ip, port, "/api/asr")
        val cur = o.optJSONObject("current")?.optString("label")
            ?: o.optJSONObject("current")?.optString("backend").orEmpty()
        val out = ArrayList<Ear>()
        val arr = o.optJSONArray("options") ?: return cur to out
        for (i in 0 until arr.length()) {
            val it = arr.optJSONObject(i) ?: continue
            out.add(Ear(it.optString("backend"), it.optString("model"),
                it.optString("label"), it.optString("base_url")))
        }
        return cur to out
    }

    fun applyEar(ip: String, port: Int, backend: String, model: String, baseUrl: String = ""): JSONObject {
        val body = JSONObject().put("backend", backend).put("model", model)
        if (baseUrl.isNotEmpty()) body.put("base_url", baseUrl)   // 云端要带地址，Key 用电脑端存好的
        return call(ip, port, "/api/asr", body)
    }

    /** 念白现在是什么状态（只读：音源固定、服务在不在）。 */
    fun voice(ip: String, port: Int): String {
        val t = call(ip, port, "/api/tts").optJSONObject("current") ?: return ""
        val mine = t.optString("mode") == "gptsovits"
        val alive = t.optBoolean("running")
        return when {
            mine && alive -> "你的声音"
            mine -> "你的声音（服务没起来）"
            else -> "默认女声"
        }
    }
}
