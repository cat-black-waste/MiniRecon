package dev.miniplay.recon.core

import org.json.JSONObject
import java.net.URLEncoder

/**
 * 好友域接口
 *
 * - conn RPC：buddysvr.friend_list / friend_baseinfo_list / friend_info
 * - HTTP：attention_friend（关注 / 取关），参数按 key 字母序签名
 *
 * friend_baseinfo_list 回的是 buddy 表全量：好友、待审申请、关注都在里面，
 * 每条都带 LastLoginIP 与 extra 设备指纹。
 */
object Friends {

    const val DEFAULT_HOST = "https://shequ.mini1.cn:8081"
    private const val SALT = "f5711eb1640712de051e5aedc35329c3"
    private const val VER = "1.61.0"

    /** 六个版本号数组，取自 account_<uin>.data2 快照 */
    val VERSION_INFO = listOf(8L, 1L, 1L, 1L, 1L, 49L)

    class FriendError(message: String) : Exception(message)

    // ------------------------------------------------------------ conn RPC

    fun friendRelations(rpc: ConnRpc): Map<Long, Int> {
        val (code, result) = rpc.call("buddysvr", "friend_list", emptyList())
        if (code != 0L) return emptyMap()
        val out = LinkedHashMap<Long, Int>()
        for (row in (result as? List<*>) ?: emptyList<Any?>()) {
            val map = MsgPack.asMap(row) ?: continue
            val uin = MsgPack.asLong(map["uin"]) ?: continue
            out[uin] = (MsgPack.asLong(map["relation"]) ?: 0L).toInt()
        }
        return out
    }

    /** buddy 表全量 baseinfo，按 lastLogin 降序 */
    fun baseInfo(rpc: ConnRpc): List<Map<String, Any?>> {
        val (code, result) = rpc.call("buddysvr", "friend_baseinfo_list", listOf(VERSION_INFO))
        if (code != 0L) throw FriendError("friend_baseinfo_list 返回码 $code")
        return ((result as? List<*>) ?: emptyList<Any?>())
            .mapNotNull { MsgPack.asMap(it) }
    }

    fun friendInfo(rpc: ConnRpc, uin: Long): Profile {
        val (code, result) = try {
            rpc.call("buddysvr", "friend_info", listOf(uin))
        } catch (e: Exception) {
            return Profile(uin = uin, ok = false, error = e.message ?: "请求失败")
        }
        if (code != 0L) return Profile(uin = uin, ok = false, error = "code=$code")
        val raw = MsgPack.asMap(result) ?: return Profile(uin = uin, ok = false, error = "无资料")
        val profile = MsgPack.asMap(raw["profile"]) ?: return Profile(uin = uin, ok = false, error = "无资料")
        val role = MsgPack.asMap(profile["RoleInfo"]) ?: emptyMap()
        val header = MsgPack.asMap(profile["header2"]) ?: emptyMap()
        val gender = MsgPack.asLong(profile["gender"])?.toInt() ?: 0
        val headId = MsgPack.asLong(role["head_id"])?.toInt() ?: 0
        // 头像走 roleicon，header2.url 是个人主页头图，不是头像
        val avatar = if (headId > 0) {
            "https://map1.mini1.cn/roleicon/$headId.png"
        } else {
            MsgPack.asString(header["url"]) ?: ""
        }
        return Profile(
            uin = MsgPack.asLong(profile["uin"]) ?: uin,
            ok = true,
            nickname = MsgPack.asString(role["NickName"]) ?: "",
            level = MsgPack.asLong(role["level"])?.toInt() ?: 0,
            gender = when (gender) {
                1 -> "男"
                2 -> "女"
                else -> "保密"
            },
            country = MsgPack.asString(profile["country"]) ?: "",
            createTime = formatTs(profile["create_time"]),
            lastLogin = formatTs(profile["last_login_time"]),
            downloads = MsgPack.asLong(profile["all_download_count"]) ?: 0,
            mood = MsgPack.asString(profile["mood_text"]) ?: "",
            avatar = avatar,
        )
    }

    // ------------------------------------------------------------ 行整形

    fun toRow(map: Map<String, Any?>, relations: Map<Long, Int>): FriendRow? {
        val uin = MsgPack.asLong(map["Uin"]) ?: return null
        val role = MsgPack.asMap(map["RoleInfo"]) ?: emptyMap()
        val extra = MsgPack.asMap(map["extra"]) ?: emptyMap()
        val ip = ipFromInt(map["LastLoginIP"])
        val deviceModel = parseModel(extra["DeviceModel"])
        return FriendRow(
            uin = uin,
            nickname = MsgPack.asString(role["NickName"]) ?: "",
            relation = relations[uin] ?: 0,
            ip = ip,
            area = if (ip != null) Geo.cachedArea(ip) else "",
            isp = if (ip != null) Geo.cachedIsp(ip) else "",
            model = deviceModel,
            system = sysText(MsgPack.asString(extra["DeviceSystem"]) ?: ""),
            deviceId = MsgPack.asString(extra["DeviceID"]) ?: "",
            lastLogin = formatTs(map["LastLoginTime"]),
            level = MsgPack.asLong(map["level"])?.toInt() ?: 0,
            country = MsgPack.asString(extra["Country"]) ?: "",
        )
    }

