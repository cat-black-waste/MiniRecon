package dev.miniplay.recon.core

import java.net.URLEncoder
import java.util.regex.Pattern

/**
 * 按昵称 / 关键词搜玩家
 *
 * 客户端搜索链路（FriendMgr:StartSearchPlayers → friendservice:searchFuzzyFriend）
 * 最终落在这个接口：
 *   GET {host}/miniw/map/?act=search_by_key&type=player&key=<词>
 *       &time=&auth=md5(time+s2+uin)&s2t=&uin=&ver=&apiid=&lang=&country=
 *
 * 返回是 Lua 表字面量，形如：
 *   {["data"]={["ret"]=0,["msg"]={[1]={["id"]="351334317"},...}}}
 * 这里只提取 id 列表，不引入完整 Lua 解析器。
 */
object SearchApi {

    const val HOST = "https://shequ.mini1.cn:8081"

    private val ID_PATTERN: Pattern =
        Pattern.compile("\\[\"id\"\\]\\s*=\\s*\"?(\\d+)\"?")

    class SearchError(message: String) : Exception(message)

    /** 返回命中的迷你号列表（按服务端返回顺序去重） */
    fun searchPlayers(session: Session, keyword: String, host: String = HOST): List<Long> {
        val kw = keyword.trim()
        if (kw.isEmpty()) return emptyList()
        val now = System.currentTimeMillis() / 1000
        val auth = Crypto.md5("$now${session.s2}${session.uin}")
        val url = buildString {
            append(host.trimEnd('/'))
            append("/miniw/map/?act=search_by_key&type=player&key=")
            append(URLEncoder.encode(kw, "UTF-8"))
            append("&time=").append(now)
            append("&auth=").append(auth)
            append("&s2t=").append(session.s2t)
            append("&uin=").append(session.uin)
            append("&ver=1.59.0")
            append("&apiid=13&lang=0&country=CN")
        }
        val text = Net.get(url, mapOf("User-Agent" to "Mozilla/5.0"), timeoutSec = 20)
        if ("[\"ret\"]=0" !in text && "\"ret\":0" !in text) {
            throw SearchError("搜索失败：${text.take(120)}")
        }
        val out = LinkedHashSet<Long>()
        val matcher = ID_PATTERN.matcher(text)
        while (matcher.find()) {
            matcher.group(1)?.toLongOrNull()?.let { if (it > 0) out.add(it) }
        }
        return out.toList()
    }
}

/** 搜索结果里的一行：id 来自搜索接口，昵称/头像来自 friend_info */
data class SearchUser(
    val uin: Long,
    val nickname: String = "",
    val level: Int = 0,
    val avatar: String = "",
    val loaded: Boolean = false,
)
