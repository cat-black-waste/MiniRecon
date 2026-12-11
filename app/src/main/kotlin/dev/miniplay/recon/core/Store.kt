package dev.miniplay.recon.core

import android.content.Context
import org.json.JSONObject

/** 登录态与设置持久化（应用私有目录，allowBackup=false） */
class Store(context: Context) {

    private val prefs = context.getSharedPreferences("minirecon", Context.MODE_PRIVATE)

    var session: Session?
        get() {
            val raw = prefs.getString("session", null) ?: return null
            return try {
                val o = JSONObject(raw)
                Session(
                    uin = o.optLong("uin"),
                    nickname = o.optString("nickname"),
                    level = o.optInt("level"),
                    unifiedToken = o.optString("unifiedToken"),
                    token = o.optString("token"),
                    gameSign = o.optString("gameSign"),
                    s2 = o.optString("s2"),
                    s2t = o.optString("s2t"),
                    loginAt = o.optLong("loginAt"),
                )
            } catch (_: Exception) {
                null
            }
        }
        set(value) {
            if (value == null) {
                prefs.edit().remove("session").apply()
                return
            }
            val o = JSONObject().apply {
                put("uin", value.uin)
                put("nickname", value.nickname)
                put("level", value.level)
                put("unifiedToken", value.unifiedToken)
                put("token", value.token)
                put("gameSign", value.gameSign)
                put("s2", value.s2)
                put("s2t", value.s2t)
                put("loginAt", value.loginAt)
            }
            prefs.edit().putString("session", o.toString()).apply()
        }

    var lastUin: String
        get() = prefs.getString("last_uin", "") ?: ""
        set(value) = prefs.edit().putString("last_uin", value).apply()

    var lastResultJson: String
        get() = prefs.getString("last_result", "") ?: ""
        set(value) = prefs.edit().putString("last_result", value).apply()

    fun clear() {
        prefs.edit().clear().apply()
    }
}
