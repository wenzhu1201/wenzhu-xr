package com.wenzhu.lanagent.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.sqrt

/**
 * 一直在听的那只耳朵。
 *
 * 采集 16k/单声道/PCM16，本地做能量 VAD：出声才开始录，静下来 700ms 就当你说完了，
 * 把整段（含 300ms 前置缓冲）一次性交给大脑。头显这边不做任何识别，只切句。
 */
object VoiceLoop {
    const val SAMPLE_RATE = 16000

    private const val FRAME_SAMPLES = 320                 // 20ms 一帧
    private const val FRAME_BYTES = FRAME_SAMPLES * 2
    private const val PRE_ROLL = 15                       // 300ms 前置，别把第一个字吃掉
    private const val START_FRAMES = 4                    // 连续 4 帧够响才算开口（压掉咔哒声）
    private const val END_SILENCE_FRAMES = 32             // 640ms 静音 → 说完了
    private const val MIN_MS = 400                        // 短于这个当咳嗽
    private const val MAX_MS = 12_000                     // 超过就强切，免得一句录到天荒地老
    private const val MIN_THR = 800f                      // 静音地板：比这小的动静根本不算人在说话
    private const val SPEECH_PEAK = 1.7f                  // 峰值要够高，否则当噪声扔掉

    private var record: AudioRecord? = null
    private var thread: Thread? = null

    @Volatile private var running = false

    /** 放音的时候把耳朵捂上，免得它听见自己说话。 */
    @Volatile var muted = false

    fun start(onUtterance: (ByteArray) -> Unit): Boolean {
        if (running) return true

        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        val bufSize = max(minBuf * 2, SAMPLE_RATE)         // 至少 1 秒

        var src = MediaRecorder.AudioSource.MIC
        var r: AudioRecord? = null
        // PICO 上 VOICE_RECOGNITION 会被系统按"半静音"处理（拿到全 0 采样），
        // 所以先试普通 MIC，再退回 VOICE_RECOGNITION。
        for (s in intArrayOf(MediaRecorder.AudioSource.MIC, MediaRecorder.AudioSource.VOICE_RECOGNITION)) {
            r = try {
                AudioRecord(
                    s, SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufSize
                )
            } catch (e: Exception) {
                Log.w("VoiceLoop", "开麦失败 src=$s", e)
                null
            }
            if (r != null && r.state == AudioRecord.STATE_INITIALIZED) { src = s; break }
            r?.release(); r = null
        }
        val rec = r ?: run {
            Log.e("VoiceLoop", "没有可用的录音源")
            return false
        }
        Log.i("VoiceLoop", "录音源=$src 采样率=$SAMPLE_RATE 缓冲=$bufSize")
        record = rec
        running = true
        try {
            rec.startRecording()
        } catch (e: Exception) {
            Log.e("VoiceLoop", "startRecording 失败", e)
            running = false
            rec.release()
            record = null
            return false
        }

        thread = Thread {
            val pre = ArrayDeque<ByteArray>()
            val utt = ByteArrayOutputStream(FRAME_BYTES * 400)
            var speaking = false
            var silence = 0
            var loudRun = 0
            var noise = 600f                              // 噪声底噪，房间安静就往下掉
            var frames = 0
            var energy = 0.0                              // 整段能量的平方和，用来判断"到底是人声还是碰了一下"
            var energyN = 0
            var peak = 0f
            val buf = ByteArray(FRAME_BYTES)

            while (running) {
                val n = try {
                    rec.read(buf, 0, buf.size)
                } catch (e: Exception) {
                    Log.e("VoiceLoop", "读麦出错", e)
                    break
                }
                if (n <= 0) continue
                val chunk = buf.copyOf(n)

                if (muted) {                               // 自己在说话，清空状态
                    speaking = false
                    silence = 0
                    loudRun = 0
                    utt.reset()
                    pre.clear()
                    continue
                }

                val rms = rmsOf(chunk)
                Kws.offer(chunk)                           // 顺手喂给唤醒词模型，一帧都不落
                val thr = max(noise * 2.0f, MIN_THR)
                val loud = rms > thr
                frames++
                if (frames % 100 == 0) {                   // 每 2 秒报一次电平，方便判断耳朵有没有聋
                    Log.i("VoiceLoop", "电平 rms=${rms.toInt()} 阈=${thr.toInt()} 底噪=${noise.toInt()} 录制中=$speaking")
                }

                if (!speaking) {
                    if (!loud) noise = noise * 0.98f + rms * 0.02f
                    loudRun = if (loud) loudRun + 1 else 0
                    pre.addLast(chunk)
                    if (pre.size > PRE_ROLL) pre.removeFirst()
                    if (loudRun >= START_FRAMES) {
                        speaking = true
                        silence = 0
                        utt.reset()
                        energy = 0.0
                        energyN = 0
                        peak = rms
                        for (c in pre) utt.write(c)
                        pre.clear()
                    }
                } else {
                    utt.write(chunk)
                    energy += (rms.toDouble() * rms)
                    energyN++
                    if (rms > peak) peak = rms
                    silence = if (loud) 0 else silence + 1
                    val ms = utt.size() * 1000 / (SAMPLE_RATE * 2)
                    if (silence >= END_SILENCE_FRAMES || ms >= MAX_MS) {
                        speaking = false
                        silence = 0
                        val pcm = utt.toByteArray()
                        utt.reset()
                        val avg = if (energyN > 0) sqrt(energy / energyN).toFloat() else 0f
                        val msLen = pcm.size * 1000 / (SAMPLE_RATE * 2)
                        if (msLen !in MIN_MS..MAX_MS) {
                            Log.i("VoiceLoop", "太短丢掉 ${msLen}ms（峰 ${peak.toInt()}）")
                        } else if (peak < thr * SPEECH_PEAK) {
                            Log.i("VoiceLoop", "像噪声，扔掉 ${msLen}ms（峰 ${peak.toInt()} 均 ${avg.toInt()} < ${(thr * SPEECH_PEAK).toInt()}）")
                        } else {
                            Log.i("VoiceLoop", "切出一句 ${msLen}ms（峰 ${peak.toInt()} 均 ${avg.toInt()} 阈 ${thr.toInt()}），发给大脑")
                            try {
                                onUtterance(pcm)
                            } catch (e: Exception) {
                                Log.e("VoiceLoop", "上传失败", e)
                            }
                        }
                    }
                }
            }
        }.also {
            it.name = "ear"
            it.priority = Thread.MAX_PRIORITY
            it.start()
        }
        return true
    }

    fun stop() {
        running = false
        try {
            record?.stop()
        } catch (_: Exception) {
        }
        thread?.join(400)
        try {
            record?.release()
        } catch (_: Exception) {
        }
        record = null
        thread = null
    }

    private fun rmsOf(b: ByteArray): Float {
        var sum = 0.0
        var i = 0
        val n = b.size and 0xFE
        while (i < n) {
            val s = ((b[i].toInt() and 0xFF) or (b[i + 1].toInt() shl 8)).toShort().toInt()
            sum += (s.toDouble() * s.toDouble())
            i += 2
        }
        if (n == 0) return 0f
        return sqrt(sum / (n / 2)).toFloat()
    }
}

