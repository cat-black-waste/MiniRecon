package dev.miniplay.recon.core

import org.json.JSONObject
import java.util.UUID

/**
 * 账号登录：两步拿全登录态
 *
 * 1. miniLogin：AES-ECB 加密密码 → unifiedToken
 * 2. login_v3：用 unifiedToken 换 gameToken 与 gameSign（gameSign = "s2_s2t"）
 *
 * 登录接口对 sign 的拼法是「参数按 key 排序后直接拼值」，juhe_auth 是一个
 * 带空格的紧凑 JSON，字符串形态必须与 Python json.dumps 的默认分隔符一致，
 * 否则签出来的 md5 服务端不认。
 */
object Login {

    private const val CLT_VERSION = "78340"
    private const val APP_KEY = "b37ec77893bc433cbed4610ef71a021b"
    private const val LOGIN_HOST = "wskacchm.mini1.cn"
    private const val LOGIN_PORT = 14100

    class LoginError(message: String) : Exception(message)

    data class Result(
        val uin: Long,
        val unifiedToken: String,
        val gameToken: String,
        val gameSign: String,
        val nickname: String,
        val level: Int,
        val minibean: Int,
    ) {
        val s2: String get() = gameSign.substringBefore('_', "")
        val s2t: String get() = if (gameSign.contains('_')) gameSign.substringAfter('_') else ""
    }

    suspend fun loginAccount(uin: String, password: String): Result {
        val step1 = miniLogin(uin, password)
        val step2 = loginV3(step1.second, step1.first)
        val sign = step2.optString("sign", "")
        val auth = step2.optJSONObject("authinfo") ?: JSONObject()
        val base = step2.optJSONObject("baseinfo") ?: JSONObject()
        val role = base.optJSONObject("RoleInfo") ?: JSONObject()
        val gameSign = auth.optString("sign", sign)
        return Result(
            uin = auth.optLong("Uin", step1.second),
            unifiedToken = step1.first,
            gameToken = auth.optString("token", ""),
            gameSign = gameSign,
            nickname = role.optString("NickName", ""),
            level = base.optInt("level", 0),
            minibean = base.optInt("minibean", 0),
        )
    }

    /** 第一步：账号密码换 unifiedToken；返回 (token, uin) */
    private fun miniLogin(username: String, password: String): Pair<String, Long> {
        val encPwd = Crypto.encryptPassword(password)
        val ts = (System.currentTimeMillis()).toString()
        val signStr = "apiId=1&cltVersion=$CLT_VERSION&pwd=$encPwd&timestamp=$ts&username=$username&$APP_KEY"
        val sign = Crypto.md5(signStr)
        val udid = Crypto.md5(System.currentTimeMillis().toString()).uppercase()

        // 与 Python json.dumps 默认分隔符一致
        val body = "{\"req\": {\"apiId\": \"1\", \"cltVersion\": \"$CLT_VERSION\", " +
            "\"pwd\": \"$encPwd\", \"username\": \"$username\"}}"

        val text = Net.postJson(
            "http://agg.mini1.cn/json/baseV2/miniLogin",
            body,
            mapOf(
                "Authorization" to sign,
                "imei" to android.util.Base64.encodeToString(
                    Crypto.md5Bytes(System.currentTimeMillis().toString().toByteArray()),
                    android.util.Base64.NO_WRAP,
                ),
                "model" to "V2220A",
                "udid" to udid,
                "mac" to android.util.Base64.encodeToString("NULL".toByteArray(), android.util.Base64.NO_WRAP),
                "versionName" to "1.54.0",
                "mVersion" to "100",
                "platform" to "android",
                "thirdChannelId" to "23",
                "tenementId" to "7606723",
                "timestamp" to ts,
                "apiId" to "1",
                "cltVersion" to CLT_VERSION,
                "pkgChannelId" to "23",
                "User-Agent" to "MiniWorld/1.54.0 (Android)",
            ),
        )
        val json = try {
            JSONObject(text)
        } catch (e: Exception) {
            throw LoginError("miniLogin 返回非 JSON：${text.take(120)}")
        }
        if (json.optInt("tars_ret", -1) != 0) {
            throw LoginError("miniLogin 失败：${text.take(160)}")
        }
        val data = json.optJSONObject("data") ?: JSONObject()
        val token = data.optString("unifiedToken", "")
        if (token.isBlank()) throw LoginError("miniLogin 没有 unifiedToken")
        var uin = username.toLongOrNull() ?: 0L
        val ext = data.optString("extension", "")
        if (ext.isNotBlank()) {
            try {
                uin = JSONObject(ext).optLong("uin", uin)
            } catch (_: Exception) {
            }
        }
        return token to uin
    }

    /** 第二步：unifiedToken 换 gameToken + gameSign */
    private fun loginV3(uin: Long, unifiedToken: String): JSONObject {
        val now = (System.currentTimeMillis() / 1000).toString()
        val deviceId = Crypto.md5(System.currentTimeMillis().toString()).uppercase()
        // Python json.dumps 默认分隔符：", " 与 ": "
        val juheAuth = "{\"token\": \"$unifiedToken\", \"uin\": $uin}"
        val params = linkedMapOf(
            "apiid" to "1",
            "juhe_strong_auth" to "",
            "juhe_auth" to juheAuth,
            "third_login_params" to "",
            "time" to now,
            "DeviceID" to deviceId,
            "source" to "client",
            "is_url" to "false",
            "geetest" to "blending",
            "version" to CLT_VERSION,
            "svrTime" to now,
            "login_type" to "juhe",
            "target" to "reg",
        )
        params["sign"] = Crypto.loginSign(params)
        val query = params.entries.joinToString("&") { "${Net.encode(it.key)}=${Net.encode(it.value)}" }
        val url = "https://$LOGIN_HOST:$LOGIN_PORT/man_machine/login_v3?$query"
        val text = Net.get(
            url,
            // 不要手动加 Accept-Encoding：OkHttp 只有自己加 gzip 时才会透明解压
            mapOf(
                "User-Agent" to "Rainbow/1.0 (Android_RT; U; Android OS 14 / API-34)",
                "Accept" to "*/*",
            ),
        )
        val json = try {
            JSONObject(text)
        } catch (e: Exception) {
            throw LoginError("login_v3 返回非 JSON（${text.length} 字节）：${text.take(120)}")
        }
        if (json.optInt("code", -1) != 0) {
            throw LoginError("login_v3 失败：${json.optString("msg", text.take(120))}")
        }
        return json
    }
}
