package dev.miniplay.recon.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.miniplay.recon.core.AppState
import dev.miniplay.recon.core.FriendRow
import dev.miniplay.recon.core.maskDevice
import dev.miniplay.recon.core.maskIp
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun SkyScreen(state: AppState) {
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    var deepUin by remember { mutableStateOf<Long?>(null) }

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            SectionTitle("天网")
            GroupCard {
                Column {
                    Text(
                        text = "buddy 表全量：好友、待审申请、关注对象都会带上次登录 IP 与设备指纹",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Spacer(Modifier.height(12.dp))
                    MiuixButton(
                        text = if (state.busy) "拉取中…" else "拉取 buddy 表",
                        onClick = { scope.launch { state.loadFriends() } },
                        enabled = !state.busy,
                        colors = ButtonDefaults.buttonColorsPrimary(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    MiuixButton(
                        text = "导出 JSON / CSV",
                        onClick = {
                            if (state.friends.isEmpty()) {
                                state.toast = "没有可导出的数据"
                            } else {
                                val path = export(context, state.friends)
                                state.toast = "已导出：$path"
                            }
                        },
                        enabled = state.friends.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    MiuixButton(
                        text = "批量反查前 20 个（关注→读→取关）",
                        onClick = {
                            val targets = state.friends.filter { it.ip == null }.map { it.uin }
                                .ifEmpty { state.friends.map { it.uin } }
                            scope.launch { state.scanAll(targets) }
                        },
                        enabled = !state.busy && state.friends.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        if (state.friends.isEmpty()) {
            item { EmptyHint("还没有数据，点上面的「拉取 buddy 表」") }
        }

        items(state.friends, key = { it.uin }) { row ->
            FriendCard(
                row = row,
                expanded = deepUin == row.uin,
                onToggle = { deepUin = if (deepUin == row.uin) null else row.uin },
                onOpen = { scope.launch { state.openPlayer(row.uin) } },
            )
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun FriendCard(
    row: FriendRow,
    expanded: Boolean,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        cornerRadius = 16.dp,
        insideMargin = androidx.compose.foundation.layout.PaddingValues(16.dp),
        onClick = onToggle,
    ) {
        Column {
            androidx.compose.foundation.layout.Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                Avatar(url = row.avatar, fallback = row.nickname, size = 40, corner = 11)
                androidx.compose.foundation.layout.Spacer(Modifier.width(10.dp))
                Text(
                    text = row.nickname.ifBlank { "迷你号 ${row.uin}" },
                    style = MiuixTheme.textStyles.title4,
                    modifier = Modifier.weight(1f),
                )
                if (row.relation != 0) {
                    Tag(row.relationText, if (row.relation and 64 != 0) Tone.Danger else Tone.Primary)
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = "迷你号 ${row.uin} · Lv ${row.level}",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(8.dp))

            if (row.hasIp) {
                KeyValue("IP", maskIp(row.ip))
                KeyValue("归属地", row.area.ifBlank { "解析中" })
                KeyValue("运营商", row.isp)
            } else {
                KeyValue("IP", "无")
            }
            KeyValue("机型", row.model.ifBlank { "-" })
            KeyValue("系统", row.system.ifBlank { "-" })
            KeyValue("最后登录", row.lastLogin)

            if (expanded) {
                Spacer(Modifier.height(6.dp))
                KeyValue("设备指纹", row.deviceId.ifBlank { "-" })
                KeyValue("国家提示", row.country.ifBlank { "-" })
                KeyValue("关系位", row.relation.toString())
                Spacer(Modifier.height(10.dp))
                MiuixButton(
                    text = "打开玩家详细页",
                    onClick = onOpen,
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** 导出到应用外部私有目录，路径通过 toast 回给用户 */
private fun export(context: android.content.Context, rows: List<FriendRow>): String {
    val dir = java.io.File(context.getExternalFilesDir(null), "exports").apply { mkdirs() }
    val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.CHINA)
        .format(java.util.Date())

    val array = org.json.JSONArray()
    for (row in rows) {
        array.put(
            org.json.JSONObject().apply {
                put("uin", row.uin)
                put("nickname", row.nickname)
                put("relation", row.relation)
                put("relation_text", row.relationText)
                put("ip", maskIp(row.ip))
                put("area", row.area)
                put("isp", row.isp)
                put("model", row.model)
                put("system", row.system)
                put("device_id", maskDevice(row.deviceId))
                put("last_login", row.lastLogin)
                put("level", row.level)
            },
        )
    }
    java.io.File(dir, "buddy-$stamp.json").writeText(array.toString(2))

    val csv = buildString {
        append("\uFEFF")
        appendLine("uin,nickname,relation,relation_text,ip,area,isp,model,system,last_login,level")
        for (row in rows) {
            appendLine(
                listOf(
                    row.uin, csvCell(row.nickname), row.relation, row.relationText,
                    maskIp(row.ip), csvCell(row.area), csvCell(row.isp),
                    csvCell(row.model), csvCell(row.system), row.lastLogin, row.level,
                ).joinToString(","),
            )
        }
    }
    java.io.File(dir, "buddy-$stamp.csv").writeText(csv)
    return dir.absolutePath
}

private fun csvCell(value: String): String = "\"" + value.replace("\"", "\"\"") + "\""
