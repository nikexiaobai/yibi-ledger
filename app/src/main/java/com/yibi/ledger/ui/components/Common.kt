package com.yibi.ledger.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yibi.ledger.domain.Category
import com.yibi.ledger.domain.Money
import com.yibi.ledger.ui.theme.LedgerColors
import com.yibi.ledger.ui.theme.LedgerTheme
import com.yibi.ledger.ui.theme.LedgerType

@Composable
fun SealBadge(
    category: Category,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    solid: Boolean = false,
) {
    val colors = LedgerTheme.colors
    val uncategorized = category.id.isEmpty()
    val mineral = if (uncategorized) colors.inkTertiary else colors.mineral(category.color)
    val shape = RoundedCornerShape(size * 0.22f)
    val glyphSize = with(LocalDensity.current) { (size * 0.49f).toSp() }
    val rotation = remember(category.id) { sealRotation(category.id) }
    val bg = when {
        solid -> mineral
        uncategorized -> colors.sunken
        else -> colors.sealSoft(mineral)
    }
    val borderColor = when {
        solid -> Color.Transparent
        uncategorized -> colors.ruleStrong
        else -> colors.sealBorder(mineral)
    }
    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer { rotationZ = if (size >= 28.dp && !solid) rotation else 0f }
            .clip(shape)
            .background(bg, shape)
            .border(1.dp, borderColor, shape),
        contentAlignment = Alignment.Center,
    ) {
        if (size >= 28.dp && !solid) {
            Box(
                modifier = Modifier
                    .padding(size * 0.085f)
                    .fillMaxSize()
                    .border(0.75.dp, colors.sealBorder(mineral), RoundedCornerShape(size * 0.22f - 2.dp))
            )
        }
        Text(
            text = category.sealChar,
            color = if (solid) colors.onPrimary else mineral,
            fontSize = glyphSize,
            lineHeight = glyphSize,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.SansSerif,
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.Center,
            modifier = Modifier.clearAndSetSemantics { },
        )
    }
}

private fun sealRotation(id: String): Float {
    if (id.isEmpty()) return 0f
    val angles = floatArrayOf(-2f, -1f, 0f, 1f, 2f)
    return angles[(id.hashCode() and 0x7fffffff) % angles.size]
}

@Composable
fun LedgerButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    container: Color? = null,
    content: Color? = null,
    border: Color? = null,
    leadingIcon: ImageVector? = null,
    minHeight: Dp = 52.dp,
) {
    val colors = LedgerTheme.colors
    val bg = when {
        !enabled -> colors.sunken
        container != null -> container
        else -> colors.cinnabar
    }
    val fg = when {
        !enabled -> colors.inkTertiary
        content != null -> content
        else -> colors.onPrimary
    }
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = minHeight),
        shape = RoundedCornerShape(12.dp),
        color = bg,
        contentColor = fg,
        border = border?.let { BorderStroke(1.dp, it) },
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = fg,
                )
                Box(Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = LedgerType.Button,
                color = fg,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
) = LedgerButton(
    text = text,
    onClick = onClick,
    modifier = modifier,
    enabled = enabled,
    container = LedgerTheme.colors.cinnabar,
    content = LedgerTheme.colors.onPrimary,
    leadingIcon = leadingIcon,
)

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
) {
    val colors = LedgerTheme.colors
    LedgerButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        container = Color.Transparent,
        content = if (enabled) colors.ink else colors.inkTertiary,
        border = if (enabled) colors.ruleStrong else colors.rule,
        leadingIcon = leadingIcon,
    )
}

@Composable
fun DangerButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) = LedgerButton(
    text = text,
    onClick = onClick,
    modifier = modifier,
    enabled = enabled,
    container = LedgerTheme.colors.error,
    content = LedgerTheme.colors.onPrimary,
)

@Composable
fun TextButtonAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color? = null,
    enabled: Boolean = true,
) {
    val colors = LedgerTheme.colors
    val fg = when {
        !enabled -> colors.inkTertiary
        color != null -> color
        else -> colors.cinnabarDeep
    }
    Box(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = text, style = LedgerType.Button.copy(fontSize = 14.sp), color = fg)
    }
}

