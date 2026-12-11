package dev.miniplay.recon.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.miniplay.recon.core.AppState
import dev.miniplay.recon.core.PlayerDetail
import dev.miniplay.recon.core.formatTs
import dev.miniplay.recon.core.maskIp
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 玩家详细页：资料卡 + 关系 + IP 反查。
 * 打开时按开关自动跑一遍 关注 → 读 baseinfo → 取关。
 */
@Composable
fun PlayerScreen(state: AppState, detail: PlayerDetail) {
    val scope = rememberCoroutineScope()
    var keepFollow by remember { mutableStateOf(false) }
    val profile = detail.profile
    val result = detail.lookup
    val followed = detail.relation and 16 != 0

    BackHandler { state.closePlayer() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.background)
            .statusBarsPadding(),
    ) {
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        text = "‹ 返回",
                        onClick = { state.closePlayer() },
                        colors = ButtonDefaults.textButtonColors(),
                    )
                    Spacer(Modifier.weight(1f))
                    if (detail.loading.isNotBlank()) {
                        Text(
                            text = detail.loading,
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.primary,
                        )
                    }
                }
            }

            item {
                SectionTitle("资料")
                GroupCard {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Avatar(
                                url = profile?.avatar.orEmpty(),
                                fallback = profile?.nickname.orEmpty(),
                                size = 64,
                                corner = 20,
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = profile?.nickname?.ifBlank { "迷你号 ${detail.uin}" }
                                        ?: "迷你号 ${detail.uin}",
                                    style = MiuixTheme.textStyles.title2,
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = "迷你号 ${detail.uin}",
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        if (profile == null) {
                            KeyValue("状态", "查询中…")
                        } else if (!profile.ok) {
                            KeyValue("错误", profile.error)
                        } else {
                            KeyValue("等级", profile.level.toString())
                            KeyValue("性别", profile.gender)
                            KeyValue("国家", profile.country)
                            KeyValue("注册时间", profile.createTime)
                            KeyValue("最后登录", profile.lastLogin)
                            KeyValue("作品下载", profile.downloads.toString())
                            if (profile.mood.isNotBlank()) KeyValue("签名", profile.mood)
                        }
                    }
                }
            }

            item {
                SectionTitle("作品")
                GroupCard {
                    Column {
                        val works = detail.works
                        when {
                            !detail.worksLoaded -> Text(
                                text = "加载中…",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                            works.isEmpty() -> Text(
                                text = "没有公开作品",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                            else -> works.take(6).forEachIndexed { index, work ->
                                if (index > 0) {
                                    androidx.compose.foundation.layout.Spacer(
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 6.dp)
                                            .height(1.dp)
                                            .background(MiuixTheme.colorScheme.dividerLine),
                                    )
                                }
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = work.name.ifBlank { "作品 ${work.id}" },
                                        style = MiuixTheme.textStyles.body1,
                                        maxLines = 1,
                                    )
                                    if (work.memo.isNotBlank()) {
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = work.memo,
                                            style = MiuixTheme.textStyles.footnote1,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                            maxLines = 2,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                        )
                                    }
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = "下载 ${work.downloads} · 点赞 ${work.like} · ${work.sizeText} · ${formatTs(work.lastTime)}",
                                        style = MiuixTheme.textStyles.footnote2,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                SectionTitle("关系与关注")
                GroupCard {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "当前关系",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                            Spacer(Modifier.weight(1f))
                            Tag(detail.relationText, if (detail.relation and 64 != 0) Tone.Danger else Tone.Primary)
                        }
                        Spacer(Modifier.height(12.dp))
                        Row {
                            MiuixButton(
                                text = if (followed) "取消关注" else "关注",
                                onClick = { state.launch { state.setFollow(detail.uin, !followed) } },
                                enabled = !state.busy,
                                colors = if (followed) ButtonDefaults.buttonColors() else ButtonDefaults.buttonColorsPrimary(),
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 6.dp),
                            )
                            MiuixButton(
                                text = "刷新资料",
                                onClick = { state.launch { state.openPlayer(detail.uin) } },
                                enabled = !state.busy,
                                colors = ButtonDefaults.buttonColors(),
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = 6.dp),
                            )
                        }
                    }
                }
            }

            item {
                SectionTitle("IP 与设备")
                GroupCard {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("打开详情自动反查", style = MiuixTheme.textStyles.body1)
                                Text(
                                    "关注 → 读 baseinfo → 取关，目标必须进 buddy 表",
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                            Switch(
                                checked = state.autoLookup,
                                onCheckedChange = { state.autoLookup = it },
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("保留关注", style = MiuixTheme.textStyles.body1)
                                Text(
                                    "查完不取关，后续可在天网里持续看到",
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                            Switch(
                                checked = keepFollow,
                                onCheckedChange = { keepFollow = it },
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        MiuixButton(
                            text = if (state.busy) "反查中…" else "立即反查 IP",
                            onClick = { state.launch { state.lookupOnce(detail.uin, keepFollow) } },
                            enabled = !state.busy,
                            colors = ButtonDefaults.buttonColorsPrimary(),
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Spacer(Modifier.height(12.dp))
                        if (result == null) {
                            Text(
                                text = "还没有反查结果",
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        } else {
                            KeyValue("IP", maskIp(result.ip))
                            KeyValue("归属地", result.area.ifBlank { "-" })
                            KeyValue("运营商", result.isp.ifBlank { "-" })
                            KeyValue("机型", result.model.ifBlank { "-" })
                            KeyValue("系统", result.system.ifBlank { "-" })
                            KeyValue("最后登录", result.lastLogin)
                            KeyValue(
                                "回滚",
                                when {
                                    !result.followed -> "未关注"
                                    result.rollbackOk && keepFollow -> "已保留关注"
                                    result.rollbackOk -> "已取关"
                                    else -> "需手动取关"
                                },
                                if (result.rollbackOk) MiuixTheme.colorScheme.primary
                                else MiuixTheme.colorScheme.error,
                            )
                            if (result.note.isNotBlank()) KeyValue("备注", result.note)
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(28.dp)) }
        }
    }
}
