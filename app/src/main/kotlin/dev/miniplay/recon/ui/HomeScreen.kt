package dev.miniplay.recon.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.miniplay.recon.core.AppState
import dev.miniplay.recon.core.formatTs
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun HomeScreen(state: AppState) {
    val scope = rememberCoroutineScope()
    val sess = state.session

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            SectionTitle("账号")
            GroupCard {
                Column {
                    Text(
                        text = sess?.nickname?.ifBlank { "迷你号 ${sess.uin}" } ?: "未登录",
                        style = MiuixTheme.textStyles.title4,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "迷你号 ${sess?.uin ?: "-"} · 等级 ${sess?.level ?: 0}",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Spacer(Modifier.height(10.dp))
                    KeyValue("登录时间", formatTs(sess?.loginAt))
                    KeyValue("token 长度", "${sess?.token?.length ?: 0} 字符")
                    KeyValue(
                        "会话票据",
                        if (sess?.isSignFresh == true) "s2t 有效" else "s2t 已过期",
                        if (sess?.isSignFresh == true) {
                            MiuixTheme.colorScheme.primary
                        } else {
                            MiuixTheme.colorScheme.error
                        },
                    )
                    Spacer(Modifier.height(12.dp))
                    MiuixButton(
                        text = "刷新会话",
                        onClick = { scope.launch { state.refreshSession() } },
                        enabled = !state.busy,
                        colors = ButtonDefaults.buttonColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        item {
            SectionTitle("天网数据")
            GroupCard {
                Column {
                    KeyValue("buddy 表条目", "${state.friends.size}")
                    KeyValue("带 IP 条目", "${state.friends.count { it.hasIp }}")
                    KeyValue("已解析归属地", "${state.friends.count { it.area.isNotBlank() }}")
                    Spacer(Modifier.height(12.dp))
                    MiuixButton(
                        text = "拉取 buddy 表",
                        onClick = { scope.launch { state.loadFriends() } },
                        enabled = !state.busy,
                        colors = ButtonDefaults.buttonColorsPrimary(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        item {
            SectionTitle("能做的事")
            GroupCard {
                Column {
                    Bullet("好友 / 待审申请 / 关注对象的 IP 与设备指纹")
                    Bullet("任意迷你号资料卡（无 IP，服务端已过滤）")
                    Bullet("关注 → 读 baseinfo → 取关回滚的反查链路")
                    Bullet("IP 归属地 + 天网地图落点")
                }
            }
        }

        item {
            Spacer(Modifier.height(10.dp))
            TextButton(
                text = "退出登录",
                onClick = { state.logout() },
                colors = ButtonDefaults.textButtonColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Bullet(text: String) {
    androidx.compose.foundation.layout.Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
    ) {
        Text("· ", style = MiuixTheme.textStyles.body2, color = MiuixTheme.colorScheme.primary)
        Text(
            text = text,
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceContainer,
        )
    }
}
