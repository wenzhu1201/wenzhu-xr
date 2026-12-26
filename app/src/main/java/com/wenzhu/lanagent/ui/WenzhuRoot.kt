package com.wenzhu.lanagent.ui

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Text
import com.wenzhu.lanagent.Prefs
import com.wenzhu.lanagent.core.OrbPlace
import com.wenzhu.lanagent.core.Panel
import com.wenzhu.lanagent.core.Session
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

/** 拖动时每像素挪多少米：density=2 时 1px=0.5mm，拖 20cm 要屏幕上下一个来回。 */
private const val METERS_PER_PX = 0.0005f

/**
 * 一个窗口里两层：
 *   底层是那颗球（平时只看得见它）；
 *   点一下球：设置面板从右边滑出来，换大模型、换耳朵；
 *   捏住球上下拖：整颗球顺着视线前后走 —— 往下拖靠近你，往上拖推远，松手就停在那个距离；
 *   双击球：回到窗口正中间。
 */
@Composable
fun WenzhuRoot() {
    val ctx = Session.app
    val ip = Session.currentIp.ifEmpty { ctx?.let { Prefs.ip(it) } ?: "192.168.31.160" }
    val port = Session.currentPort.takeIf { it > 0 } ?: (ctx?.let { Prefs.port(it) } ?: 8770)

    // 开了就自己倒计时收起，不用手也行
    LaunchedEffect(Panel.open) {
        if (Panel.open) {
            delay(20_000)
            Panel.open = false
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        // 面板拖动能走多远：窗口只有 400dp，面板本身就 340dp 宽，
        // 按窗口一半的余量给（超出窗口边界一点点会被裁，但也比挪不动强）
        val roomX = with(LocalDensity.current) { (maxWidth * 0.18f).toPx() }
        val roomY = with(LocalDensity.current) { (maxHeight * 0.22f).toPx() }

        // 球的区域：整块都能点、能拖（手够着球就等于捏住了）
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                            Panel.open = !Panel.open
                            Log.i("WenzhuPanel", "tap orb -> open=${Panel.open} ($ip:$port)")
                        },
                        onDoubleTap = {
                            OrbPlace.reset()
                            Log.i("WenzhuOrbPlace", "双击复位 -> 0cm")
                        }
                    )
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragEnd = { Log.i("WenzhuOrbPlace", "拖完 ${OrbPlace.text}") }
                    ) { change, drag ->
                        change.consume()
                        // 往下拖 = 朝你这边拉（近）；往上拖 = 推远
                        OrbPlace.nudge(-drag.y * METERS_PER_PX)
                    }
                }
        ) {
            WenzhuOrb()
        }

        // 挪过位置就在底部给一句，省得"到底挪了多少"靠猜
        if (abs(OrbPlace.near) > 0.012f) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xF2131D2A))
                    .padding(horizontal = 16.dp, vertical = 7.dp)
            ) {
                Text(OrbPlace.text, color = Color(0xFF9FE0FF), fontSize = 12.sp)
            }
        }

        if (Panel.open) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    // 拖到哪儿就停在哪儿（Panel.dx/dy 记着，收起来再打开还在原处）
                    .offset { IntOffset(Panel.dx.roundToInt(), Panel.dy.roundToInt()) }
                    // 面板自己的空白处点一下不要误收（吞掉点击）
                    .pointerInput(Unit) { detectTapGestures { } }
            ) {
                SettingsPanel(ip, port, onClose = { Panel.open = false }) { d ->
                    Panel.drag(d.x, d.y, roomX, roomY)
                }
            }
        }
    }
}
