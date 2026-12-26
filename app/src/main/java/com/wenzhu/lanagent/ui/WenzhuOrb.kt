package com.wenzhu.lanagent.ui

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.content.SpatialView
import com.wenzhu.lanagent.core.Mood
import com.wenzhu.lanagent.core.OrbPlace
import com.wenzhu.lanagent.core.Panel
import kotlinx.coroutines.delay
import kotlin.math.sin

private const val TAG = "Wenzhu"

/**
 * 整个 App 就这一个东西：一颗真 3D 的球，没有面板、没有按钮、没有输入框。
 *
 * 平时它不出现。你叫一声「文竹文竹」，大脑把唤醒消息发过来，它才亮起来；
 * 你不说话超过两分钟，它自己暗下去，等下一次叫你。
 * 球的颜色就是它的状态：青=在听，紫=在想，白=在说，暗红=没连上大脑。
 */
@Composable
fun WenzhuOrb() {
    var hello by remember { mutableStateOf(true) }            // 刚打开先亮 12 秒，让你找到它在哪
    var tick by remember { mutableIntStateOf(0) }

    // 刚进来时亮一下就收，方便找到球在空间里的位置
    LaunchedEffect(Unit) {
        delay(12_000)
        hello = false
    }

    // 30fps 的心跳，只为了让球呼吸、转圈
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameMillis { f ->
                if (f - last >= 32) {
                    last = f
                    tick++
                }
            }
        }
    }

    val online = Mood.online
    val awake = Mood.awake
    val mood = Mood.mood

    val t = tick * 0.032f
    val breath = 0.5f + 0.5f * sin(t * 1.7f)

    // 亮（大球）：刚打开的前 12 秒、被叫醒、或者大脑断线。
    // 其余时间不再缩到看不见——退成一颗小一号的球一直待在原地，
    // 不然「平时只留一颗球、捏它出面板」就没地方捏了（用户会以为球丢了）。
    val big = if (online) (awake || hello) else true
    val size = if (big) 1f else 0.42f
    val dim = if (big) 1f else 0.55f

    // 颜色：每种情绪一套，呼吸时明暗跟着走
    val accent = when {
        !online -> floatArrayOf(0.55f, 0.06f, 0.06f)          // 连不上大脑：暗红
        mood == "think" -> floatArrayOf(0.55f, 0.38f, 1.00f)  // 在想：紫
        mood == "speak" -> floatArrayOf(0.72f, 0.88f, 1.00f)  // 在说：亮白蓝
        else -> floatArrayOf(0.18f, 0.74f, 1.00f)             // 在听：青
    }
    val glow = (if (!online) 0.35f + 0.15f * breath else 0.45f + 0.55f * breath) * dim

    SpatialView(
        modifier = Modifier.fillMaxSize(),
        initial = { content, _ ->
            // 主体：一颗玻璃球。底色深、粗糙度低，靠房间环境光给高光——这样才像球，不像圆片
            val core = ModelEntity(
                mesh = MeshResource.createSphere(0.050f),
                material = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
                    setBaseColor(Color4(0.04f, 0.26f, 0.55f, 1f))
                    setMetallic(0.35f)
                    setRoughness(0.12f)
                    setEmissiveColor(Color4(0.06f, 0.30f, 0.62f, 1f))
                }
            )
            core.setName("core")
            content.addEntity(core)

            // 外层光晕：叠加发光（ADD），专门对付"球前面压着一个亮窗口就看不见"——
            // 它自己会发光，背景再亮也压不住它
            val halo = ModelEntity(
                mesh = MeshResource.createSphere(0.062f),
                material = PhysicallyBasedMaterial.create(BlendingMode.ADD).apply {
                    setBaseColor(Color4(0f, 0f, 0f, 1f))
                    setEmissiveColor(Color4(0.10f, 0.34f, 0.50f, 1f))
                    setMetallic(0f)
                    setRoughness(1f)
                }
            )
            halo.setName("halo")
            content.addEntity(halo)

            // 两道光环，互相斜着交叉。环是不透明的，转到球后面会被球挡住——
            // 这个遮挡就是"立体"最硬的证据，晃脑袋时也能看出前后关系。
            val ring1 = ModelEntity(
                mesh = MeshResource.createTorus(0.070f, 0.0665f),
                material = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
                    setBaseColor(Color4(0.03f, 0.20f, 0.42f, 1f))
                    setEmissiveColor(Color4(0.20f, 0.70f, 1f, 1f))
                    setMetallic(0f)
                    setRoughness(0.45f)
                }
            )
            ring1.setName("ring1")
            content.addEntity(ring1)

            val ring2 = ModelEntity(
                mesh = MeshResource.createTorus(0.077f, 0.0735f),
                material = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
                    setBaseColor(Color4(0.03f, 0.16f, 0.36f, 1f))
                    setEmissiveColor(Color4(0.16f, 0.55f, 0.95f, 1f))
                    setMetallic(0f)
                    setRoughness(0.5f)
                }
            )
            ring2.setName("ring2")
            content.addEntity(ring2)

            Log.i(TAG, "球建好了")
        },
        update = { content, _ ->
            fun mat(name: String): PhysicallyBasedMaterial? =
                content.entities.firstOrNull { it.getName() == name }
                    ?.components?.get(com.pico.spatial.core.ecs.ModelComponent::class.java)
                    ?.materials?.firstOrNull() as? PhysicallyBasedMaterial

            fun xf(name: String): TransformComponent? =
                content.entities.firstOrNull { it.getName() == name }
                    ?.components?.get(TransformComponent::class.java)

            // 面板打开时，球站到面板外侧（面板在左就往右站，在右就往左站），
            // 高度跟着面板走 —— 这样面板和球能同时看见，谁也不压谁。
            // 换算：窗口 800px 见方 ≈ 0.8m，所以 1px ≈ 0.0005m
            val open = Panel.open
            val panelCx = Panel.dx * 0.0005f
            val panelCy = -Panel.dy * 0.0005f
            val halfW = 0.152f                      // 面板宽 300dp 的一半
            val gap = 0.030f                        // 球就贴在面板边上，别隔太远
            val xRight = panelCx + halfW + gap
            val xLeft = panelCx - halfW - gap
            val z = if (open) -0.04f else OrbPlace.near
            val ox = if (open) (if (xRight + 0.036f <= 0.40f) xRight else xLeft) else 0f
            val oy = if (open) panelCy else 0f
            val sz = if (open) size * 0.62f else size

            xf("halo")?.apply {
                setPosition(Vector3(ox, oy, z))
                setScaleVector(Vector3(sz * (1f + 0.06f * breath)))
            }
            // 光晕是叠加发光：背景是亮的电脑窗口也压不住它，球永远能看见
            mat("halo")?.setEmissiveColor(
                Color4(accent[0] * (0.18f + 0.22f * glow),
                       accent[1] * (0.18f + 0.22f * glow),
                       accent[2] * (0.18f + 0.22f * glow), 1f)
            )

            xf("core")?.apply {
                setPosition(Vector3(ox, oy, z))
                setScaleVector(Vector3(sz * (0.97f + 0.03f * breath)))
                setEulerAngles(EulerAngles(0f, t * 10f, 0f))
            }
            // 自发光适度抬高：球面还要有明暗过渡才像球，但亮窗口前面也得看得见
            mat("core")?.setEmissiveColor(
                Color4(accent[0] * glow * 0.75f, accent[1] * glow * 0.75f, accent[2] * glow * 0.75f, 1f)
            )

            xf("ring1")?.apply {
                setPosition(Vector3(ox, oy, z))
                setScaleVector(Vector3(sz))
                setEulerAngles(EulerAngles(t * 22f, t * 31f, t * 8f))
            }
            mat("ring1")?.setEmissiveColor(
                Color4(accent[0] * 0.55f, accent[1] * 0.55f, accent[2] * 0.55f, 1f)
            )

            xf("ring2")?.apply {
                setPosition(Vector3(ox, oy, z))
                setScaleVector(Vector3(sz))
                setEulerAngles(EulerAngles(-t * 14f, -t * 27f, t * 33f))
            }
            mat("ring2")?.setEmissiveColor(
                Color4(accent[0] * 0.32f, accent[1] * 0.32f, accent[2] * 0.32f, 1f)
            )
        }
    )
}
