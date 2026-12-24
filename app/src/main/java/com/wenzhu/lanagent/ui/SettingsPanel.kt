package com.wenzhu.lanagent.ui

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Text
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
 * 头显里的设置面板：只有两件能换的事——大模型、语音识别（耳朵）。
 * 念白只显示状态（音源固定在你电脑上那段干音，头显不参与选）。
 * 列表全是问大脑要的，所以别人装的是他自己的模型也照常出现。
 */
@Composable
fun SettingsPanel(ip: String, port: Int, onClose: () -> Unit) {
    var loading by remember { mutableStateOf(true) }
    var note by remember { mutableStateOf("") }
    var llmCur by remember { mutableStateOf("—") }
    var llmCurHost by remember { mutableStateOf("") }
    var models by remember { mutableStateOf(listOf<Settings.Model>()) }
    var earCur by remember { mutableStateOf("—") }
    var ears by remember { mutableStateOf(listOf<Settings.Ear>()) }
    var voice by remember { mutableStateOf("—") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun reload() {
        scope.launch {
            loading = true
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
            .width(360.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(PANEL_BG)
            .padding(18.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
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

        Spacer(Modifier.width(1.dp).padding(top = 6.dp))
        Text(
            "念白：$voice（固定，不用在这选）",
            color = TXT_SUB, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)
        )
        Text(
            "电脑：$ip:$port" + if (loading) "（正在读…）" else "",
            color = TXT_SUB, fontSize = 11.sp, modifier = Modifier.padding(bottom = 10.dp, top = 2.dp)
        )

        Text("大模型 · 现在 $llmCur${if (llmCurHost.isNotEmpty()) "（$llmCurHost）" else ""}",
            color = TXT_SUB, fontSize = 13.sp, modifier = Modifier.padding(bottom = 6.dp))

        if (loading) Text("正在问大脑…", color = TXT_SUB, fontSize = 13.sp)

        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 180.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            models.forEach { m ->
                val on = m.name == llmCur
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (on) ROW_ON else ROW_BG)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            if (busy || on) return@clickable
                            busy = true
                            scope.launch {
                                val r = withContext(Dispatchers.IO) {
                                    Settings.applyLlm(ip, port, m.baseUrl, m.name)
                                }
                                busy = false
                                note = if (r.optBoolean("ok")) "已切到 ${m.name}，下次说话就用它"
                                else "没切成：${r.optString("error")}"
                                if (r.optBoolean("ok")) {
                                    llmCur = m.name
                                    llmCurHost = m.host
                                }
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        "${m.name}　·　${m.host}",
                        color = TXT_MAIN, fontSize = 14.sp,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }

        Text(
            "语音识别（耳朵）· 现在 $earCur",
            color = TXT_SUB, fontSize = 13.sp,
            modifier = Modifier.padding(top = 14.dp, bottom = 6.dp)
        )

        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 180.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ears.forEach { e ->
                val on = e.label == earCur
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (on) ROW_ON else ROW_BG)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            if (busy || on) return@clickable
                            busy = true
                            scope.launch {
                                val r = withContext(Dispatchers.IO) {
                                    Settings.applyEar(ip, port, e.backend, e.model, e.baseUrl)
                                }
                                busy = false
                                note = if (r.optBoolean("ok")) "耳朵换成 ${e.label}"
                                else "没换成：${r.optString("error")}"
                                if (r.optBoolean("ok")) earCur = e.label
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        e.label.ifEmpty { "${e.backend} ${e.model}" },
                        color = TXT_MAIN, fontSize = 13.sp,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }

        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                note.ifEmpty { "只做切换；扫模型、填 Key、指定路径在电脑端「文竹 PC」里" },
                color = TXT_SUB, fontSize = 12.sp, modifier = Modifier.weight(1f)
            )
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(ROW_BG)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { reload() }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) { Text("刷新", color = TXT_MAIN, fontSize = 13.sp) }
        }
    }
}
