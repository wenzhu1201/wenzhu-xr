package com.wenzhu.lanagent.ui

import android.util.Log
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wenzhu.lanagent.Prefs
import com.wenzhu.lanagent.core.Session
import kotlinx.coroutines.delay

/**
 * 一个窗口里两层：
 *   底层是那颗球（平时只看得见它）；
 *   捏一下球，设置面板从右边滑出来——换大模型、换耳朵。
 * 20 秒没动、或者点面板里的「收起」，面板就收掉，只剩球。
 */
@Composable
fun WenzhuRoot() {
    var open by remember { mutableStateOf(false) }
    val ctx = Session.app
    val ip = ctx?.let { Prefs.ip(it) } ?: "192.168.31.160"
    val port = ctx?.let { Prefs.port(it) } ?: 8770

    // 开了就自己倒计时收起，不用手也行
    LaunchedEffect(open) {
        if (open) {
            delay(20_000)
            open = false
        }
    }

    Box(Modifier.fillMaxSize()) {
        // 球的区域：整块都能点（手够着它就等于捏了球）
        Box(
            Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    open = !open
                    Log.i("WenzhuPanel", "tap orb -> open=$open ($ip:$port)")
                }
        ) {
            WenzhuOrb()
        }

        if (open) {
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .padding(16.dp)
                    // 面板自己的空白处点一下不要误收（吞掉点击）
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { }
            ) {
                SettingsPanel(ip, port) { open = false }
            }
        }
    }
}
