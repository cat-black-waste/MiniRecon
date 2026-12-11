package dev.miniplay.recon.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 应用级状态与所有网络操作。
 *
 * 所有方法都跑在 IO 线程；UI 只读 Compose state。
 * 每次需要会话签名的操作前都会检查 s2t 新鲜度，过期就重做 conn 握手。
 */
class AppState(val store: Store) {

    /**
     * 应用级作用域：页面切换（例如从列表进详情）会取消 rememberCoroutineScope，
     * 长任务必须挂在这里，否则登录、反查、搜索会被半路取消。
     */
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    fun launch(block: suspend () -> Unit) {
        appScope.launch { block() }
    }

    var session by mutableStateOf(store.session)
        private set

    var busy by mutableStateOf(false)
    var busyText by mutableStateOf("")
    var toast by mutableStateOf<String?>(null)

    var friends by mutableStateOf<List<FriendRow>>(emptyList())
        private set

    var profile by mutableStateOf<Profile?>(null)
        private set

    var lookup by mutableStateOf<LookupResult?>(null)
        private set

    /** 玩家详细页；非空时 AppRoot 显示详情覆盖层 */
    var detail by mutableStateOf<PlayerDetail?>(null)
        private set

    /** 详细页自动反查开关：打开就关注 → 读 IP → 取关 */
    var autoLookup by mutableStateOf(true)

    /** 地图数据版本，Geo 缓存不是 Compose state，靠它触发重绘 */
    var mapVersion by mutableStateOf(0)
        private set

    var lastError by mutableStateOf<String?>(null)

    /** 关键词搜索结果（服务端只回 uin，昵称与头像随后补） */
    var searchResults by mutableStateOf<List<SearchUser>>(emptyList())
        private set

    var searchKeyword by mutableStateOf("")

    val loggedIn: Boolean get() = session != null

    // ------------------------------------------------------------ 登录

    suspend fun login(uin: String, password: String) = runOp("登录中") {
        val result = Login.loginAccount(uin, password)
        var sess = Session(
            uin = result.uin,
            nickname = result.nickname,
            level = result.level,
            unifiedToken = result.unifiedToken,
            token = result.gameToken,
            gameSign = result.gameSign,
            s2 = result.s2,
            s2t = result.s2t,
        )
        sess = refreshSignInternal(sess)
        session = sess
        store.session = sess
        store.lastUin = uin
        toast = "已登录：${sess.nickname.ifBlank { sess.uin.toString() }}"
    }

    suspend fun refreshSession() = runOp("刷新会话") {
        val fresh = ensureSign()
        session = fresh
        store.session = fresh
        toast = "会话已刷新"
    }

    fun logout() {
        session = null
        store.session = null
        friends = emptyList()
        profile = null
        lookup = null
        detail = null
        toast = "已退出登录"
    }

    // ------------------------------------------------------------ 天网

    suspend fun loadFriends(forceGeo: Boolean = false) = runOp("拉取 buddy 表") {
        reloadFriendsInternal(forceGeo)
        toast = "buddy 表 ${friends.size} 条，带 IP ${friends.count { it.hasIp }} 条"
    }

    private suspend fun reloadFriendsInternal(forceGeo: Boolean = false) {
        val rows = withRpc { rpc, _ ->
            val relations = Friends.friendRelations(rpc)
            val items = Friends.baseInfo(rpc)
            items.mapNotNull { Friends.toRow(it, relations) }
                .sortedByDescending { it.relation }
        }
        friends = rows
        withContext(Dispatchers.IO) {
            for (row in rows) {
                val ip = row.ip ?: continue
                if (!forceGeo && Geo.cached(ip) != null) continue
                val area = Geo.lookup(ip, forceGeo) ?: continue
                friends = friends.map {
                    if (it.uin == row.uin) it.copy(area = area.text, isp = area.isp) else it
                }
                delay(200)
            }
        }
        withContext(Dispatchers.IO) {
            val targets = rows.take(30).map { it.uin }
            if (targets.isNotEmpty()) {
                val avatars = try {
                    withRpc { rpc, _ ->
                        val map = HashMap<Long, String>()
                        for (uin in targets) {
                            val url = try {
                                Friends.friendInfo(rpc, uin).avatar
                            } catch (_: Exception) {
                                ""
                            }
                            if (url.isNotBlank()) map[uin] = url
                        }
                        map
                    }
                } catch (_: Exception) {
                    emptyMap<Long, String>()
                }
                if (avatars.isNotEmpty()) {
                    friends = friends.map { it.copy(avatar = avatars[it.uin] ?: it.avatar) }
                }
            }
        }
        mapVersion++
    }

