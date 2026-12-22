package com.responseapi.singbridge

import android.content.res.AssetManager
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

object ClashConverter {

    const val DIRECT = "DIRECT"
    const val REJECT = "REJECT"

    private const val UA = "clash.meta/1.18.1"
    private const val TIMEOUT_MS = 40000

    private var initialized = false
    private var ruleSetCache: String? = null
    private val sink = NativeLogSink()

    fun convert(subUrl: String, assets: AssetManager?, port: Int): String {
        val text = timed("拉取订阅", { " ${it.length}B" }) { httpGet(subUrl, TIMEOUT_MS) }
        ensureNative(assets)
        return NativeCore.convert(text, port)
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

    private fun <T> timed(name: String, detail: (T) -> String = { "" }, block: () -> T): T {
        val start = System.currentTimeMillis()
        val value = block()
        AppLog.add("阶段[$name] ${System.currentTimeMillis() - start}ms${detail(value)}")
        return value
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
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = timeoutMs
        conn.readTimeout = timeoutMs
        conn.setRequestProperty("User-Agent", UA)
        val code = conn.responseCode
        val input = if (code >= 400) conn.errorStream else conn.inputStream
        val body = input?.use { it.readBytes() } ?: ByteArray(0)
        if (code >= 400) {
            throw IllegalStateException("HTTP $code from $url")
        }
        return String(body, StandardCharsets.UTF_8)
    }
}