@Composable
fun IconAction(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = LedgerTheme.colors.ink,
    enabled: Boolean = true,
) {
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick, role = Role.Button)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) tint else tint.copy(alpha = 0.28f),
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
fun <T> LedgerSegmentedControl(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    equalWidth: Boolean = true,
    selectedContainer: Color? = null,
    selectedContent: Color? = null,
) {
    val colors = LedgerTheme.colors
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(colors.sunken)
            .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for ((value, label) in options) {
            val isSelected = value == selected
            val bg by animateColorAsState(
                targetValue = if (isSelected) (selectedContainer ?: colors.ink) else Color.Transparent,
                animationSpec = tween(160),
                label = "segmentBg",
            )
            val fg by animateColorAsState(
                targetValue = when {
                    isSelected -> selectedContent ?: colors.paper
                    else -> colors.inkSecondary
                },
                animationSpec = tween(160),
                label = "segmentFg",
            )
            Box(
                modifier = Modifier
                    .then(if (equalWidth) Modifier.weight(1f) else Modifier)
                    .heightIn(min = 36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(bg)
                    .clickable(role = Role.Tab) { onSelect(value) }
                    .semantics { this.selected = isSelected }
                    .padding(horizontal = if (equalWidth) 10.dp else 14.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                val labelStyle = LedgerType.Label.copy(
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    textAlign = TextAlign.Center,
                )
                if (equalWidth) {
                    AutoSizeText(
                        text = label,
                        style = labelStyle,
                        color = fg,
                        modifier = Modifier.fillMaxWidth(),
                        minFontSize = 8.sp,
                        maxLines = 1,
                    )
                } else {
                    Text(
                        text = label,
                        style = labelStyle,
                        color = fg,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

@Composable
fun LedgerChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = LedgerTheme.colors
    val bg = if (selected) colors.cinnabarSoft else colors.card
    val border = if (selected) colors.cinnabar else colors.rule
    val fg = if (selected) colors.cinnabarDeep else colors.inkSecondary
    Row(
        modifier = modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(if (selected) 1.5.dp else 1.dp, border, RoundedCornerShape(10.dp))
            .clickable(role = Role.Button) { onClick() }
            .semantics { this.selected = selected }
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (leading != null) leading()
        Text(
            text = text,
            style = LedgerType.Label.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
            color = fg,
            maxLines = 2,
        )
        if (trailing != null) trailing()
    }
}

@Composable
fun Hairline(modifier: Modifier = Modifier, color: Color = LedgerTheme.colors.rule) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(color)
    )
}

@Composable
fun DottedDivider(modifier: Modifier = Modifier, insetStart: Dp = 52.dp) {
    val colors = LedgerTheme.colors
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = insetStart)
            .height(1.dp)
    ) {
        drawLine(
            color = colors.ink.copy(alpha = 0.14f),
            start = Offset(0f, size.height / 2f),
            end = Offset(size.width, size.height / 2f),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 4.dp.toPx())),
        )
    }
}

@Composable
fun SectionTitle(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = title, style = LedgerType.H2, color = LedgerTheme.colors.ink)
        if (trailing != null) trailing()
    }
}

/** Large stamp-like empty-state illustration: rounded square outline with slight rotation. */
@Composable
fun EmptySeal(
    char: String,
    modifier: Modifier = Modifier,
    size: Dp = 72.dp,
    color: Color = LedgerTheme.colors.cinnabar,
) {
    Canvas(
        modifier = modifier
            .size(size)
            .graphicsLayer { rotationZ = -4f }
            .clearAndSetSemantics { }
    ) {
        val stroke = 2.dp.toPx()
        val inset = stroke
        drawRoundRect(
            color = color.copy(alpha = 0.72f),
            topLeft = Offset(inset, inset),
            size = Size(this.size.width - inset * 2, this.size.height - inset * 2),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.toPx() * 0.14f, size.toPx() * 0.14f),
            style = Stroke(
                width = stroke,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()), 2f),
            ),
        )
        drawRoundRect(
            color = color.copy(alpha = 0.3f),
            topLeft = Offset(inset * 2.5f, inset * 2.5f),
            size = Size(this.size.width - inset * 5, this.size.height - inset * 5),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.toPx() * 0.1f, size.toPx() * 0.1f),
            style = Stroke(width = 1.dp.toPx()),
        )
    }
}

@Composable
fun EmptySealComposite(
    char: String,
    modifier: Modifier = Modifier,
    size: Dp = 72.dp,
    color: Color = LedgerTheme.colors.cinnabar,
) {
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        EmptySeal(char = char, size = size, color = color)
        val glyphSize = with(LocalDensity.current) { (size * 0.44f).toSp() }
        Text(
            text = char,
            color = color,
            fontSize = glyphSize,
            lineHeight = glyphSize,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .graphicsLayer { rotationZ = -4f }
                .clearAndSetSemantics { },
        )
    }
}

/**
 * Fits a large currency amount into the available width by shrinking the typographic base size.
 * Never truncates or ellipsizes the money.
 */
