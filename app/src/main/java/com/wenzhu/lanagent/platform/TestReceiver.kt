package com.wenzhu.lanagent.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.wenzhu.lanagent.Prefs
import com.wenzhu.lanagent.net.Brain

/**
 * 只在调试时用：改大脑地址、看状态。
 *
 *   adb shell am broadcast -a com.wenzhu.lanagent.TEST --es cmd ip --es v 10.0.2.2
 *   adb shell am broadcast -a com.wenzhu.lanagent.TEST --es cmd state
 *
 * 截图 / 录屏 / 手势那几条已经随功能一起删掉了。
 */
class TestReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val cmd = intent.getStringExtra("cmd").orEmpty()
        Log.i("Wenzhu", "调试命令：$cmd")
        when (cmd) {
            "ip" -> {
                // 模拟器里 192.168.31.160 走不通，得改成 10.0.2.2（宿主机的回环）
                val v = intent.getStringExtra("v").orEmpty()
                if (v.isNotEmpty()) {
                    Prefs.save(ctx, v, "8770", Prefs.token(ctx))
                    Brain.connect(v, 8770, Prefs.token(ctx))
                    Log.i("Wenzhu", "大脑地址改成 $v:8770")
                }
            }
            "state" -> Log.i(
                "Wenzhu",
                "状态 大脑在线=${Brain.connected} 错误=${Brain.lastError}"
            )
            "panel" -> {
                // 调试用：不开手也能把设置面板拨出来看看
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    com.wenzhu.lanagent.core.Panel.open = !com.wenzhu.lanagent.core.Panel.open
                    Log.i("WenzhuPanel", "调试拨面板 -> open=${com.wenzhu.lanagent.core.Panel.open}")
                }
            }
        }
    }
}
