package dev.miniplay.recon.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.miniplay.recon.core.Net
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.concurrent.ConcurrentHashMap

/**
 * 玩家头像：直接 OkHttp 拉 URL 解码，内存 LRU，避免为了几张图引入图片库。
 * 没有 URL 或加载失败时退化为昵称首字的圆形占位。
 */
private val avatarCache = ConcurrentHashMap<String, Bitmap>()

@Composable
fun Avatar(
    url: String,
    fallback: String,
    size: Int = 48,
    corner: Int = 14,
) {
    var bitmap by remember(url) { mutableStateOf(avatarCache[url]) }
    var failed by remember(url) { mutableStateOf(false) }

    LaunchedEffect(url) {
        if (url.isBlank() || avatarCache.containsKey(url)) return@LaunchedEffect
        try {
            val bytes = Net.getBytes(url)
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            if (decoded != null) {
                avatarCache[url] = decoded
                bitmap = decoded
            } else {
                failed = true
            }
        } catch (_: Exception) {
            failed = true
        }
    }

    val shape = RoundedCornerShape(corner.dp)
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(shape)
            .background(MiuixTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = fallback,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size.dp),
            )
        } else {
            Text(
                text = fallback.take(1).ifBlank { "?" },
                style = MiuixTheme.textStyles.title3.copy(fontWeight = FontWeight.Bold),
                color = MiuixTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}
