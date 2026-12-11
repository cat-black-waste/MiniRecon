package dev.miniplay.recon.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.miniplay.recon.core.AppState
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun SettingsScreen(state: AppState) {
    var confirmClear by remember { mutableStateOf(false) }
    val sess = state.session

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            SectionTitle("会话")
            GroupCard {
                Column {
                    KeyValue("迷你号", sess?.uin?.toString() ?: "-")
                    KeyValue("昵称", sess?.nickname?.ifBlank { "-" } ?: "-")
                    KeyValue(
                        "票据",
                        if (sess?.isSignFresh == true) "有效" else "将自动刷新",
                        if (sess?.isSignFresh == true) {
                            MiuixTheme.colorScheme.primary
                        } else {
                            MiuixTheme.colorScheme.onSurfaceVariantSummary
                        },
                    )
                    Spacer(Modifier.height(12.dp))
                    MiuixButton(
                        text = "刷新会话",
                        onClick = { state.launch { state.refreshSession() } },
                        enabled = !state.busy,
                        colors = ButtonDefaults.buttonColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    MiuixButton(
                        text = "清除会话并退出",
                        onClick = { confirmClear = true },
                        colors = ButtonDefaults.buttonColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        item {
            SectionTitle("关于")
            GroupCard {
                Column {
                    KeyValue("版本", "1.0.7")
                    KeyValue("界面", "Miuix 0.9.5-rc02")
                    KeyValue("搜索", "全服昵称模糊匹配")
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }

    OverlayDialog(
        show = confirmClear,
        title = "清除会话？",
        summary = "token 会被删除，需要重新输入账号密码。",
        onDismissRequest = { confirmClear = false },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TextButton(
                text = "取消",
                onClick = { confirmClear = false },
                colors = ButtonDefaults.textButtonColors(),
                modifier = Modifier.weight(1f),
            )
            TextButton(
                text = "清除",
                onClick = {
                    confirmClear = false
                    state.logout()
                    state.store.clear()
                },
                colors = ButtonDefaults.textButtonColorsPrimary(),
                modifier = Modifier.weight(1f),
            )
        }
    }
}
