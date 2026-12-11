package dev.miniplay.recon.core

import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.zip.Deflater
import java.util.zip.Inflater
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * 与客户端一致的摘要 / 加密原语。
 *
 * - md5：gFunc_getmd5，全部签名都基于它
 * - AES-128-ECB/PKCS7：登录接口对密码做的加密
 * - XXTEA：conn 逻辑服每帧的外层加密，密钥固定
 * - zlib：登录 msg 压缩
 */
object Crypto {

    private const val AES_KEY = "sv6MjKj8imM65oDb"
    private const val APP_KEY = "b37ec77893bc433cbed4610ef71a021b"

    /** XXTEA 全局密钥 b48e6ef44ed13eee606141750e729cf4 */
    val XXTEA_KEY: ByteArray = hex("b48e6ef44ed13eee606141750e729cf4")

    fun hex(text: String): ByteArray {
        val out = ByteArray(text.length / 2)
        for (i in out.indices) {
            out[i] = ((Character.digit(text[i * 2], 16) shl 4) or
                Character.digit(text[i * 2 + 1], 16)).toByte()
        }
        return out
    }

    fun md5(text: String): String = md5(text.toByteArray(Charsets.UTF_8))

    fun md5(bytes: ByteArray): String {
        val sb = StringBuilder(32)
        for (b in md5Bytes(bytes)) sb.append("%02x".format(b.toInt() and 0xFF))
        return sb.toString()
    }

    fun md5Bytes(bytes: ByteArray): ByteArray =
        MessageDigest.getInstance("MD5").digest(bytes)

