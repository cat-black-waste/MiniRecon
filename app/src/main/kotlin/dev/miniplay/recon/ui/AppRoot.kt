package dev.miniplay.recon.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import dev.miniplay.recon.core.AppState
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.File
import top.yukonga.miuix.kmp.icon.extended.Folder
import top.yukonga.miuix.kmp.icon.extended.Home
import top.yukonga.miuix.kmp.icon.extended.MapAlbum
import top.yukonga.miuix.kmp.icon.extended.Settings
import top.yukonga.miuix.kmp.theme.MiuixTheme

private data class Tab(
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
)

private val tabs = listOf(
    Tab("概览", MiuixIcons.Home),
    Tab("天网", MiuixIcons.Folder),
    Tab("搜索", MiuixIcons.File),
    Tab("地图", MiuixIcons.MapAlbum),
    Tab("设置", MiuixIcons.Settings),
)

@Composable
fun AppRoot(state: AppState) {
    val toast = state.toast
    LaunchedEffect(toast) {
        if (toast != null) {
            delay(2600)
            state.toast = null
        }
    }

    if (!state.loggedIn) {
        LoginScreen(state)
        return
    }

    // 预览式转场：详情从列表里放大进入，返回时收回，避免生硬闪切
    val showDetail = state.detail != null
    AnimatedContent(
        targetState = showDetail,
        transitionSpec = {
            if (targetState) {
                (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                    scaleIn(
                        initialScale = 0.94f,
                        animationSpec = tween(340, easing = FastOutSlowInEasing),
                    )).togetherWith(fadeOut(tween(150)))
            } else {
                (fadeIn(tween(200, easing = FastOutSlowInEasing)) +
                    scaleIn(initialScale = 1.015f, animationSpec = tween(240, easing = FastOutSlowInEasing)))
                    .togetherWith(
                        fadeOut(tween(170)) +
                            scaleOut(targetScale = 0.95f, animationSpec = tween(200, easing = FastOutSlowInEasing)),
                    )
            }
        },
        label = "detail",
    ) { detailVisible ->
        if (detailVisible) {
            val player = state.detail
            if (player != null) {
                PlayerScreen(state, player)
            }
        } else {
            MainShell(state)
        }
    }

    if (toast != null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(bottom = 96.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Text(
                text = toast,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(MiuixTheme.colorScheme.secondaryContainer)
                    .padding(horizontal = 18.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun MainShell(state: AppState) {
    var tab by rememberSaveable { mutableIntStateOf(0) }

    Scaffold(
        topBar = { TopAppBar(title = "迷你天网 · ${tabs[tab].label}") },
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { index, item ->
                    NavigationBarItem(
                        selected = tab == index,
                        onClick = { tab = index },
                        icon = item.icon,
                        label = item.label,
                    )
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MiuixTheme.colorScheme.background),
        ) {
            when (tab) {
                0 -> HomeScreen(state)
                1 -> SkyScreen(state)
                2 -> SearchScreen(state)
                3 -> MapScreen(state)
                else -> SettingsScreen(state)
            }

            if (state.busy) {
                BusyBar(state.busyText)
            }
        }
    }
}

@Composable
private fun BusyBar(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .padding(top = 8.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MiuixTheme.colorScheme.surfaceContainer)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Text(
                text = if (text.isBlank()) "处理中…" else text,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.primary,
            )
        }
    }
}
