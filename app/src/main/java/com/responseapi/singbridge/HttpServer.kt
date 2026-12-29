package com.responseapi.singbridge

import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.jvm.Volatile

class HttpServer(
    val port: Int,
    private val handler: (String, Map<String, String>) -> Response,
) {
    class Response(val status: Int, val contentType: String, val body: ByteArray) {
        companion object {
            fun text(status: Int, content: String): Response =
                Response(status, "text/plain; charset=utf-8", content.toByteArray(StandardCharsets.UTF_8))
        }
    }

    @Volatile
    private var running = false
    private var serverSocket: ServerSocket? = null
    private var pool: ExecutorService? = null

    val isRunning: Boolean
        get() = running

    @Synchronized
    @Throws(IOException::class)
    fun start() {
        if (running) {
            return
        }
        val socket = ServerSocket()
        socket.bind(InetSocketAddress(InetAddress.getByName("127.0.0.1"), port), 16)
        serverSocket = socket
        running = true
        pool = Executors.newFixedThreadPool(4)
        Thread(this::acceptLoop, "http-accept").start()
    }

    @Synchronized
    fun stop() {
        running = false
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        pool?.shutdownNow()
    }

    private fun acceptLoop() {
        while (running) {
            val socket: Socket = try {
                serverSocket!!.accept()
            } catch (e: Exception) {
                if (!running) {
                    break
                }
                try {
                    Thread.sleep(50)
                } catch (_: InterruptedException) {
                }
                continue
            }
            val executor = pool ?: break
            executor.execute { serve(socket) }
        }
    }

    private fun serve(socket: Socket) {
        try {
            socket.use { s ->
                s.soTimeout = 15000
                s.tcpNoDelay = true
                val reader = BufferedReader(
                    InputStreamReader(s.getInputStream(), StandardCharsets.US_ASCII)
                )
                val line = reader.readLine() ?: return
                if (line.isEmpty()) {
                    return
                }
                val parts = line.split(" ")
                if (parts.size < 2 || parts[0] != "GET") {
                    respond(s, 405, "text/plain; charset=utf-8", "method not allowed".toByteArray(StandardCharsets.UTF_8))
                    return
                }
                val target = parts[1]
                while (true) {
                    val header = reader.readLine() ?: break
                    if (header.isEmpty()) {
                        break
                    }
                }
                val q = target.indexOf('?')
                val path = if (q < 0) target else target.substring(0, q)
                val query = parseQuery(if (q < 0) "" else target.substring(q + 1))
                AppLog.add("请求 $path")
                val response = try {
                    handler(path, query)
                } catch (e: Throwable) {
                    AppLog.add("处理异常: $e")
                    Response.text(500, "error: $e")
                }
                respond(s, response.status, response.contentType, response.body)
            }
        } catch (e: Throwable) {
            AppLog.add("连接中断")
        }
    }

    private fun respond(s: Socket, status: Int, contentType: String, body: ByteArray) {
        val head = "HTTP/1.1 $status ${reason(status)}\r\n" +
            "Content-Type: $contentType\r\n" +
            "Content-Length: ${body.size}\r\n" +
            "Cache-Control: no-store, no-cache, must-revalidate\r\n" +
            "Pragma: no-cache\r\n" +
            "Expires: 0\r\n" +
            "Connection: close\r\n\r\n"
        val out = s.getOutputStream()
        out.write(head.toByteArray(StandardCharsets.US_ASCII))
        out.write(body)
        out.flush()
        AppLog.add("响应 $status ${body.size}B")
    }

    private fun parseQuery(raw: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for (pair in raw.split("&")) {
            if (pair.isEmpty()) {
                continue
            }
            val eq = pair.indexOf('=')
            val k = if (eq < 0) pair else pair.substring(0, eq)
            val v = if (eq < 0) "" else pair.substring(eq + 1)
            val dk = try {
                URLDecoder.decode(k, "UTF-8")
            } catch (_: Exception) {
                k
            }
            val dv = try {
                URLDecoder.decode(v, "UTF-8")
            } catch (_: Exception) {
                v
            }
            out[dk] = dv
        }
        return out
    }

    private fun reason(status: Int): String = when (status) {
        200 -> "OK"
        400 -> "Bad Request"
        404 -> "Not Found"
        405 -> "Method Not Allowed"
        500 -> "Internal Server Error"
        502 -> "Bad Gateway"
        else -> "Error"
    }
}
