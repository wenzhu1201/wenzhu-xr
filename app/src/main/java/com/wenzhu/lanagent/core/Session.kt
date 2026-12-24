package com.wenzhu.lanagent.core

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wenzhu.lanagent.Prefs
import com.wenzhu.lanagent.net.Brain
import com.wenzhu.lanagent.voice.Kws
import com.wenzhu.lanagent.voice.Speaker
import com.wenzhu.lanagent.voice.VoiceLoop

/**
 * 文竹的"活着"的部分：耳朵、嘴、跟大脑的那根线。
 *
 * 这些跟界面没关系——窗口关掉、她去逛别的应用，耳朵也得一直听着，
 * 不然叫一声「文竹文竹」就没人应了。所以全挂在 Application 上，不挂在 Composable 上。
 */
object Mood {
    var online by mutableStateOf(false)      // 大脑通不通
    var awake by mutableStateOf(false)       // 被叫醒了没有
    var mood by mutableStateOf("listen")     // listen / think / speak
    @Volatile var lastTalk = 0L

    // 截图 / 录屏 / 手部追踪已经整个拿掉了：球只负责听、想、说，不再碰画面
}

private const val TAG = "Wenzhu"

object Session {
    private val main = Handler(Looper.getMainLooper())

    /** 给界面层拿 IP/端口用的（头显上只认这一份配置）。 */
    @Volatile var app: Context? = null
        private set

    @Volatile private var started = false
    @Volatile private var earsOn = false

    fun start(ctx: Context) {
        if (started) return
        started = true
        app = ctx.applicationContext

        Speaker.init(ctx)
        Speaker.onStart = {
            VoiceLoop.muted = true                 // 自己说话时把耳朵捂上
            Kws.paused = true
            main.post { Mood.mood = "speak" }
        }
        Speaker.onDone = {
            main.post {
                Mood.mood = "listen"
                Mood.lastTalk = System.currentTimeMillis()
            }
            main.postDelayed({ VoiceLoop.muted = false; Kws.paused = false }, 450)
        }

        // 头显自己认「文竹文竹」：认到就先点亮球，再告诉大脑我醒了
        Kws.onHit = {
            main.post {
                Mood.awake = true
                Mood.mood = "listen"
                Mood.lastTalk = System.currentTimeMillis()
            }
            Brain.kwsWake()
        }
        if (!Kws.start(ctx)) Log.w(TAG, "唤醒词模型没起来，退回靠大脑判断")

        Brain.onConnected = { on ->
            Log.i(TAG, if (on) "连上大脑了" else "大脑断线，等它回来")
            main.post { Mood.online = on }
        }
        Brain.onWake = { on ->
            Log.i(TAG, if (on) "被叫醒了" else "睡下")
            main.post {
                Mood.awake = on
                if (on) {
                    Mood.mood = "listen"
                    Mood.lastTalk = System.currentTimeMillis()
                }
            }
        }
        Brain.onState = { s ->
            main.post {
                when (s) {
                    "thinking" -> Mood.mood = "think"
                    "idle" -> if (Mood.mood != "speak") Mood.mood = "listen"
                }
            }
        }
        Brain.onAudio = { bytes, mime -> Speaker.play(ctx, bytes, mime) }

        Brain.connect(Prefs.ip(ctx), Prefs.port(ctx), Prefs.token(ctx))

        // 两分钟没人理就自己睡下（球暗掉），但耳朵继续听着，随时还能再叫醒
        Thread {
            while (true) {
                Thread.sleep(1000)
                if (Mood.awake && System.currentTimeMillis() - Mood.lastTalk > 120_000) {
                    main.post { Mood.awake = false }
                }
            }
        }.apply { isDaemon = true; name = "sleepy" }.start()
    }

    /**
     * 开耳朵。必须在前台服务（麦克风类型）跑起来之后再开——
     * 没有前台服务时，系统会把后台应用的录音"静音"（读到全 0），
     * 表现就是：球一藏起来，麦克风就聋了。
     */
    fun startEars(ctx: Context) {
        if (earsOn) return
        earsOn = true
        val ok = VoiceLoop.start { pcm -> Brain.sendUtterance(pcm) }
        Log.i(TAG, if (ok) "麦克风已开，一直在听" else "麦克风打不开（权限？）")
    }
}