    // ------------------------------------------------------------ 玩家详细页

    /** 打开详细页：读关系 + 资料卡，按开关自动反查 IP */
    suspend fun openPlayer(uin: Long) = runOp("打开玩家") {
        detail = PlayerDetail(uin = uin, loading = "读关系")
        val relations = try {
            withRpc { rpc, _ -> Friends.friendRelations(rpc) }
        } catch (_: Exception) {
            emptyMap()
        }
        val mask = relations[uin] ?: 0
        detail = detail?.copy(relation = mask, loading = "查资料卡")
        val prof = try {
            withRpc { rpc, _ -> Friends.friendInfo(rpc, uin) }
        } catch (e: Exception) {
            Profile(uin = uin, ok = false, error = e.message ?: "查询失败")
        }
        detail = detail?.copy(profile = prof, loading = "查作品")

        val works = try {
            Friends.userMaps(ensureSign(), uin)
        } catch (_: Exception) {
            emptyList()
        }
        detail = detail?.copy(works = works, worksLoaded = true, loading = "")

        if (autoLookup && mask and 16 == 0) {
            busyText = "自动反查 $uin"
            val result = doLookup(uin, keep = false)
            detail = detail?.copy(lookup = result)
            lookup = result
            detail?.lookup?.ip?.let { ip ->
                val area = Geo.lookup(ip)
                if (area != null) {
                    detail = detail?.copy(
                        lookup = detail?.lookup?.copy(area = area.text, isp = area.isp),
                    )
                }
            }
        }
    }

    fun closePlayer() {
        detail = null
    }

    /** 关注 / 取关 */
    suspend fun setFollow(uin: Long, follow: Boolean) = runOp(if (follow) "关注中" else "取关中") {
        val sess = ensureSign()
        val code = Friends.attention(
            own = sess.uin, target = uin, op = if (follow) 1 else 0,
            s2 = sess.s2, s2t = sess.s2t,
        )
        if (code == 0) {
            detail = detail?.copy(
                relation = if (follow) (detail?.relation ?: 0) or 16
                else (detail?.relation ?: 0) and 16.inv(),
            )
            toast = if (follow) "已关注" else "已取关"
        } else {
            toast = Friends.resultText(code)
        }
    }

    suspend fun queryProfile(uin: Long) = runOp("查资料卡") {
        profile = withRpc { rpc, _ -> Friends.friendInfo(rpc, uin) }
        if (profile?.ok != true) toast = profile?.error?.ifBlank { "没有资料" }
    }

    /** 详细页里的手动反查（带 busy 保护） */
    suspend fun lookupOnce(uin: Long, keep: Boolean) = runOp("反查中") {
        val result = doLookup(uin, keep)
        lookup = result
        if (detail?.uin == uin) detail = detail?.copy(lookup = result)
        if (result.ip == null) toast = result.note.ifBlank { "没有拿到 IP" }
    }

