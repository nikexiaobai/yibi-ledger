package com.yibi.ledger.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yibi.ledger.BuildConfig
import com.yibi.ledger.data.UpdateState
import com.yibi.ledger.ui.components.PrimaryButton
import com.yibi.ledger.ui.components.TextButtonAction
import com.yibi.ledger.ui.theme.LedgerTheme
import com.yibi.ledger.ui.theme.LedgerType
import kotlin.math.roundToInt

@Composable
internal fun UpdateCard(
    state: UpdateState,
    onCheck: () -> Unit,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LedgerTheme.colors
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp, 18.dp, 18.dp, 6.dp),
        color = colors.card,
        contentColor = colors.ink,
        border = BorderStroke(1.dp, colors.rule),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(colors.sunken),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = colors.inkSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "检查更新",
                        style = LedgerType.H3.copy(fontWeight = FontWeight.Medium),
                        color = colors.ink,
                    )
                    Text(
                        text = "当前版本 v${BuildConfig.VERSION_NAME} · 安装包来自 GitHub Releases",
                        style = LedgerType.Meta,
                        color = colors.inkTertiary,
                    )
                }
                when (state) {
                    UpdateState.Checking -> Text(
                        text = "检查中…",
                        style = LedgerType.Meta,
                        color = colors.inkTertiary,
                    )
                    is UpdateState.Downloading -> Text(
                        text = "${(state.fraction * 100).roundToInt()}%",
                        style = LedgerType.Label,
                        color = colors.cinnabarDeep,
                    )
                    else -> TextButtonAction(text = "检查", onClick = onCheck)
                }
            }

            when (state) {
                is UpdateState.Available -> {
                    Spacer(Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(colors.rule.copy(alpha = 0.8f)),
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "发现新版本 v${state.version}",
                        style = LedgerType.H3.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.ink,
                    )
                    if (state.notes.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = formatReleaseNotes(state.notes),
                            style = LedgerType.Label,
                            color = colors.inkSecondary,
                            maxLines = 6,
                            overflow = TextOverflow.Ellipsis,
                            lineHeight = 20.sp,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    PrimaryButton(
                        text = if (state.sizeBytes > 0) "下载更新（${formatBytes(state.sizeBytes)}）" else "下载更新",
                        onClick = onDownload,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                is UpdateState.Downloading -> {
                    Spacer(Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(colors.sunken),
                    ) {
                        if (state.fraction > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(state.fraction.coerceIn(0f, 1f))
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(colors.cinnabar),
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "正在下载 v${state.version} · ${formatBytes(state.downloadedBytes)} / ${formatBytes(state.totalBytes)}",
                        style = LedgerType.Meta,
                        color = colors.inkTertiary,
                    )
                }
                is UpdateState.ReadyToInstall -> {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "新版本 v${state.version} 已下载",
                        style = LedgerType.H3.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.ink,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "点安装更新，并在系统弹窗中确认；如果尚未允许安装未知应用，会先跳转到系统设置。",
                        style = LedgerType.Meta,
                        color = colors.inkTertiary,
                    )
                    Spacer(Modifier.height(10.dp))
                    PrimaryButton(
                        text = "安装更新",
                        onClick = onInstall,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                is UpdateState.Failed -> {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = state.message,
                            style = LedgerType.Label,
                            color = colors.error,
                            modifier = Modifier.weight(1f),
                        )
                        if (state.canRetryDownload) {
                            TextButtonAction(text = "重试下载", onClick = onDownload)
                        }
                    }
                }
                UpdateState.UpToDate -> {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "当前已是最新版本",
                        style = LedgerType.Meta,
                        color = colors.pine,
                    )
                }
                UpdateState.Idle, UpdateState.Checking -> Unit
            }
        }
    }
}

private fun formatReleaseNotes(raw: String): String = raw.lines().joinToString("\n") { line ->
    line.trimStart()
        .removePrefix("### ")
        .removePrefix("## ")
        .removePrefix("# ")
        .replace("**", "")
        .replace("`", "")
}.trim()

private fun formatBytes(bytes: Long): String = when {
    bytes <= 0L -> "0 MB"
    bytes >= 1024L * 1024L -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> "%.0f KB".format(bytes / 1024.0)
    else -> "$bytes B"
}
