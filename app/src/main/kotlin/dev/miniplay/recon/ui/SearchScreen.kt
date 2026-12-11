package dev.miniplay.recon.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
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
import dev.miniplay.recon.core.SearchUser
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 搜索页：按昵称 / 关键词搜全服玩家（search_by_key type=player）。
 * 结果用横向展览页展示，点卡片或列表行进玩家详细页。
 */
@Composable
fun SearchScreen(state: AppState) {
    val scope = rememberCoroutineScope()
    var keyword by remember { mutableStateOf(state.searchKeyword) }
    val results = state.searchResults
    val pagerState = rememberPagerState(pageCount = { results.size.coerceAtLeast(0) })

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            GroupCard {
                Column {
                    TextField(
                        value = keyword,
                        onValueChange = { keyword = it },
                        label = "搜索昵称或关键词",
                        useLabelAsPlaceholder = true,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MiuixButton(
                            text = if (state.busy) "搜索中…" else "搜索玩家",
                            onClick = {
                                if (keyword.isBlank()) {
                                    state.toast = "先输入昵称或关键词"
                                } else {
                                    // 先搜索；pageCount 为 0 时 scrollToPage 会抛异常并取消协程
                                    scope.launch {
                                        state.searchPlayers(keyword)
                                        if (state.searchResults.isNotEmpty()) {
                                            runCatching { pagerState.scrollToPage(0) }
                                        }
                                    }
                                }
                            },
                            enabled = !state.busy && keyword.isNotBlank(),
                            colors = ButtonDefaults.buttonColorsPrimary(),
                            modifier = Modifier.weight(1f),
                        )
                        MiuixButton(
                            text = "清空",
                            onClick = {
                                keyword = ""
                                state.clearSearch()
                            },
                            enabled = !state.busy,
                            colors = ButtonDefaults.buttonColors(),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "search_by_key type=player，全服按昵称模糊匹配；点结果进详细页可自动反查 IP",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        }

        if (results.isEmpty()) {
            item { EmptyHint("输入昵称搜索全服玩家，或去「天网」拉自己的 buddy 表") }
        } else {
            item {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalPager(
                        state = pagerState,
                        contentPadding = PaddingValues(horizontal = 24.dp),
                        pageSpacing = 12.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) { page ->
                        val user = results[page]
                        SearchExhibitCard(user = user) {
                            scope.launch { state.openPlayer(user.uin) }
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

            item { SectionTitle("全部命中") }
            items(results, key = { it.uin }) { user ->
                SearchResultRow(user) { scope.launch { state.openPlayer(user.uin) } }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun SearchExhibitCard(user: SearchUser, onClick: () -> Unit) {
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
                Avatar(url = user.avatar, fallback = user.nickname, size = 64, corner = 20)
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = user.nickname.ifBlank { "迷你号 ${user.uin}" },
                        style = MiuixTheme.textStyles.title3,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "迷你号 ${user.uin}" + if (user.level > 0) " · Lv ${user.level}" else "",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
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
                Text(
                    text = "点开详细页：资料卡 + 自动关注取 IP 后回滚",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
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

@Composable
private fun SearchResultRow(user: SearchUser, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 3.dp),
        cornerRadius = 14.dp,
        insideMargin = PaddingValues(12.dp),
        onClick = onClick,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(url = user.avatar, fallback = user.nickname, size = 42, corner = 12)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = user.nickname.ifBlank { "迷你号 ${user.uin}" },
                    style = MiuixTheme.textStyles.body1,
                )
                Text(
                    text = "${user.uin}" + if (user.level > 0) " · Lv ${user.level}" else "",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            Text(
                text = "详情 ›",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.primary,
            )
        }
    }
}
