package com.wenzhu.lanagent.ui

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Text
import com.wenzhu.lanagent.core.Panel
import com.wenzhu.lanagent.net.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val PANEL_BG = Color(0xF2131D2A)
private val ROW_BG = Color(0xFF1E2A3A)
private val ROW_ON = Color(0xFF2F6BED)
private val TXT_MAIN = Color(0xFFEAF1FA)
private val TXT_SUB = Color(0xFF93A5BC)

/**
 * 头显里的设置面板。窗口只有 400dp 见方，两组长列表一屏放不下（原来「语音识别」那组直接被裁到窗口外面，看着就是"选不了"），
 * 所以改成两个胶囊页签：点「大模型」看模型，点「语音识别」看耳朵，一组一组来，永远都在眼前。
 *
 * 列表全是问大脑要的，别人的电脑上装什么就显示什么；念白只显示状态（音源固定在电脑上）。
 */
@Composable
fun SettingsPanel(ip: String, port: Int, onClose: () -> Unit, onDrag: (Offset) -> Unit = {}) {
    var tab by remember { mutableStateOf("llm") }
    var loading by remember { mutableStateOf(true) }
    var note by remember { mutableStateOf("") }
    var llmCur by remember { mutableStateOf("—") }
    var llmCurHost by remember { mutableStateOf("") }
    var models by remember { mutableStateOf(listOf<Settings.Model>()) }
    var earCur by remember { mutableStateOf("—") }
    var ears by remember { mutableStateOf(listOf<Settings.Ear>()) }
    var voice by remember { mutableStateOf("—") }
    var busy by remember { mutableStateOf(false) }
    var lastH by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()

    fun reload() {
        scope.launch {
            loading = true
            note = ""
            val got = withContext(Dispatchers.IO) {
                val cur = Settings.currentLlm(ip, port)
                val ms = Settings.llmModels(ip, port)
                val (e, list) = Settings.ears(ip, port)
                val v = Settings.voice(ip, port)
                Triple(cur to ms, e to list, v)
            }
            llmCur = got.first.first.ifEmpty { "—" }
            llmCurHost = got.first.second.firstOrNull { it.name == got.first.first }?.host ?: ""
            models = got.first.second
            earCur = got.second.first.ifEmpty { "—" }
            ears = got.second.second
            voice = got.third.ifEmpty { "—" }
            loading = false
            Log.i("WenzhuPanel", "loaded llm=$llmCur(${models.size}) ear=$earCur(${ears.size}) voice=$voice")
        }
    }

    LaunchedEffect(Unit) { reload() }

    Column(
        Modifier
            // 窗口只有 400dp 见方：面板做窄一点（300dp），左右才留得下地方让你拖、也让球站得开
            .width(300.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(PANEL_BG)
            // 记一下面板到底多高：窗口只有 400dp 见方，高出去了就会被裁，看着就像"点不到"
            .onGloballyPositioned { c ->
                val h = c.size.height
                if (h != lastH) {
                    lastH = h
                    Log.i("WenzhuPanel", "panel ${c.size.width}x$h px, tab=$tab")
                }
            }
            .padding(16.dp)
    ) {
        // 顶上这条就是拖手：地方够大（整条都能捏），不像以前只能捏标题那一个小字
        DragBar(onDrag)

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("文竹 · 设置", color = TXT_MAIN, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(1.dp).weight(1f))
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(ROW_BG)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onClose() }
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) { Text("收起", color = TXT_MAIN, fontSize = 14.sp) }
        }

        // 两行并一行：窗口只有 400dp 高，一行省下来的地方够列表多显示一个模型
        Text(
            "念白 $voice · 电脑 $ip:$port" + if (loading) "（正在读…）" else "",
            color = TXT_SUB, fontSize = 11.sp, modifier = Modifier.padding(top = 7.dp, bottom = 8.dp)
        )

        // 两个页签：一屏只放一组，缩在窗口里的可能性就没了
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TabChip("大模型", tab == "llm") { tab = "llm" }
            TabChip("语音识别", tab == "asr") { tab = "asr" }
        }

        Text(
            if (tab == "llm") "现在：$llmCur${if (llmCurHost.isNotEmpty()) "（$llmCurHost）" else ""}"
            else "现在：$earCur",
            color = TXT_SUB, fontSize = 12.sp,
            modifier = Modifier.padding(top = 10.dp, bottom = 6.dp)
        )

        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 118.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (loading) {
                Text("正在问大脑…", color = TXT_SUB, fontSize = 13.sp)
            } else if (tab == "llm" && models.isEmpty()) {
                Text("这台电脑上没扫到 ollama 模型（先确认电脑端 ollama 在跑）", color = TXT_SUB, fontSize = 12.sp)
            } else if (tab == "asr" && ears.isEmpty()) {
                Text("这台电脑上没读到识别档位（先去电脑端「语音识别」页扫一遍）", color = TXT_SUB, fontSize = 12.sp)
            }

            if (tab == "llm") {
                models.forEach { m ->
                    val on = m.name == llmCur
                    RowItem(
                        title = m.name,
                        sub = m.host,
                        on = on,
                        busy = busy
                    ) {
                        busy = true
                        note = "正在切…"
                        scope.launch {
                            try {
                                val r = withContext(Dispatchers.IO) {
                                    Settings.applyLlm(ip, port, m.baseUrl, m.name)
                                }
                                if (r.optBoolean("ok")) {
                                    llmCur = m.name
                                    llmCurHost = m.host
                                    note = "已切到 ${m.name}，下次说话就用它"
                                } else {
                                    note = "没切成：" + r.optString("error")
                                }
                                Log.i("WenzhuPanel", "switch llm ${m.name} -> ${r.optBoolean("ok")} ${r.optString("error")}")
                            } catch (e: Exception) {
                                note = "没切成：" + (e.message ?: e.javaClass.simpleName)
                            } finally {
                                busy = false          // 不管成没成都要放开，否则后面点哪都没反应
                            }
                        }
                    }
                }
            } else {
                ears.forEach { e ->
                    val on = e.label == earCur
                    RowItem(
                        title = e.label.ifEmpty { "${e.backend} ${e.model}" },
                        sub = if (e.backend == "cloud") "云端" else "本机",
                        on = on,
                        busy = busy
                    ) {
                        busy = true
                        note = "正在换耳朵…"
                        scope.launch {
                            try {
                                val r = withContext(Dispatchers.IO) {
                                    Settings.applyEar(ip, port, e.backend, e.model, e.baseUrl)
                                }
                                if (r.optBoolean("ok")) {
                                    earCur = e.label
                                    note = "耳朵换成 " + e.label
                                } else {
                                    note = "没换成：" + r.optString("error")
                                }
                                Log.i("WenzhuPanel", "switch ear ${e.backend}/${e.model} -> ${r.optBoolean("ok")} ${r.optString("error")}")
                            } catch (ex: Exception) {
                                note = "没换成：" + (ex.message ?: ex.javaClass.simpleName)
                            } finally {
                                busy = false
                            }
                        }
                    }
                }
            }
        }

        Text(
            note.ifEmpty { "只做切换；扫模型、填 Key、指路径在电脑端「文竹 PC」" },
            color = TXT_SUB, fontSize = 10.sp, modifier = Modifier.padding(top = 8.dp)
        )

        // 手捏不稳、或者射线点着更省事的时候，用这排小按钮一格一格挪
        Row(
            Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MiniChip("←") { onDrag(Offset(-36f, 0f)) }
            MiniChip("→") { onDrag(Offset(36f, 0f)) }
            MiniChip("↑") { onDrag(Offset(0f, -36f)) }
            MiniChip("↓") { onDrag(Offset(0f, 36f)) }
            MiniChip("回中") { Panel.resetPlace() }
            Spacer(Modifier.weight(1f))
            MiniChip("刷新") { reload() }
        }
    }
}

