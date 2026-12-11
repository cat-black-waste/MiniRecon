package dev.miniplay.recon.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonColors
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 分组标题：SmallTitle 必须紧贴 Card 上方，缩放后不重复加空行 */
@Composable
fun SectionTitle(text: String) {
    top.yukonga.miuix.kmp.basic.SmallTitle(text)
}

/** 一组带外框的卡片容器，左右 12dp 是 Miuix 的分组规范 */
@Composable
fun GroupCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        cornerRadius = 16.dp,
        insideMargin = PaddingValues(16.dp),
    ) { content() }
}

@Composable
fun KeyValue(label: String, value: String, valueColor: Color? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = value.ifBlank { "-" },
            style = MiuixTheme.textStyles.body2,
            color = valueColor ?: MiuixTheme.colorScheme.onSurfaceContainer,
        )
    }
}

@Composable
fun Tag(text: String, tone: Tone = Tone.Neutral) {
    val colors = MiuixTheme.colorScheme
    val bg = when (tone) {
        Tone.Neutral -> colors.secondaryContainer
        Tone.Primary -> colors.primary.copy(alpha = 0.16f)
        Tone.Danger -> colors.error.copy(alpha = 0.16f)
    }
    val fg = when (tone) {
        Tone.Neutral -> colors.onSecondaryContainer
        Tone.Primary -> colors.primary
        Tone.Danger -> colors.error
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(text = text, style = MiuixTheme.textStyles.footnote2, color = fg)
    }
}

enum class Tone { Neutral, Primary, Danger }

@Composable
fun StatusDot(color: Color, size: Int = 9) {
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(color),
    )
}

@Composable
fun SectionGap(height: Int = 12) {
    Spacer(Modifier.height(height.dp))
}

@Composable
fun RowGap(width: Int = 8) {
    Spacer(Modifier.width(width.dp))
}

@Composable
fun EmptyHint(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

@Composable
fun ActionRow(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) { content() }
}

@Composable
fun ColumnGap(height: Int = 8) {
    Spacer(Modifier.height(height.dp))
}

/**
 * 带文字按钮的薄封装：Miuix 的 Button 只接受 content lambda，
 * 这里统一成 text + onClick，避免每个调用点重复三行。
 */
@Composable
fun MiuixButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
) {
    Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        colors = colors,
    ) {
        Text(text = text, style = MiuixTheme.textStyles.button)
    }
}
