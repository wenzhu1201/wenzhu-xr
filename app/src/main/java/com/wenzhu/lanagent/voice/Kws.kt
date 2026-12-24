package com.wenzhu.lanagent.voice

import android.content.Context
import android.util.Log
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.KeywordSpotter
import com.k2fsa.sherpa.onnx.KeywordSpotterConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * 头显自己认「文竹文竹」。
 *
 * 以前是「先听写成文字再比字」，得等服务器一圈回来（一秒多），还怕听错字。
 * 现在这颗 4.8MB 的小模型直接跑在头显里，麦克风的音频一边进一边判，
 * 认到就把球点亮，再照常把这句话交给大脑去理解——两件事互不耽误。
 */
object Kws {
    private const val TAG = "Kws"
    private const val THROTTLE_MS = 1500L          // 刚认到就别连着认，免得一句话里连响几次
    private val queue = ArrayBlockingQueue<ByteArray>(80)   // 约 1.6 秒的余量，满了就丢最旧的
    private var spotter: KeywordSpotter? = null
    private var thread: Thread? = null

    @Volatile private var running = false
    @Volatile private var lastHit = 0L

    /** 自己在放音或者已经醒着的时候，先别认词。 */
    @Volatile var paused = false

    @Volatile var onHit: (() -> Unit)? = null

    fun start(ctx: Context): Boolean {
        if (running) return true
        val sp = try {
            KeywordSpotter(
                assetManager = ctx.assets,
                config = KeywordSpotterConfig(
                    featConfig = FeatureConfig(sampleRate = 16000, featureDim = 80),
                    modelConfig = OnlineModelConfig(
                        transducer = OnlineTransducerModelConfig(
                            encoder = "kws/encoder.onnx",
                            decoder = "kws/decoder.onnx",
                            joiner = "kws/joiner.onnx",
                        ),
                        tokens = "kws/tokens.txt",
                        numThreads = 1,
                        provider = "cpu",
                        modelType = "zipformer2",
                    ),
                    keywordsFile = "kws/keywords.txt",
                    keywordsScore = 1.0f,
                    keywordsThreshold = 0.25f,
                    numTrailingBlanks = 2,
                ),
            )
        } catch (e: Throwable) {
            Log.e(TAG, "唤醒词模型没起来：${e.message}")
            return false
        }
        spotter = sp
        running = true
        thread = Thread {
            val stream = sp.createStream()
            val samples = FloatArray(320)
            while (running) {
                val pcm = queue.poll(200, TimeUnit.MILLISECONDS) ?: continue
                if (paused) continue
                try {
                    val n = pcm.size / 2
                    if (samples.size != n) continue
                    var i = 0
                    while (i < n) {
                        val s = ((pcm[i * 2].toInt() and 0xFF) or (pcm[i * 2 + 1].toInt() shl 8)).toShort()
                        samples[i] = s / 32768.0f
                        i++
                    }
                    stream.acceptWaveform(samples, 16000)
                    while (sp.isReady(stream)) {
                        sp.decode(stream)
                        val r = sp.getResult(stream)
                        if (r.keyword.isNotEmpty()) {
                            val now = System.currentTimeMillis()
                            sp.reset(stream)
                            if (now - lastHit > THROTTLE_MS) {
                                lastHit = now
                                Log.i(TAG, "认到「${r.keyword}」")
                                onHit?.invoke()
                            }
                        }
                    }
                } catch (e: Throwable) {
                    Log.e(TAG, "认词出错：${e.message}")
                }
            }
        }.also {
            it.name = "kws"
            it.priority = Thread.NORM_PRIORITY
            it.start()
        }
        Log.i(TAG, "唤醒词模型已加载，等「文竹文竹」")
        return true
    }

    /** 麦克风每 20ms 一帧，直接丢进来，不阻塞录音线程。 */
    fun offer(pcm: ByteArray) {
        if (!running || paused) return
        if (!queue.offer(pcm)) {
            queue.poll()
            queue.offer(pcm)
        }
    }

    fun stop() {
        running = false
        thread?.join(300)
        thread = null
        try {
            spotter?.release()
        } catch (_: Throwable) {
        }
        spotter = null
        queue.clear()
    }
}