/** 底部那排小胶囊按钮（挪面板 / 回中 / 刷新）。 */
@Composable
private fun MiniChip(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(ROW_BG)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onClick() }
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) { Text(label, color = TXT_MAIN, fontSize = 12.sp) }
}

/** 面板顶上的拖动条：整条都能捏，捏住往哪拖，整个面板就往哪走（左右、上下都行）。 */
@Composable
private fun DragBar(onDrag: (Offset) -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .height(40.dp)
            .clip(RoundedCornerShape(50))
            .background(Color(0xFF26374B))
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { Log.i("WenzhuPanel", "开始拖面板") },
                    onDragEnd = { Log.i("WenzhuPanel", "拖完面板 ${Panel.dx.toInt()},${Panel.dy.toInt()}") }
                ) { change, drag ->
                    change.consume()
                    onDrag(drag)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text("≡  按住这条拖面板（左右 / 上下）", color = TXT_SUB, fontSize = 12.sp)
    }
}

/** 页签胶囊：选中的那个是实心蓝，没选的是深色底。 */
@Composable
private fun TabChip(label: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (on) ROW_ON else ROW_BG)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onClick() }
            .padding(horizontal = 18.dp, vertical = 9.dp)
    ) {
        Text(
            label, color = if (on) Color.White else TXT_MAIN, fontSize = 14.sp,
            fontWeight = if (on) FontWeight.Bold else FontWeight.Normal
        )
    }
}

/** 一行可点的条目：左边标题（主）+ 小字（副），右边「当前」标记。 */
@Composable
private fun RowItem(title: String, sub: String, on: Boolean, busy: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (on) ROW_ON else ROW_BG)
            // 已经是当前这个就没什么可切的；正在切时先别连着点
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { if (!on && !busy) onClick() }
            .padding(horizontal = 14.dp, vertical = 9.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    title, color = TXT_MAIN, fontSize = 13.sp,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Normal
                )
                if (sub.isNotEmpty()) Text(sub, color = TXT_SUB, fontSize = 10.sp)
            }
            if (on) Text("当前", color = Color.White, fontSize = 11.sp)
        }
    }
}
