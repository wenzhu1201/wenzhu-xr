package com.wenzhu.lanagent.platform

import android.content.Intent
import android.os.Bundle
import android.util.Log
import com.pico.spatial.ui.platform.stub.SpatialLaunchActivity

/**
 * 入口。
 *
 * 这里只做一件事：把「耳朵」的前台服务拉起来，之后球藏起来麦也不会聋。
 *
 * 以前这里还会弹"允许文竹录屏吗"——那是截图/录屏的总开关，每次进 App 都得点一次允许。
 * 现在截图和录屏都拿掉了，所以进来不再问任何权限，也不弹任何窗，叫一声就应。
 */
class LaunchActivity : SpatialLaunchActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        try {
            startForegroundService(Intent(this, MicService::class.java))
        } catch (e: Exception) {
            Log.e("Wenzhu", "前台服务起不来", e)
        }

        Log.i("Wenzhu", "文竹起来了：只听话，不录屏")
    }
}
