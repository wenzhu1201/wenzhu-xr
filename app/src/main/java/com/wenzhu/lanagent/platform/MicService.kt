package com.wenzhu.lanagent.platform

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.util.Log
import com.wenzhu.lanagent.R
import com.wenzhu.lanagent.core.Session

/**
 * 让"耳朵"能在窗口看不见、她在别的应用里的时候也活着。
 *
 * 系统规定：没有麦克风类型的前台服务，后台应用录音会被静音（读到全 0）。
 * 所以这个服务什么都不干，只是把进程钉在前台，让耳朵一直开着眼。
 * 通知设成最低优先级，不响不震，基本不影响她。
 */
class MicService : Service() {

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        if (nm != null && nm.getNotificationChannel(CH) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CH, "文竹在听", NotificationManager.IMPORTANCE_MIN).apply {
                    setShowBadge(false)
                    enableVibration(false)
                    setSound(null, null)
                    enableLights(false)
                }
            )
        }
        val n = Notification.Builder(this, CH)
            .setContentTitle("文竹")
            .setContentText("一直在听 · 叫「文竹文竹」就行")
            .setSmallIcon(R.drawable.ic_stat_wenzhu)
            .setOngoing(true)
            .build()
        try {
            startForeground(NOTI_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } catch (e: Exception) {
            // 没给麦克风权限时系统会直接拒绝（别人的机器第一次装上还没点允许）
            // 这里绝不能崩：球和设置面板照常能用，等允许了再开耳朵。
            Log.w("Wenzhu", "前台服务没进成：${e.javaClass.simpleName}")
            stopSelf()
            return
        }

        Session.start(applicationContext)         // 连大脑
        Session.startEars(applicationContext)     // 开麦（此时才不会被静音）
        Log.i("Wenzhu", "前台服务已起，耳朵常年开着")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    private companion object {
        const val CH = "wenzhu_ears"
        const val NOTI_ID = 1001
    }
}

