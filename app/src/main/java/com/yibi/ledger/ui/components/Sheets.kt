package com.yibi.ledger.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.yibi.ledger.ui.theme.LedgerTheme
import com.yibi.ledger.ui.theme.LedgerType

/** Called whenever a modal sheet or dialog opens so the host can dismiss any floating snackbar. */
val LocalDismissSnackbar = staticCompositionLocalOf<() -> Unit> { {} }

/**
 * Custom modal bottom sheet rendered at the root of the app. Keeping sheets as in-tree overlays
 * lets us show nested pickers/stages (category picker, calendar, new category) without stacking
 * multiple dialog windows.
 */
@Composable
fun ModalSheet(
    onDismiss: (() -> Unit)?,
    modifier: Modifier = Modifier,
    tall: Boolean = false,
    showHandle: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LedgerTheme.colors
    val dismissSnackbar = LocalDismissSnackbar.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        dismissSnackbar()
        // Never leave an obscured field focused underneath the sheet (typing would silently edit it).
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }
    BackHandler(enabled = onDismiss != null) { onDismiss?.invoke() }
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.scrim)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = onDismiss != null,
                ) { onDismiss?.invoke() }
        )
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .then(if (tall) Modifier.fillMaxHeight(0.94f) else Modifier)
                .imePadding(),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = colors.card,
            contentColor = colors.ink,
            tonalElevation = 0.dp,
            shadowElevation = 24.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (tall) Modifier.fillMaxHeight() else Modifier)
                    .navigationBarsPadding()
            ) {
                if (showHandle) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp, bottom = 2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 36.dp, height = 4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(colors.ruleStrong)
                        )
                    }
                }
                content()
            }
        }
    }
}

@Composable
fun SheetHeader(
    title: String,
    onClose: (() -> Unit)?,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    val colors = LedgerTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 12.dp, top = 10.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(10.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = LedgerType.H2, color = colors.ink)
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(text = subtitle, style = LedgerType.Label, color = colors.inkSecondary)
            }
        }
        if (onClose != null) {
            IconAction(
                icon = Icons.Rounded.Close,
                contentDescription = "关闭",
                onClick = onClose,
                tint = colors.inkSecondary,
            )
        }
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismissLabel: String = "取消",
    destructive: Boolean = false,
    extraContent: (@Composable () -> Unit)? = null,
) {
    val colors = LedgerTheme.colors
    val dismissSnackbar = LocalDismissSnackbar.current
    LaunchedEffect(Unit) { dismissSnackbar() }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 28.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth(),
                shape = RoundedCornerShape(22.dp, 22.dp, 22.dp, 6.dp),
                color = colors.card,
                contentColor = colors.ink,
                tonalElevation = 0.dp,
                shadowElevation = 16.dp,
            ) {
                Column(modifier = Modifier.padding(horizontal = 22.dp, vertical = 20.dp)) {
                    Text(text = title, style = LedgerType.H2, color = colors.ink)
                    Spacer(Modifier.height(10.dp))
                    Text(text = message, style = LedgerType.Body, color = colors.inkSecondary)
                    if (extraContent != null) {
                        Spacer(Modifier.height(12.dp))
                        extraContent()
                    }
                    Spacer(Modifier.height(20.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    ) {
                        TextButtonAction(
                            text = dismissLabel,
                            onClick = onDismiss,
                            color = colors.inkSecondary,
                        )
                        LedgerButton(
                            text = confirmLabel,
                            onClick = onConfirm,
                            container = if (destructive) colors.error else colors.cinnabar,
                            content = colors.onPrimary,
                            minHeight = 44.dp,
                        )
                    }
                }
            }
        }
    }
}