@Composable
fun AutoSizeAmount(
    cents: Long,
    modifier: Modifier = Modifier,
    baseColor: Color = LedgerTheme.colors.ink,
    symbolColor: Color = LedgerTheme.colors.inkSecondary,
    fractionColor: Color = LedgerTheme.colors.inkTertiary,
    maxBaseSp: Float = 40f,
    minBaseSp: Float = 20f,
    accessibilityLabel: String? = null,
) {
    val colors = LedgerTheme.colors
    val (_, whole, frac) = Money.splitForDisplay(cents)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val maxWidthPx = constraints.maxWidth
        val chosen = remember(whole, frac, maxWidthPx, density.fontScale, maxBaseSp, minBaseSp) {
            if (maxWidthPx <= 0 || maxWidthPx == Int.MAX_VALUE) return@remember maxBaseSp
            var size = maxBaseSp
            while (size > minBaseSp) {
                val measured = measurer.measure(
                    text = buildAmountString(whole, frac, size),
                    style = LedgerType.DisplayXL.copy(
                        fontSize = size.sp,
                        lineHeight = (size * 1.16f).sp,
                        color = baseColor,
                    ),
                    maxLines = 1,
                    softWrap = false,
                    density = density,
                )
                if (measured.size.width <= maxWidthPx) break
                size -= 1f
            }
            size
        }
        val text = remember(whole, frac, chosen, baseColor, symbolColor, fractionColor) {
            buildAnnotatedString {
                withStyle(SpanStyle(color = symbolColor, fontSize = (chosen * 0.55f).sp)) { append("¥") }
                withStyle(SpanStyle(color = baseColor, fontSize = chosen.sp)) { append(whole) }
                withStyle(SpanStyle(color = fractionColor, fontSize = (chosen * 0.62f).sp)) { append(".") ; append(frac) }
            }
        }
        Text(
            text = text,
            style = LedgerType.DisplayXL.copy(
                fontSize = chosen.sp,
                lineHeight = (chosen * 1.16f).sp,
            ),
            maxLines = 1,
            softWrap = false,
            modifier = if (accessibilityLabel != null) {
                Modifier.semantics { contentDescription = accessibilityLabel }
            } else {
                Modifier.clearAndSetSemantics { }
            },
        )
    }
}

private fun buildAmountString(whole: String, frac: String, base: Float): AnnotatedString = buildAnnotatedString {
    withStyle(SpanStyle(fontSize = (base * 0.55f).sp)) { append("¥") }
    withStyle(SpanStyle(fontSize = base.sp)) { append(whole) }
    withStyle(SpanStyle(fontSize = (base * 0.62f).sp)) { append("."); append(frac) }
}

@Composable
fun MoneyAmountText(
    cents: Long,
    type: com.yibi.ledger.domain.EntryType?,
    modifier: Modifier = Modifier,
    style: TextStyle = LedgerType.NumeralS,
) {
    val colors = LedgerTheme.colors
    val color = when (type) {
        com.yibi.ledger.domain.EntryType.INCOME -> colors.pine
        com.yibi.ledger.domain.EntryType.EXPENSE -> colors.cinnabar
        null -> if (cents < 0) colors.cinnabarDeep else colors.ink
    }
    val prefix = when (type) {
        com.yibi.ledger.domain.EntryType.INCOME -> "+"
        com.yibi.ledger.domain.EntryType.EXPENSE -> "−"
        null -> when {
            cents > 0 -> "+"
            cents < 0 -> ""
            else -> ""
        }
    }
    val text = if (type == null) {
        if (cents == 0L) "¥0.00" else prefix + Money.format(cents, symbol = true)
    } else {
        prefix + Money.format(kotlin.math.abs(cents), symbol = true)
    }
    Text(
        text = text,
        style = style,
        color = color,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
        modifier = modifier,
    )
}

/**
 * Shrinks a single-line text down to fit its max width (down to [minFontSize]), never ellipsizing.
 */
@Composable
fun AutoSizeText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    minFontSize: TextUnit = 10.sp,
    maxLines: Int = 1,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(modifier = modifier) {
        val maxWidthPx = constraints.maxWidth
        val maxSize = style.fontSize.value
        val minSize = minFontSize.value.coerceAtMost(maxSize)
        val chosen = remember(text, maxWidthPx, density.fontScale, maxSize, minSize, style) {
            if (maxWidthPx <= 0 || maxWidthPx == Int.MAX_VALUE) return@remember maxSize
            var size = maxSize
            while (size > minSize) {
                val measured = measurer.measure(
                    text = text,
                    style = style.copy(fontSize = size.sp, color = color),
                    maxLines = maxLines,
                    softWrap = false,
                    density = density,
                )
                if (measured.size.width <= maxWidthPx) break
                size -= 0.5f
            }
            size
        }
        Text(
            text = text,
            style = style.copy(fontSize = chosen.sp, color = color),
            maxLines = maxLines,
            softWrap = false,
            overflow = TextOverflow.Clip,
            textAlign = style.textAlign,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

fun formatPercent(percent: Float): String = when {
    percent <= 0f -> "0%"
    percent < 0.01f -> "<1%"
    else -> "${(percent * 100f + 0.5f).toInt()}%"
}

/** Small colored dot used in legends and status rows. */
@Composable
fun ColorDot(color: Color, size: Dp = 6.dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(color)
    )
}
