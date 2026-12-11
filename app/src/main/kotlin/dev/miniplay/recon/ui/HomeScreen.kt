package dev.miniplay.recon.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.miniplay.recon.core.AppState
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun HomeScreen(state: AppState) {
    val sess = state.session

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            SectionTitle("账号")
            GroupCard {
                Column {
                    Text(
                        text = sess?.nickname?.ifBlank { "迷你号 ${sess.uin}" } ?: "未登录",
                        style = MiuixTheme.textStyles.title2,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "迷你号 ${sess?.uin ?: "-"} · Lv ${sess?.level ?: 0}",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        }

        item {
            SectionTitle("天网")
            GroupCard {
                Column {
                    KeyValue("buddy 条目", "${state.friends.size}")
                    KeyValue("带 IP", "${state.friends.count { it.hasIp }}")
                    KeyValue("已定位", "${state.friends.count { it.area.isNotBlank() }}")
                    Spacer(Modifier.height(12.dp))
                    MiuixButton(
                        text = "拉取 buddy 表",
                        onClick = { state.launch { state.loadFriends() } },
                        enabled = !state.busy,
                        colors = ButtonDefaults.buttonColorsPrimary(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        item {
            Spacer(Modifier.height(16.dp))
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