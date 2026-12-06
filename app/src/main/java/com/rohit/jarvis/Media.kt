package com.rohit.jarvis

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/** Image + video generation through Pollinations (GPT Image, Flux, Seedance, Veo …) with your one key. */
object Media {
    class Out(val file: File?, val model: String, val error: String)

    private const val BASE = "https://gen.pollinations.ai"
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(300, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    // ---------------------------------------------------------------- model discovery

    private fun listModels(): List<String> {
        val ids = ArrayList<String>()
        try {
            client.newCall(Request.Builder().url("$BASE/image/models").build()).execute().use { r ->
                if (!r.isSuccessful) return emptyList()
                val t = (r.body?.string() ?: "").trim()
                val arr = if (t.startsWith("[")) JSONArray(t) else (JSONObject(t).optJSONArray("data") ?: JSONArray())
                for (i in 0 until arr.length()) {
                    val v = arr.get(i)
                    if (v is String) ids += v
                    else if (v is JSONObject) {
                        val id = v.optString("id").ifEmpty { v.optString("name") }
                        if (id.isNotEmpty()) ids += id
                    }
                }
            }
        } catch (_: Exception) {}
        return ids
    }

    private val videoKeys = listOf("seedance", "wan", "veo", "grok-video", "video")

    private fun isVideo(id: String) = videoKeys.any { id.contains(it, ignoreCase = true) }

    /** ChatGPT-style first (GPT Image), then Flux, then the server default. */
    private fun imageModels(ids: List<String>): List<String?> {
        val img = ids.filter { !isVideo(it) }
        val gpt = img.filter { it.contains("gptimage", true) || it.contains("gpt-image", true) }.sortedBy { it.length }
        val flux = img.filter { it.contains("flux", true) }.sortedBy { it.length }
        return (gpt + flux + listOf("gptimage", "flux")).distinct() + listOf<String?>(null)
    }

    private fun videoModels(ids: List<String>): List<String> {
        val vids = ids.filter { isVideo(it) }
            .sortedWith(compareBy({ id -> videoKeys.indexOfFirst { id.contains(it, true) }.let { if (it < 0) 99 else it } }, { it.contains("pro", true) }, { it.length }))
        return (vids + listOf("seedance", "veo")).distinct()
    }

    // --------------------------------------------------------------------- generation

    fun image(ctx: Context, prompt: String, key: String): Out {
        val p = Uri.encode(prompt.take(800))
        var err = "no response"
        for (m in imageModels(listModels())) {
            val url = "$BASE/image/$p?width=1024&height=1024&nologo=true&seed=${Random.nextInt(1, 999_999)}" +
                (m?.let { "&model=" + Uri.encode(it) } ?: "")
            try {
                client.newCall(request(url, key)).execute().use { r ->
                    val ct = r.header("Content-Type") ?: ""
                    if (r.isSuccessful && ct.startsWith("image")) {
                        val f = File(ctx.cacheDir, "gen_${System.currentTimeMillis()}.jpg")
                        r.body!!.byteStream().use { i -> f.outputStream().use { o -> i.copyTo(o) } }
                        return Out(f, m ?: "default", "")
                    }
                    err = "HTTP ${r.code} " + (r.body?.string()?.take(140) ?: "")
                }
            } catch (e: Exception) { err = e.message ?: "network error" }
        }
        return Out(null, "", err)
    }

    fun video(ctx: Context, prompt: String, key: String): Out {
        if (key.isBlank()) return Out(null, "", "Video sathi AI key (Settings) lagto.")
        val p = Uri.encode(prompt.take(800))
        var err = "no response"
        for (m in videoModels(listModels())) {
            for (path in listOf("image", "video")) {
                val url = "$BASE/$path/$p?model=${Uri.encode(m)}&duration=5&aspectRatio=16:9&seed=${Random.nextInt(1, 999_999)}"
                try {
                    client.newCall(request(url, key)).execute().use { r ->
                        val ct = r.header("Content-Type") ?: ""
                        if (r.isSuccessful && ct.startsWith("video")) {
                            val f = File(ctx.cacheDir, "gen_${System.currentTimeMillis()}.mp4")
                            r.body!!.byteStream().use { i -> f.outputStream().use { o -> i.copyTo(o) } }
                            return Out(f, m, "")
                        }
                        val body = r.body?.string() ?: ""
                        // some servers answer with JSON that holds a link to the finished video
                        val link = try { JSONObject(body).optString("url") } catch (_: Exception) { "" }
                        if (r.isSuccessful && link.startsWith("http")) {
                            client.newCall(request(link, key)).execute().use { r2 ->
                                if (r2.isSuccessful) {
                                    val f = File(ctx.cacheDir, "gen_${System.currentTimeMillis()}.mp4")
                                    r2.body!!.byteStream().use { i -> f.outputStream().use { o -> i.copyTo(o) } }
                                    return Out(f, m, "")
                                }
                            }
                        }
                        err = "HTTP ${r.code} " + body.take(140)
                    }
                } catch (e: Exception) { err = e.message ?: "network error" }
            }
        }
        return Out(null, "", err)
    }


    /** Edit your own photo with an instruction ("change the background to a beach"). */
    fun edit(ctx: Context, src: File, prompt: String, key: String): Out {
        if (key.isBlank()) return Out(null, "", "Photo edit sathi AI key (Settings) lagto.")
        val jpg = Vision.jpeg(src, 1536) ?: return Out(null, "", "Photo vachta aala nahi.")
        val tmp = File(ctx.cacheDir, "edit_src_${System.currentTimeMillis()}.jpg").apply { writeBytes(jpg) }
        val ids = listModels()
        val models = (ids.filter { !isVideo(it) && (it.contains("kontext", true) || it.contains("gptimage", true) || it.contains("gpt-image", true)) }
            .sortedBy { it.length } + listOf("gptimage", "kontext")).distinct()
        var err = "no response"
        for (m in models) {
            try {
                val body = MultipartBody.Builder().setType(MultipartBody.FORM)
                    .addFormDataPart("model", m)
                    .addFormDataPart("prompt", prompt.take(800))
                    .addFormDataPart("image", "photo.jpg", tmp.asRequestBody("image/jpeg".toMediaType()))
                    .build()
                val req = Request.Builder().url("$BASE/v1/images/edits").header("Authorization", "Bearer $key").post(body).build()
                client.newCall(req).execute().use { r ->
                    val txt = r.body?.string() ?: ""
                    if (r.isSuccessful) {
                        val d0 = JSONObject(txt).optJSONArray("data")?.optJSONObject(0)
                        val b64 = d0?.optString("b64_json").orEmpty()
                        val url = d0?.optString("url").orEmpty()
                        val f = File(ctx.cacheDir, "gen_${System.currentTimeMillis()}.jpg")
                        if (b64.isNotEmpty()) { f.writeBytes(Base64.decode(b64, Base64.DEFAULT)); return Out(f, m, "") }
                        if (url.startsWith("http")) {
                            client.newCall(request(url, key)).execute().use { r2 ->
                                if (r2.isSuccessful) {
                                    r2.body!!.byteStream().use { i -> f.outputStream().use { o -> i.copyTo(o) } }
                                    return Out(f, m, "")
                                }
                            }
                        }
                        err = "Empty edit result"
                    } else err = "HTTP ${r.code} " + txt.take(140)
                }
            } catch (e: Exception) { err = e.message ?: "network error" }
        }
        return Out(null, "", err)
    }

    private fun request(url: String, key: String): Request =
        Request.Builder().url(url).apply { if (key.isNotBlank()) header("Authorization", "Bearer $key") }.build()

    // ------------------------------------------------------------------------ saving

    fun saveToGallery(ctx: Context, file: File, video: Boolean): Boolean {
        val name = "JARVIS_${System.currentTimeMillis()}." + if (video) "mp4" else "jpg"
        return try {
            if (Build.VERSION.SDK_INT >= 29) {
                val cv = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                    put(MediaStore.MediaColumns.MIME_TYPE, if (video) "video/mp4" else "image/jpeg")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, if (video) "Movies/JARVIS" else "Pictures/JARVIS")
                }
                val coll = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                val uri = ctx.contentResolver.insert(coll, cv) ?: return false
                ctx.contentResolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
                true
            } else {
                val dir = ctx.getExternalFilesDir(if (video) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES)
                file.copyTo(File(dir, name), overwrite = true)
                true
            }
        } catch (_: Exception) { false }
    }
}
