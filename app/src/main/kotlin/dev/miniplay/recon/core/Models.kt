package dev.miniplay.recon.core

/** 本地保存的登录态 */
data class Session(
    val uin: Long,
    val nickname: String,
    val level: Int,
    val unifiedToken: String,
    val token: String,
    val gameSign: String,
    val s2: String,
    val s2t: String,
    val loginAt: Long = System.currentTimeMillis() / 1000,
) {
    val isTokenFresh: Boolean
        get() = token.isNotBlank()

    /** s2t 是短票据，实测约 1 分钟有效；留 40 秒余量就重握手 */
    val isSignFresh: Boolean
        get() = s2t.isNotBlank() &&
            (System.currentTimeMillis() / 1000 - (s2t.toLongOrNull() ?: 0L)) < 40
}

/** buddy 表里的一条（好友 / 待审申请 / 关注 / 黑名单） */
data class FriendRow(
    val uin: Long,
    val nickname: String,
    val relation: Int,
    val ip: String?,
    val area: String,
    val isp: String,
    val model: String,
    val system: String,
    val deviceId: String,
    val lastLogin: String,
    val level: Int,
    val country: String,
    val avatar: String = "",
) {
    val relationText: String get() = relationLabel(relation)
    val hasIp: Boolean get() = !ip.isNullOrBlank()
}

/** 任意号资料卡（friend_info，服务端已过滤 IP 与设备字段） */
data class Profile(
    val uin: Long,
    val ok: Boolean,
    val nickname: String = "",
    val level: Int = 0,
    val gender: String = "",
    val country: String = "",
    val createTime: String = "",
    val lastLogin: String = "",
    val downloads: Long = 0,
    val mood: String = "",
    val avatar: String = "",
    val error: String = "",
)

/** 任意号反查结果（关注 → 读 → 取关） */
data class LookupResult(
    val uin: Long,
    val nickname: String,
    val ip: String?,
    val area: String,
    val isp: String,
    val model: String,
    val system: String,
    val lastLogin: String,
    val relation: Int,
    val followed: Boolean,
    val rollbackOk: Boolean,
    val note: String = "",
)

fun relationLabel(mask: Int): String {
    if (mask == 0) return "-"
    val parts = mutableListOf<String>()
    if (mask and 64 != 0) parts += "拉黑"
    if (mask and 8 != 0) parts += "好友"
    if (mask and 2 != 0) parts += "待审"
    if (mask and 4 != 0) parts += "单向"
    if (mask and 16 != 0) parts += "我关注"
    if (mask and 32 != 0) parts += "他关注"
    return if (parts.isEmpty()) mask.toString() else parts.joinToString("|")
}

/** LastLoginIP 是主机序整数，最低字节是第一段 */
fun ipFromInt(value: Any?): String? {
    val number = MsgPack.asLong(value) ?: return null
    if (number <= 0L || number > 0xFFFFFFFFL) return null
    return (0..3).joinToString(".") { i -> ((number ushr (8 * i)) and 0xFF).toString() }
}

fun maskIp(ip: String?): String {
    if (ip.isNullOrBlank()) return "-"
    val parts = ip.split(".")
    if (parts.size != 4) return ip
    return parts.take(3).joinToString(".") + ".x"
}

fun maskDevice(id: String): String =
    if (id.length <= 10) id else id.take(6) + "***" + id.takeLast(4)

fun formatTs(value: Any?): String {
    val number = MsgPack.asLong(value) ?: return "-"
    if (number <= 0) return "-"
    val sdf = java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.CHINA)
    return sdf.format(java.util.Date(number * 1000))
}

/** 玩家作品（地图） */
data class Work(
    val id: Long,
    val name: String,
    val memo: String,
    val downloads: Long,
    val size: Long,
    val like: Long,
    val collect: Long,
    val lastTime: Long,
    val label: Int,
) {
    val sizeText: String
        get() = when {
            size >= 1024 * 1024 -> "%.1f MB".format(size / 1024.0 / 1024.0)
            size >= 1024 -> "%.0f KB".format(size / 1024.0)
            else -> "$size B"
        }
}
