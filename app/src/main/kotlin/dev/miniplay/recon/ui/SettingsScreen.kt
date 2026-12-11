package dev.miniplay.recon.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.miniplay.recon.core.AppState
import dev.miniplay.recon.core.formatTs
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.File

@Composable
fun SettingsScreen(state: AppState) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var confirmClear by remember { mutableStateOf(false) }
    val sess = state.session

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            SectionTitle("会话")
            GroupCard {
                Column {
                    KeyValue("迷你号", sess?.uin?.toString() ?: "-")
                    KeyValue("昵称", sess?.nickname?.ifBlank { "-" } ?: "-")
                    KeyValue("登录时间", formatTs(sess?.loginAt))
                    KeyValue("token", "…${sess?.token?.takeLast(12) ?: "-"}")
                    KeyValue("s2t", sess?.s2t?.ifBlank { "-" } ?: "-")
                    Spacer(Modifier.height(12.dp))
                    MiuixButton(
                        text = "刷新 s2/s2t",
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
            SectionTitle("数据")
            GroupCard {
                Column {
                    KeyValue("导出目录", File(context.getExternalFilesDir(null), "exports").absolutePath)
                    KeyValue("会话存储", "应用私有 SharedPreferences")
                    KeyValue("备份", "已关闭（allowBackup=false）")
                }
            }
        }

        item {
            SectionTitle("关于")
            GroupCard {
                Column {
                    Text("迷你天网 1.0.0", style = MiuixTheme.textStyles.title4)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Miuix 0.9.5-rc02 · 登录 man_machine/login_v3 · conn 逻辑服 RPC",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Spacer(Modifier.height(8.dp))
                    KeyValue("账号接口", "agg.mini1.cn / wskacchm.mini1.cn")
                    KeyValue("好友服", "shequ.mini1.cn:8081")
                    KeyValue("归属地", "ip-api（市级）")
                    KeyValue("地图底图", "高德栅格瓦片")
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }

    OverlayDialog(
        show = confirmClear,
        title = "清除会话？",
        summary = "token 与 s2/s2t 会被删除，需要重新输入账号密码登录。",
        onDismissRequest = { confirmClear = false },
    ) {
        androidx.compose.foundation.layout.Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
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
