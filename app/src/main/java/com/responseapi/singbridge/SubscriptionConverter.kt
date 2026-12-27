package com.responseapi.singbridge

import android.content.res.AssetManager
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

object SubscriptionConverter {

    private const val UA = "clash.meta/1.18.1"
    private const val TIMEOUT_MS = 40000
    private const val MAX_REDIRECTS = 5

    private var initialized = false
    private var ruleSetCache: String? = null
    private val sink = NativeLogSink()

    fun convert(urls: List<String>, assets: AssetManager?, port: Int): String {
        if (urls.isEmpty()) {
            throw IllegalStateException("no subscription url configured")
        }
        val texts = ArrayList<String>(urls.size)
        for ((index, url) in urls.withIndex()) {
            val started = System.currentTimeMillis()
            val text = try {
                httpGet(url, TIMEOUT_MS)
            } catch (t: Throwable) {
                AppLog.add("订阅 ${index + 1} 拉取失败: ${errorMessage(t)}")
                throw t
            }
            AppLog.add(
                "阶段[拉取订阅 ${index + 1}] ${System.currentTimeMillis() - started}ms ${text.length}B"
            )
            texts.add(text)
        }
        ensureNative(assets)
        return if (texts.size == 1) {
            NativeCore.convert(texts[0], port)
        } else {
            NativeCore.convertMany(JSONArray(texts).toString(), port)
        }
    }

    @Synchronized
    fun ruleSet(assets: AssetManager?): String {
        ensureNative(assets)
        ruleSetCache?.let { return it }
        val value = NativeCore.ruleSet()
        ruleSetCache = value
        return value
    }

    @Synchronized
    private fun ensureNative(assets: AssetManager?) {
        if (initialized) {
            return
        }
        NativeCore.init(loadChinaCidrs(assets).joinToString("\n"), sink)
        initialized = true
    }

    private fun loadChinaCidrs(assets: AssetManager?): List<String> {
        if (assets == null) {
            return emptyList()
        }
        return try {
            assets.open("cn_cidrs.txt").bufferedReader().use { reader ->
                reader.readLines().map { it.trim() }.filter { it.isNotEmpty() }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun httpGet(url: String, timeoutMs: Int): String {
        var current = try {
            URL(url)
        } catch (_: Exception) {
            throw IllegalStateException("invalid subscription url")
        }
        var redirects = 0
        while (redirects <= MAX_REDIRECTS) {
            if (current.protocol != "http" && current.protocol != "https") {
                throw IllegalStateException("unsupported scheme: ${current.protocol}")
            }
            val conn = current.openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = false
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.useCaches = false
            conn.setRequestProperty("User-Agent", UA)
            conn.setRequestProperty("Cache-Control", "no-cache")
            conn.setRequestProperty("Pragma", "no-cache")
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")
                        ?: throw IllegalStateException("HTTP $code without Location")
                    current = URL(current, location)
                    redirects += 1
                    continue
                }
                val input = if (code >= 400) conn.errorStream else conn.inputStream
                val body = input?.use { it.readBytes() } ?: ByteArray(0)
                if (code >= 400) {
                    throw IllegalStateException("HTTP $code")
                }
                return String(body, StandardCharsets.UTF_8)
            } finally {
                conn.disconnect()
            }
        }
        throw IllegalStateException("too many redirects")
    }

    private fun errorMessage(t: Throwable): String = t.message ?: t.javaClass.simpleName
}
