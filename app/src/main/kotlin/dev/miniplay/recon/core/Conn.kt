package dev.miniplay.recon.core

import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/**
 * conn 逻辑服：认证 + twoway RPC
 *
 * 帧结构（整帧 XXTEA(BE32 长度 + msgpack)）：
 *   客户端 → 服务端   [0, seq, token]                      认证
 *   服务端 → 客户端   [1, seq, code, result]               认证回应，result = "s2_s2t"
 *   客户端 → 服务端   [0, 服务名, 方法名, seq, msec, args, {}]
 *   服务端 → 客户端   [1, 服务名, 方法名, seq, ts, [code, result]]
 *
 * 服务端还会下发 2 元组的时间同步帧 [1, seq]，原样回 [1, seq] 即可。
 */
class ConnRpc(private val timeoutMs: Long = 25_000) {

    class ConnError(message: String) : Exception(message)

    private var socket: WebSocket? = null
    private val inbox = LinkedBlockingQueue<ByteArray>()
    @Volatile private var closedReason: String? = null

    private val listener = object : WebSocketListener() {
        override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
            inbox.put(bytes.toByteArray())
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            // 服务端只发二进制帧；文本帧按 UTF-8 当作载荷
            inbox.put(text.toByteArray(Charsets.UTF_8))
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            closedReason = t.message ?: "WebSocket 连接失败"
            inbox.put(ByteArray(0))
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            closedReason = "服务端关闭连接（$code）"
            inbox.put(ByteArray(0))
        }
    }

    fun open(wsUrl: String) {
        val request = Request.Builder().url(wsUrl).build()
        socket = Net.client.newWebSocket(request, listener)
    }

    /** 认证并返回 sign（"s2_s2t"） */
    fun auth(token: String): String {
        val seq = Random.nextInt(1, Int.MAX_VALUE - 1).toLong()
        send(listOf(0L, seq, token))
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val msg = receive(deadline)
            if (msg is List<*>) {
                val type = MsgPack.asLong(msg.getOrNull(0))
                if (type == 1L && msg.size >= 4) {
                    val got = MsgPack.asLong(msg[1])
                    if (got == seq) {
                        val code = MsgPack.asLong(msg[2]) ?: -1
                        val result = msg[3]
                        if (code != 0L || result == null) {
                            throw ConnError("认证被拒：code=$code result=$result")
                        }
                        return result.toString()
                    }
                }
                if (type == 1L && msg.size == 2) {
                    send(listOf(1L, msg[1]))
                }
            }
        }
        throw ConnError("等待认证回应超时")
    }

    /** 调一个服务方法，返回 (code, result) */
    fun call(service: String, method: String, args: List<Any?>): Pair<Long, Any?> {
        val seq = Random.nextInt(1, Int.MAX_VALUE - 1).toLong()
        val msec = System.currentTimeMillis() % 100_000_000L
        send(listOf(0L, service, method, seq, msec, args, emptyMap<String, Any?>()))
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val msg = receive(deadline)
            if (msg !is List<*> || msg.isEmpty()) continue
            val type = MsgPack.asLong(msg.getOrNull(0))
            if (type == 1L && msg.size >= 6 && MsgPack.asLong(msg[3]) == seq) {
                val payload = msg[5]
                return if (payload is List<*> && payload.size >= 2) {
                    (MsgPack.asLong(payload[0]) ?: -1) to payload[1]
                } else {
                    -1L to payload
                }
            }
            if (type == 1L && msg.size == 2) send(listOf(1L, msg[1]))
        }
        throw ConnError("RPC 回应超时（$service.$method）")
    }

    fun close() {
        try {
            socket?.close(1000, null)
        } catch (_: Exception) {
        }
        socket = null
    }

    private fun send(value: List<Any?>) {
        val plain = MsgPack.pack(value)
        val frame = Crypto.xxteaEncrypt(Crypto.addSizePrefix(plain))
        socket?.send(frame.toByteString()) ?: throw ConnError("连接未建立")
    }

    private fun receive(deadline: Long): Any? {
        val left = deadline - System.currentTimeMillis()
        if (left <= 0) throw ConnError("等待帧超时")
        val raw = inbox.poll(left, TimeUnit.MILLISECONDS) ?: throw ConnError("等待帧超时")
        if (raw.isEmpty()) {
            throw ConnError(closedReason ?: "连接已断开")
        }
        val plain = try {
            Crypto.stripSizePrefix(Crypto.xxteaDecrypt(raw))
        } catch (_: Exception) {
            Crypto.xxteaDecrypt(raw)
        }
        return MsgPack.unpack(plain)
    }

    /** 建连 + 认证，返回 sign；失败抛 ConnError */
    fun connect(wsUrl: String, token: String): String {
        open(wsUrl)
        return auth(token)
    }
}