    /** 登录密码：AES-128-ECB/PKCS7 → Base64 */
    fun encryptPassword(password: String): String {
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(AES_KEY.toByteArray(Charsets.UTF_8), "AES"))
        val out = cipher.doFinal(password.toByteArray(Charsets.UTF_8))
        return android.util.Base64.encodeToString(out, android.util.Base64.NO_WRAP)
    }

    /** login_v3 的 sign：参数按 key 排序后拼值 + APP_KEY */
    fun loginSign(params: Map<String, String>): String {
        val sb = StringBuilder()
        for (key in params.keys.sorted()) sb.append(params[key])
        sb.append(APP_KEY)
        return md5(sb.toString())
    }

    // ---------------------------------------------------------------- XXTEA

    private const val DELTA = 0x9E3779B9.toInt()

    private fun keyWords(key: ByteArray): IntArray {
        val fixed = ByteArray(16)
        System.arraycopy(key, 0, fixed, 0, minOf(key.size, 16))
        return IntArray(4) { i ->
            (fixed[i * 4].toInt() and 0xFF) or
                ((fixed[i * 4 + 1].toInt() and 0xFF) shl 8) or
                ((fixed[i * 4 + 2].toInt() and 0xFF) shl 16) or
                ((fixed[i * 4 + 3].toInt() and 0xFF) shl 24)
        }
    }

    private fun mx(sum: Int, y: Int, z: Int, p: Int, e: Int, k: IntArray): Int {
        return (((z ushr 5) xor (y shl 2)) + ((y ushr 3) xor (z shl 4))) xor
            ((sum xor y) + (k[(p and 3) xor e] xor z))
    }

    private fun align4(data: ByteArray): ByteArray {
        val pad = (4 - data.size % 4) % 4
        if (pad == 0) return data
        val out = ByteArray(data.size + pad)
        System.arraycopy(data, 0, out, 0, data.size)
        return out
    }

    fun xxteaEncrypt(data: ByteArray, key: ByteArray = XXTEA_KEY): ByteArray {
        val src = align4(data)
        val n = src.size / 4
        require(n >= 2) { "XXTEA 明文过短：${src.size} 字节" }
        val words = IntArray(n) { i ->
            (src[i * 4].toInt() and 0xFF) or
                ((src[i * 4 + 1].toInt() and 0xFF) shl 8) or
                ((src[i * 4 + 2].toInt() and 0xFF) shl 16) or
                ((src[i * 4 + 3].toInt() and 0xFF) shl 24)
        }
        val k = keyWords(key)
        val rounds = 6 + 52 / n
        var sum = 0
        var z = words[n - 1]
        repeat(rounds) {
            sum += DELTA
            val e = (sum ushr 2) and 3
            for (p in 0 until n - 1) {
                val y = words[p + 1]
                words[p] += mx(sum, y, z, p, e, k)
                z = words[p]
            }
            val y = words[0]
            words[n - 1] += mx(sum, y, z, n - 1, e, k)
            z = words[n - 1]
        }
        return wordsToBytes(words)
    }

    fun xxteaDecrypt(data: ByteArray, key: ByteArray = XXTEA_KEY): ByteArray {
        require(data.size >= 8) { "XXTEA 密文过短：${data.size} 字节" }
        val src = align4(data)
        val n = src.size / 4
        val words = IntArray(n) { i ->
            (src[i * 4].toInt() and 0xFF) or
                ((src[i * 4 + 1].toInt() and 0xFF) shl 8) or
                ((src[i * 4 + 2].toInt() and 0xFF) shl 16) or
                ((src[i * 4 + 3].toInt() and 0xFF) shl 24)
        }
        val k = keyWords(key)
        val rounds = 6 + 52 / n
        var sum = rounds * DELTA
        var y = words[0]
        while (sum != 0) {
            val e = (sum ushr 2) and 3
            for (p in n - 1 downTo 1) {
                val z = words[p - 1]
                words[p] -= mx(sum, y, z, p, e, k)
                y = words[p]
            }
            val z = words[n - 1]
            words[0] -= mx(sum, y, z, 0, e, k)
            y = words[0]
            sum -= DELTA
        }
        return wordsToBytes(words)
    }

    private fun wordsToBytes(words: IntArray): ByteArray {
        val out = ByteArray(words.size * 4)
        for (i in words.indices) {
            out[i * 4] = (words[i] and 0xFF).toByte()
            out[i * 4 + 1] = ((words[i] ushr 8) and 0xFF).toByte()
            out[i * 4 + 2] = ((words[i] ushr 16) and 0xFF).toByte()
            out[i * 4 + 3] = ((words[i] ushr 24) and 0xFF).toByte()
        }
        return out
    }

    // ------------------------------------------------------- 长度前缀 / zlib

    fun addSizePrefix(data: ByteArray): ByteArray {
        val out = ByteArray(data.size + 4)
        val n = data.size
        out[0] = ((n ushr 24) and 0xFF).toByte()
        out[1] = ((n ushr 16) and 0xFF).toByte()
        out[2] = ((n ushr 8) and 0xFF).toByte()
        out[3] = (n and 0xFF).toByte()
        System.arraycopy(data, 0, out, 4, n)
        return out
    }

    fun stripSizePrefix(data: ByteArray): ByteArray {
        if (data.size < 4) return ByteArray(0)
        val size = ((data[0].toInt() and 0xFF) shl 24) or
            ((data[1].toInt() and 0xFF) shl 16) or
            ((data[2].toInt() and 0xFF) shl 8) or
            (data[3].toInt() and 0xFF)
        val end = minOf(4 + size, data.size)
        return data.copyOfRange(4, end)
    }

    fun zlibCompress(data: ByteArray): ByteArray {
        val deflater = Deflater()
        deflater.setInput(data)
        deflater.finish()
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (!deflater.finished()) {
            val n = deflater.deflate(buf)
            if (n <= 0) break
            out.write(buf, 0, n)
        }
        deflater.end()
        return out.toByteArray()
    }

    fun zlibDecompress(data: ByteArray): ByteArray {
        val inflater = Inflater()
        inflater.setInput(data)
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (!inflater.finished()) {
            val n = try {
                inflater.inflate(buf)
            } catch (e: Exception) {
                break
            }
            if (n <= 0) {
                if (inflater.needsInput() || inflater.needsDictionary()) break
                continue
            }
            out.write(buf, 0, n)
        }
        inflater.end()
        return out.toByteArray()
    }
}
