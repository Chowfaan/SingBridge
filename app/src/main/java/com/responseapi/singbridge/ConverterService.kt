package com.responseapi.singbridge

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.Process
import java.util.concurrent.locks.ReentrantLock
import kotlin.jvm.Volatile

class ConverterService : Service() {

    private var server: HttpServer? = null
    private val convertLock = ReentrantLock()

    override fun onCreate() {
        super.onCreate()
        AppLog.init(this)
        AppLog.add("服务创建 pid=${Process.myPid()}")
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel("converter", getString(R.string.app_name), NotificationManager.IMPORTANCE_LOW)
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_START
        if (intent?.action == ACTION_START) {
            AppLog.clear()
        }
        AppLog.add("收到指令 action=$action")
        if (action == ACTION_STOP) {
            stopServer()
            stopSelf()
            return START_NOT_STICKY
        }
        startAsForeground()
        startServer()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        AppLog.add("服务销毁")
        stopServer()
        super.onDestroy()
    }

    private fun startAsForeground() {
        try {
            val notification = buildNotification(BASE_PORT)
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(1, notification)
            }
            AppLog.add("前台服务已启动")
        } catch (e: Throwable) {
            AppLog.add("前台服务启动失败: $e")
            throw e
        }
    }

    private fun buildNotification(port: Int): Notification {
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, "converter")
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.app_name))
            .setContentText("http://127.0.0.1:$port/sub")
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        AppLog.add("任务被移除，服务保持运行")
        super.onTaskRemoved(rootIntent)
    }

    private fun startServer() {
        val existing = server
        if (existing != null && existing.isRunning) {
            AppLog.add("服务已在运行，跳过")
            return
        }
        lastError = null
        for (port in BASE_PORT until BASE_PORT + 10) {
            val candidate = HttpServer(port) { path, query -> handle(path, query) }
            try {
                candidate.start()
                server = candidate
                activePort = port
                AppLog.add("监听成功 http://127.0.0.1:$port/sub")
                preheat()
                val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
                nm.notify(1, buildNotification(port))
                return
            } catch (e: Throwable) {
                lastError = "端口 $port 被占用"
                AppLog.add("端口 $port 绑定失败: $e")
            }
        }
        lastError = "端口 $BASE_PORT-9624 全部占用"
        AppLog.add("端口 $BASE_PORT-9624 全部占用，服务退出")
        stopSelf()
    }

    private fun preheat() {
        Thread {
            try {
                val urls = SubscriptionStore.selectedUrls(this)
                if (urls.isEmpty()) {
                    AppLog.add("预热转换: 未配置订阅链接")
                } else {
                    AppLog.add("预热转换: 开始拉取订阅（${urls.size} 个）")
                    convertFresh(urls)
                    AppLog.add("预热转换完成")
                }
            } catch (t: Throwable) {
                AppLog.add("预热转换异常: $t")
            }
        }.start()
    }

    private fun convertFresh(urls: List<String>): String {
        if (!convertLock.tryLock()) {
            AppLog.add("已有转换在进行，本次跳过")
            throw IllegalStateException("转换进行中，请稍候重试")
        }
        try {
            return SubscriptionConverter.convert(urls, assets, activePort.coerceAtLeast(BASE_PORT))
        } finally {
            convertLock.unlock()
        }
    }

    private fun stopServer() {
        if (server != null) {
            AppLog.add("服务停止")
        }
        server?.stop()
        server = null
        activePort = 0
    }

    private fun handle(path: String, query: Map<String, String>): HttpServer.Response {
        if (path == "/cn.json") {
            return try {
                val json = SubscriptionConverter.ruleSet(assets)
                HttpServer.Response(200, "application/json; charset=utf-8", json.toByteArray(Charsets.UTF_8))
            } catch (t: Throwable) {
                AppLog.add("规则集生成失败: $t")
                HttpServer.Response.text(500, "ruleset failed: $t")
            }
        }
        if (path == "/sub") {
            val queryUrl = query["url"]
            val urls = if (!queryUrl.isNullOrEmpty()) {
                listOf(queryUrl)
            } else {
                SubscriptionStore.selectedUrls(this)
            }
            if (urls.isEmpty()) {
                return HttpServer.Response.text(400, "no subscription url configured")
            }
            return try {
                val json = convertFresh(urls)
                AppLog.add("响应新配置 ${json.length}B")
                HttpServer.Response(200, "application/json; charset=utf-8", json.toByteArray(Charsets.UTF_8))
            } catch (t: Throwable) {
                AppLog.add("转换失败: $t")
                HttpServer.Response.text(502, "convert failed: $t")
            }
        }
        if (path == "/") {
            val port = if (activePort > 0) activePort else BASE_PORT
            val link = "http://127.0.0.1:$port/sub"
            val html = "<!doctype html><meta charset=\"utf-8\"><title>SingBridge</title>" +
                "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">" +
                "<style>body{font-family:-apple-system,'PingFang SC',Roboto,sans-serif;" +
                "-webkit-tap-highlight-color:transparent}</style>" +
                "<p>运行中: <code>$link</code></p>" +
                "<p>在 sing-box 中添加远程配置并填入该地址。</p>"
            return HttpServer.Response(200, "text/html; charset=utf-8", html.toByteArray(Charsets.UTF_8))
        }
        return HttpServer.Response.text(404, "not found")
    }

    companion object {
        const val ACTION_START = "com.responseapi.singbridge.START"
        const val ACTION_STOP = "com.responseapi.singbridge.STOP"
        const val BASE_PORT = 9615

        @Volatile
        var activePort = 0

        @Volatile
        var lastError: String? = null
    }
}