    /**
     * 反查链路：优先复用 buddy 表里已有的条目；不在表里才关注 → 读 baseinfo → 取关。
     *
     * 不能无条件先关注：目标已经关注时会回 17（已关注），旧逻辑直接当失败，
     * 结果明细页永远拿不到 IP。
     */
    private suspend fun doLookup(uin: Long, keep: Boolean): LookupResult {
        val sess = ensureSign()
        busyText = "检查 buddy 表"
        val existing = try {
            withRpc { rpc, _ ->
                val relations = Friends.friendRelations(rpc)
                Friends.baseInfo(rpc).mapNotNull { Friends.toRow(it, relations) }
                    .firstOrNull { it.uin == uin }
            }
        } catch (_: Exception) {
            null
        }
        if (existing?.ip != null) {
            return rowResult(
                existing,
                followed = existing.relation and 16 != 0,
                rollbackOk = true,
                note = "已在 buddy 表",
            )
        }

        busyText = "关注 $uin"
        val followCode = Friends.attention(
            own = sess.uin, target = uin, op = 1, s2 = sess.s2, s2t = sess.s2t,
        )
        val followedByUs = followCode == 0
        // 17 = 已经关注 / 关注数满，表里本来就有，继续读
        if (followCode != 0 && followCode != 17) {
            return LookupResult(
                uin = uin, nickname = "", ip = null, area = "", isp = "", model = "",
                system = "", lastLogin = "", relation = 0, followed = false,
                rollbackOk = false, note = "关注失败：${Friends.resultText(followCode)}",
            )
        }
        delay(1200)

        busyText = "读取 baseinfo"
        val row = try {
            withRpc { rpc, _ ->
                val relations = Friends.friendRelations(rpc)
                val items = Friends.baseInfo(rpc)
                items.firstOrNull { MsgPack.asLong(it["Uin"]) == uin }
                    ?.let { Friends.toRow(it, relations) }
            }
        } catch (_: Exception) {
            null
        }

        // 只有本次关注成功的才回滚；原本就关注的保持原状
        val rollbackOk: Boolean = when {
            !followedByUs -> true
            keep -> true
            else -> {
                busyText = "取关回滚"
                Friends.attention(
                    own = sess.uin, target = uin, op = 0, s2 = sess.s2, s2t = sess.s2t,
                ) == 0
            }
        }

        if (row == null) {
            return LookupResult(
                uin = uin, nickname = "", ip = null, area = "", isp = "", model = "",
                system = "", lastLogin = "", relation = 0,
                followed = followedByUs || followCode == 17,
                rollbackOk = rollbackOk,
                note = if (followCode == 17) "已关注但没读到 baseinfo" else "目标未出现在 buddy 表",
            )
        }
        return rowResult(
            row,
            followed = true,
            rollbackOk = rollbackOk,
            note = when {
                row.ip == null -> "服务端没给 IP"
                keep -> "已保留关注"
                else -> ""
            },
        )
    }

    private suspend fun rowResult(
        row: FriendRow,
        followed: Boolean,
        rollbackOk: Boolean,
        note: String,
    ): LookupResult {
        val area = row.ip?.let { Geo.lookup(it) }
        return LookupResult(
            uin = row.uin,
            nickname = row.nickname,
            ip = row.ip,
            area = area?.text ?: "",
            isp = area?.isp ?: "",
            model = row.model,
            system = row.system,
            lastLogin = row.lastLogin,
            relation = row.relation,
            followed = followed,
            rollbackOk = rollbackOk,
            note = note,
        )
    }

    /** 批量：对一组 uin 逐个反查并回填好友表的 IP 列 */
    suspend fun scanAll(uins: List<Long>): Int {
        if (busy) return 0
        busy = true
        lastError = null
        var hit = 0
        val targets = uins.take(20)
        try {
            withContext(Dispatchers.IO) {
            for ((index, uin) in targets.withIndex()) {
                busyText = "扫描 ${index + 1}/${targets.size}"
                val result = try {
                    doLookup(uin, keep = false)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lastError = e.message
                    null
                }
                if (result?.ip != null) {
                    hit++
                    friends = friends.map {
                        if (it.uin == uin) {
                            it.copy(
                                ip = result.ip,
                                area = result.area,
                                isp = result.isp,
                                model = result.model.ifBlank { it.model },
                                system = result.system.ifBlank { it.system },
                            )
                        } else {
                            it
                        }
                    }
                }
                delay(300)
            }
            }
            mapVersion++
            toast = "扫描完成：$hit / ${targets.size} 拿到 IP"
        } finally {
            busy = false
            busyText = ""
        }
        return hit
    }

    // ------------------------------------------------------------ 搜索

