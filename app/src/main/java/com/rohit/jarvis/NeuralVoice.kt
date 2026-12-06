package com.rohit.jarvis

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Natural "ChatGPT-like" voices from Pollinations (online, uses your key's credit). Falls back to the phone voice. */
object NeuralVoice {
    val voices = listOf("nova", "alloy", "shimmer", "echo", "fable", "onyx", "coral", "sage")

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS).readTimeout(25, TimeUnit.SECONDS).build()

    /** Blocking. Returns an mp3 file or null if anything fails. */
    fun fetch(ctx: Context, text: String, voice: String, key: String): File? {
        return try {
            val url = "https://gen.pollinations.ai/audio/" + Uri.encode(text.take(450)) + "?voice=" + Uri.encode(voice)
            client.newCall(Request.Builder().url(url).header("Authorization", "Bearer $key").build()).execute().use { r ->
                val ct = r.header("Content-Type") ?: ""
                if (!r.isSuccessful || !ct.startsWith("audio")) return null
                val f = File(ctx.cacheDir, "nv_${System.nanoTime()}.mp3")
                r.body!!.byteStream().use { i -> f.outputStream().use { o -> i.copyTo(o) } }
                f
            }
        } catch (_: Exception) { null }
    }

    /** Blocking playback. [tick] is called ~8x/second while talking (cartoon lip-sync). */
    fun play(file: File, tick: () -> Unit, cancelled: () -> Boolean) {
        val mp = MediaPlayer()
        try {
            mp.setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            mp.setDataSource(file.path)
            mp.prepare()
            val done = CountDownLatch(1)
            mp.setOnCompletionListener { done.countDown() }
            mp.setOnErrorListener { _, _, _ -> done.countDown(); true }
            mp.start()
            while (!done.await(120, TimeUnit.MILLISECONDS)) {
                if (cancelled()) break
                tick()
            }
        } catch (_: Exception) {
        } finally {
            try { mp.release() } catch (_: Exception) {}
            file.delete()
        }
    }
}
