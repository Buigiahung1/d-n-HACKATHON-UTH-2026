package com.uth.smsguard

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.work.*
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

private val newsLock = Mutex()
private const val HOUR = 3600000L

private fun download(address: String, limit: Int): ByteArray {
    val connection = URL(address).openConnection() as HttpsURLConnection
    try {
        connection.instanceFollowRedirects = false
        connection.connectTimeout = 6000
        connection.readTimeout = 8000
        connection.setRequestProperty("Accept-Language", "vi")
        require(connection.responseCode == 200 && connection.contentLengthLong <= limit)
        return connection.inputStream.use { stream ->
            val bytes = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                require(bytes.size() + count <= limit)
                bytes.write(buffer, 0, count)
            }
            bytes.toByteArray()
        }
    } finally {
        connection.disconnect()
    }
}

internal data class NewsSnapshot(val articles: List<NewsItem>, val saved: List<NewsItem>,
    val failures: List<NewsSource>, val updated: Long)

internal class NewsStore(private val app: Context) {
    private val prefs by lazy { app.getSharedPreferences("public_news_v1", Context.MODE_PRIVATE) }

    private fun read(key: String): List<NewsItem> = runCatching {
        val data = JSONArray(prefs.getString(key, "[]"))
        (0 until data.length()).map { index ->
            val row = data.getJSONObject(index)
            val source = NewsSource.valueOf(row.getString("source"))
            NewsItem(source, row.getString("title"), row.getString("summary"), row.getString("link"),
                row.optString("image").takeIf { source.accepts(it, true) }, row.getLong("published"),
                row.getString("category"))
        }.filter { it.source.accepts(it.link) }
    }.getOrDefault(emptyList())

    private fun encode(items: List<NewsItem>) = JSONArray().apply {
        items.forEach { item ->
            put(JSONObject().put("source", item.source.name).put("title", item.title)
                .put("summary", item.summary).put("link", item.link).put("image", item.image)
                .put("published", item.published).put("category", item.category))
        }
    }.toString()

    fun snapshot(): NewsSnapshot {
        val sources = NewsSource.values()
        return NewsSnapshot(sources.flatMap { read(it.name) }
            .filter { newsCategory(it.title + " " + it.summary) != null }.distinctBy { it.link }
            .sortedByDescending { it.published }, read("saved"),
            sources.filter { prefs.getBoolean("failed_$it", false) }, prefs.getLong("updated", 0))
    }

    fun toggle(item: NewsItem): Boolean {
        val old = read("saved")
        val next = if (old.any { it.link == item.link }) old.filterNot { it.link == item.link }
            else if (old.size >= 50) return false else listOf(item) + old
        return prefs.edit().putString("saved", encode(next)).commit()
    }

    suspend fun refresh(force: Boolean): NewsSnapshot = newsLock.withLock {
        val now = System.currentTimeMillis()
        if (!force && now - prefs.getLong("checked", 0) in 0 until HOUR) return@withLock snapshot()
        val results = coroutineScope {
            NewsSource.values().map { source ->
                async(Dispatchers.IO) {
                    val articles = try {
                        parseNews(source, download(source.feed, 1500000).toString(Charsets.UTF_8))
                    } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
                    source to articles
                }
            }.awaitAll()
        }
        val change = prefs.edit()
        for ((source, articles) in results) {
            change.putBoolean("failed_$source", articles == null)
            if (articles != null) {
                val combined = (articles + read(source.name)).distinctBy { it.link }
                    .sortedByDescending { it.published }.take(6)
                change.putString(source.name, encode(combined)).putLong("updated", now)
            }
        }
        if (results.all { it.second != null }) change.putLong("checked", now)
        else change.remove("checked")
        change.apply()
        snapshot()
    }

    fun thumbnail(item: NewsItem): Bitmap? {
        val url = item.image?.takeIf { item.source.accepts(it, true) } ?: return null
        val folder = File(app.cacheDir, "news_thumbs").apply { mkdirs() }
        val hash = MessageDigest.getInstance("SHA-256").digest(url.toByteArray())
            .joinToString("") { "%02x".format(it) }
        val file = File(folder, hash)
        if (file.isFile) BitmapFactory.decodeFile(file.path)?.let { return it }
        val bytes = download(url, 2000000)
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        if (options.outWidth !in 1..8192 || options.outHeight !in 1..8192) return null
        options.inJustDecodeBounds = false
        while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize.coerceAtLeast(1) > 520) {
            options.inSampleSize = options.inSampleSize.coerceAtLeast(1) * 2
        }
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 80, it) }
        folder.listFiles()?.sortedByDescending { it.lastModified() }?.drop(80)?.forEach { it.delete() }
        return bitmap
    }
}

class PublicNewsWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        NewsStore(applicationContext).refresh(false)
        Result.success()
    }

    companion object {
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<PublicNewsWorker>(3, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED)
                    .setRequiresBatteryNotLow(true).build())
                .setInitialDelay(3, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "public_news_v1", ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