    /**
     * 按昵称 / 关键词搜玩家：先用 search_by_key(type=player) 拿 uin 列表，
     * 再用 friend_info 补昵称、等级与头像。搜不到时回退到 buddy 表本地过滤。
     */
    suspend fun searchPlayers(keyword: String) = runOp("搜索玩家") {
        searchKeyword = keyword.trim()
        if (searchKeyword.isEmpty()) {
            searchResults = emptyList()
            return@runOp
        }
        val sess = ensureSign()
        val ids = try {
            SearchApi.searchPlayers(sess, searchKeyword)
        } catch (e: Exception) {
            lastError = e.message
            searchResults = emptyList()
            toast = e.message
            return@runOp
        }
        if (ids.isEmpty()) {
            searchResults = emptyList()
            toast = "没有搜到玩家"
            return@runOp
        }
        val targets = ids.take(24)
        val users = withRpc { rpc, _ ->
            targets.map { uin ->
                val profile = try {
                    Friends.friendInfo(rpc, uin)
                } catch (_: Exception) {
                    Profile(uin = uin, ok = false)
                }
                SearchUser(
                    uin = uin,
                    nickname = profile.nickname,
                    level = profile.level,
                    avatar = profile.avatar,
                    loaded = profile.ok,
                )
            }
        }
        searchResults = users
        toast = "命中 ${users.size} 个玩家"
    }

    fun clearSearch() {
        searchResults = emptyList()
        searchKeyword = ""
    }

    // ------------------------------------------------------------ 地图

    fun mapPoints(): List<Map<String, Any?>> = friends.mapNotNull { row ->
        val ip = row.ip ?: return@mapNotNull null
        val area = Geo.cached(ip) ?: return@mapNotNull null
        if (area.lat == 0.0 && area.lon == 0.0) return@mapNotNull null
        mapOf(
            "uin" to row.uin,
            "nick" to row.nickname,
            "ip" to maskIp(ip),
            "area" to area.text,
            "isp" to area.isp,
            "model" to row.model,
            "system" to row.system,
            "last" to row.lastLogin,
            "rel" to row.relationText,
            "lat" to area.lat,
            "lon" to area.lon,
        )
    }

    // ------------------------------------------------------------ 内部

    private suspend fun ensureSign(): Session {
        val sess = session ?: throw IllegalStateException("未登录")
        if (sess.isSignFresh) return sess
        val fresh = refreshSignInternal(sess)
        session = fresh
        store.session = fresh
        return fresh
    }

    private suspend fun connUrl(): String {
        val fromServer = try {
            Net.get("https://wskacchm.mini1.cn:14000/conn", emptyMap(), timeoutSec = 12)
                .trim().takeIf { it.startsWith("ws") }
        } catch (_: Exception) {
            null
        }
        return fromServer ?: "ws://cn-logic7.mini1.cn:4017/"
    }

    private suspend fun refreshSignInternal(base: Session): Session = withContext(Dispatchers.IO) {
        val rpc = ConnRpc()
        try {
            val sign = rpc.connect(connUrl(), base.token)
            val s2 = sign.substringBefore('_')
            val s2t = if (sign.contains('_')) sign.substringAfter('_') else ""
            base.copy(gameSign = sign, s2 = s2, s2t = s2t)
        } finally {
            rpc.close()
        }
    }

    private suspend fun <T> withRpc(block: (ConnRpc, Session) -> T): T =
        withContext(Dispatchers.IO) {
            val sess = ensureSign()
            val rpc = ConnRpc()
            try {
                // 每次握手都会换一张新 s2/s2t，回写会话，后续 HTTP 用同一份
                val sign = rpc.connect(connUrl(), sess.token)
                val s2 = sign.substringBefore('_')
                val s2t = if (sign.contains('_')) sign.substringAfter('_') else ""
                val fresh = sess.copy(gameSign = sign, s2 = s2, s2t = s2t)
                session = fresh
                store.session = fresh
                block(rpc, fresh)
            } finally {
                rpc.close()
            }
        }

    private suspend fun runOp(text: String, block: suspend () -> Unit) {
        if (busy) return
        busy = true
        busyText = text
        lastError = null
        try {
            // 所有网络调用都是阻塞式 OkHttp，必须在 IO 线程执行
            withContext(Dispatchers.IO) { block() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            lastError = e.message ?: e.javaClass.simpleName
            toast = lastError
        } finally {
            busy = false
            busyText = ""
        }
    }
}

/** 详细页的数据集合 */
data class PlayerDetail(
    val uin: Long,
    val relation: Int = 0,
    val profile: Profile? = null,
    val lookup: LookupResult? = null,
    val works: List<Work> = emptyList(),
    val worksLoaded: Boolean = false,
    val loading: String = "",
) {
    val relationText: String get() = relationLabel(relation)
}
