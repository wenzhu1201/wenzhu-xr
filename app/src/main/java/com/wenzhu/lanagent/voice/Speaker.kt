package com.wenzhu.lanagent.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import java.io.File
import java.util.ArrayDeque
import java.util.Locale

/**
 * 放音：大脑回来的 mp3/wav 直接播；一段没拿到就直接用系统 TTS 念文字。
 *
 * 大脑会连着发两段：先说一句「嗯，我看看。」顶住，再把真正的回答送过来。
 * 所以这里得排队播，不能后一段一进来就把前一段掐了。
 */
object Speaker {
    private var player: MediaPlayer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var appCtx: Context? = null

    private val queue = ArrayDeque<Pair<ByteArray, String>>()
    private var seq = 0

    @Volatile private var speaking = false      // 这一批（嘴里这一串）还在说

    var onStart: (() -> Unit)? = null
    var onDone: (() -> Unit)? = null

    fun init(ctx: Context) {
        appCtx = ctx.applicationContext
        if (tts != null) return
        tts = TextToSpeech(ctx.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.SIMPLIFIED_CHINESE
                ttsReady = true
            }
        }
    }

    /** 来一段就播；正在说别的就先排着（最多排 4 段，再多就丢掉，别越积越久）。 */
    fun play(ctx: Context, data: ByteArray, mime: String) {
        if (data.isEmpty()) return
        appCtx = ctx.applicationContext
        if (speaking) {
            if (queue.size < 4) queue.addLast(data to mime)
            return
        }
        startOne(data, mime)
    }

    private fun startOne(data: ByteArray, mime: String) {
        val ctx = appCtx ?: return
        speaking = true
        onStart?.invoke()

        val ext = if (mime.contains("wav", true)) "wav" else "mp3"
        val f = File(ctx.cacheDir, "reply_${seq++ % 8}.$ext")
        try {
            f.writeBytes(data)
        } catch (e: Exception) {
            finishBatch()
            return
        }
        try {
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            mp.setDataSource(f.absolutePath)
            mp.setOnCompletionListener { done ->
                done.release()
                if (player === done) player = null
                next()
            }
            mp.prepare()
            mp.start()
            player = mp
        } catch (e: Exception) {
            finishBatch()
        }
    }

    private fun next() {
        val nx = queue.pollFirst()
        if (nx != null) startOne(nx.first, nx.second) else finishBatch()
    }

    private fun finishBatch() {
        speaking = false
        onDone?.invoke()
    }

    fun speak(ctx: Context, text: String) {
        init(ctx)
        val t = tts
        if (t == null || !ttsReady) return
        onStart?.invoke()
        t.setOnUtteranceProgressListener(null)
        t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "u")
    }

    /** 全部停下（说新的之前、或者用户打断）。 */
    fun stop() {
        val was = speaking
        queue.clear()
        try {
            player?.stop()
            player?.release()
        } catch (_: Exception) {
        }
        player = null
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        if (was) finishBatch()
    }

    fun setVolumeHint(ctx: Context) {
        // 头显的音量不用动，用户自己会调；这里只保证走媒体通道
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        if (am.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) {
            am.setStreamVolume(AudioManager.STREAM_MUSIC, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC) / 3, 0)
        }
    }
}
