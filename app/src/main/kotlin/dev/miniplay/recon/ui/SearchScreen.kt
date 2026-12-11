package dev.miniplay.recon.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.miniplay.recon.core.AppState
import dev.miniplay.recon.core.FriendRow
import dev.miniplay.recon.core.maskIp
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 搜索页：按昵称或迷你号在已加载的 buddy 表里检索。
 *
 * 上半是横向展览页（一屏一张大卡，左右滑动），下半是紧凑列表；
 * 点任意卡片进玩家详细页。名称检索是本地过滤 —— 服务端没有按昵称
 * 反查号和公开接口。
 */
@Composable
fun SearchScreen(state: AppState) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }

    val results = remember(query, state.friends) {
        val key = query.trim()
        if (key.isEmpty()) {
            state.friends
        } else {
            state.friends.filter { row ->
                row.nickname.contains(key, ignoreCase = true) ||
                    row.uin.toString().contains(key)
            }
        }
    }

    val pagerState = rememberPagerState(pageCount = { results.size })

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            GroupCard {
                Column {
                    TextField(
                        value = query,
                        onValueChange = { query = it },
                        label = "搜索昵称或迷你号",
                        useLabelAsPlaceholder = true,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "在已拉取的 buddy 表里过滤：命中 ${results.size} / ${state.friends.size}",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        }

        if (results.isEmpty()) {
            item { EmptyHint("没有匹配的玩家，先去「天网」拉一次 buddy 表") }
        } else {
            item {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalPager(
                        state = pagerState,
                        contentPadding = PaddingValues(horizontal = 24.dp),
                        pageSpacing = 12.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) { page ->
                        val row = results[page]
                        ExhibitCard(row = row) {
                            scope.launch { state.openPlayer(row.uin) }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = "${pagerState.currentPage + 1} / ${results.size} · 左右滑动查看",
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }

            item {
                SectionTitle("全部结果")
            }
            items(results, key = { it.uin }) { row ->
                ResultRow(row) { scope.launch { state.openPlayer(row.uin) } }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

/** 展览卡：大头像 + 名称 + 关系 + IP 摘要，整张卡可点 */
@Composable
private fun ExhibitCard(row: FriendRow, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        cornerRadius = 24.dp,
        insideMargin = PaddingValues(20.dp),
        onClick = onClick,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(url = row.avatar, fallback = row.nickname, size = 64, corner = 20)
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = row.nickname.ifBlank { "迷你号 ${row.uin}" },
                        style = MiuixTheme.textStyles.title3,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "迷你号 ${row.uin} · Lv ${row.level}",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
                if (row.relation != 0) {
                    Tag(row.relationText, if (row.relation and 64 != 0) Tone.Danger else Tone.Primary)
                }
            }
            Spacer(Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MiuixTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Column {
                    KeyValue("IP", maskIp(row.ip))
                    KeyValue("归属地", row.area.ifBlank { "解析中" })
                    KeyValue("机型", row.model.ifBlank { "-" } + " · " + row.system.ifBlank { "-" })
                }
            }
            Spacer(Modifier.height(12.dp))
            MiuixButton(
                text = "查看详细页",
                onClick = onClick,
                colors = ButtonDefaults.buttonColorsPrimary(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** 紧凑结果行 */
@Composable
private fun ResultRow(row: FriendRow, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 3.dp),
        cornerRadius = 14.dp,
        insideMargin = PaddingValues(12.dp),
        onClick = onClick,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(url = row.avatar, fallback = row.nickname, size = 42, corner = 12)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.nickname.ifBlank { "迷你号 ${row.uin}" },
                    style = MiuixTheme.textStyles.body1,
                )
                Text(
                    text = "${row.uin} · ${maskIp(row.ip)} · ${row.area.ifBlank { "无归属地" }}",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            if (row.relation != 0) {
                Tag(row.relationText, Tone.Neutral)
            }
        }
    }
}
