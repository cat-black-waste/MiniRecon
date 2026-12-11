package dev.miniplay.recon.ui

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.miniplay.recon.core.AppState
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 天网地图：本地 assets 里的 leaflet 页面，按 IP 归属地落点 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MapScreen(state: AppState) {
    val scope = rememberCoroutineScope()
    // 读取版本号，Geo 缓存更新后触发重组并重新注入点位
    val version = state.mapVersion
    val points = state.mapPoints()

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "落点 ${points.size}",
                    style = MiuixTheme.textStyles.title4,
                )
                Text(
                    text = "取自 buddy 表 IP 的市级归属地",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            MiuixButton(
                text = "刷新数据",
                onClick = { scope.launch { state.loadFriends() } },
                enabled = !state.busy,
                colors = ButtonDefaults.buttonColors(),
            )
        }

        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = true
                    settings.allowContentAccess = true
                    webViewClient = WebViewClient()
                    loadUrl("file:///android_asset/map.html")
                }
            },
            update = { view ->
                if (points.isEmpty()) return@AndroidView
                val array = JSONArray()
                for (point in points) array.put(JSONObject(point as Map<*, *>))
                val payload = array.toString()
                // version 参与字符串，确保缓存刷新后一定会重新注入
                view.evaluateJavascript(
                    "window.setPoints && window.setPoints($payload); " +
                        "window.__v=$version;",
                    null,
                )
            },
        )
    }
}