    private fun parseModel(raw: Any?): String {
        if (raw == null) return ""
        if (raw is Map<*, *>) {
            val map = MsgPack.asMap(raw)
            return MsgPack.asString(map?.get("Model")) ?: ""
        }
        val text = MsgPack.asString(raw) ?: return ""
        return try {
            JSONObject(text).optString("Model", text.take(32))
        } catch (_: Exception) {
            text.take(32)
        }
    }

    private fun sysText(system: String): String {
        val low = system.lowercase()
        if (low.isBlank()) return "-"
        if ("android" in low) {
            val digits = low.substringBefore("android").filter { it.isDigit() }
            return if (digits.isEmpty()) "安卓" else "安卓$digits"
        }
        if ("ios" in low) return "iOS " + low.replace("ios", "").trim()
        return system.take(10)
    }

    // ------------------------------------------------------------ HTTP

    /** attention_friend：op=1 关注，op=0 取关；返回服务端 result 码 */
    fun attention(
        own: Long,
        target: Long,
        op: Int,
        s2: String,
        s2t: String,
        host: String = DEFAULT_HOST,
        now: Long = System.currentTimeMillis() / 1000,
    ): Int {
        val pairs = linkedMapOf(
            "apiid" to "1",
            "cmd" to "attention_friend",
            "country" to "CN",
            "des_uin" to target.toString(),
            "lang" to "0",
            "op_type" to op.toString(),
            "s2t" to s2t,
            "src_uin" to own.toString(),
            "time" to now.toString(),
            "token" to Crypto.md5("$now$s2$own"),
            "uin" to own.toString(),
            "ver" to VER,
        )
        val sorted = pairs.toSortedMap()
        val body = sorted.entries.joinToString("&") { "${it.key}=${it.value}" }
        val query = sorted.entries.joinToString("&") {
            "${it.key}=${URLEncoder.encode(it.value, "UTF-8")}"
        }
        val auth = Crypto.md5(body + SALT)
        val url = "${host.trimEnd('/')}/server/friend?$query&auth=$auth"
        val text = Net.get(url, mapOf("User-Agent" to "Rainbow/1.0"))
        return try {
            JSONObject(text).optInt("result", -1)
        } catch (_: Exception) {
            -1
        }
    }

    /**
     * 玩家作品列表：miniw/map act=search_user_maps
     *
     * 返回 Lua 表，取 map_info_list，键是作品 id。
     */
    fun userMaps(session: Session, uin: Long, host: String = "http://map0.mini1.cn:8080"): List<Work> {
        val now = System.currentTimeMillis() / 1000
        val auth = Crypto.md5("$now${session.s2}${session.uin}")
        val url = buildString {
            append(host.trimEnd('/'))
            append("/miniw/map/?act=search_user_maps&ctype=0&op_uin=").append(uin)
            append("&playable=1")
            append("&time=").append(now)
            append("&auth=").append(auth)
            append("&s2t=").append(session.s2t)
            append("&uin=").append(session.uin)
            append("&ver=1.59.0&apiid=13&lang=0&country=CN")
        }
        val text = Net.get(url, mapOf("User-Agent" to "Mozilla/5.0"), timeoutSec = 20)
        val root = LuaTable.parse(text) as? Map<*, *> ?: return emptyList()
        val list = root["map_info_list"] as? Map<*, *> ?: return emptyList()
        return list.entries.mapNotNull { (key, value) ->
            val id = key.toString().toLongOrNull() ?: return@mapNotNull null
            val item = value as? Map<*, *> ?: return@mapNotNull null
            Work(
                id = id,
                name = (item["name"] as? String).orEmpty(),
                memo = (item["memo"] as? String).orEmpty(),
                downloads = MsgPack.asLong(item["download_count"]) ?: 0,
                size = MsgPack.asLong(item["size"]) ?: 0,
                like = MsgPack.asLong(item["like"]) ?: 0,
                collect = MsgPack.asLong(item["collectc"]) ?: 0,
                lastTime = MsgPack.asLong(item["last_time"]) ?: 0,
                label = (MsgPack.asLong(item["label"]) ?: 0).toInt(),
            )
        }.sortedByDescending { it.downloads }
    }

    fun resultText(code: Int): String = when (code) {
        0 -> "成功"
        1 -> "缺参数"
        2 -> "签名错误"
        3 -> "缺少 src_uin"
        4 -> "缺少 des_uin"
        5 -> "目标是自己"
        6 -> "已是好友"
        7 -> "已申请"
        11 -> "无数据"
        15 -> "不是好友"
        17 -> "已关注 / 关注数已达上限"
        22 -> "token 不匹配"
        else -> "错误码 $code"
    }
}
