package com.wenzhu.lanagent.platform

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import com.pico.spatial.ui.platform.stub.SpatialLaunchActivity

/**
 * 入口。
 *
 * 这里只做两件事：
 *   1. 麦克风权限——第一次装上（别人的机器）一定要先问一次，不然前台服务会被系统直接拦掉；
 *   2. 把「耳朵」的前台服务拉起来，之后球藏起来麦也不会聋。
 *
 * 以前这里还会弹"允许文竹录屏吗"——那是截图/录屏的总开关，每次进 App 都得点一次允许。
 * 现在截图和录屏都拿掉了，所以进来只问麦克风这一件事。
 */
class LaunchActivity : SpatialLaunchActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val got = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!got) {
            Log.i("Wenzhu", "还没有麦克风权限，先问一下")
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1001)
        }
        startEars()

        Log.i("Wenzhu", "文竹起来了：只听话，不录屏")
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, perms, results)
        val ok = results.isNotEmpty() && results[0] == PackageManager.PERMISSION_GRANTED
        Log.i("Wenzhu", if (ok) "麦克风权限给了" else "麦克风权限被拒了（球还能用，但听不见）")
        if (ok) startEars()          // 给了马上就开，不用退出去重进
    }

    private fun startEars() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        try {
            startForegroundService(Intent(this, MicService::class.java))
        } catch (e: Exception) {
            Log.e("Wenzhu", "前台服务起不来", e)
        }
    }
}
