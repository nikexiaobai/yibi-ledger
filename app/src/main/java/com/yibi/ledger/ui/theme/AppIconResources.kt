package com.yibi.ledger.ui.theme

import com.yibi.ledger.R
import com.yibi.ledger.domain.AppIconStyle

val AppIconStyle.iconBackgroundRes: Int
    get() = when (this) {
        AppIconStyle.CINNABAR -> R.drawable.ic_launcher_background
        AppIconStyle.INDIGO -> R.drawable.ic_launcher_background_indigo
        AppIconStyle.PINE -> R.drawable.ic_launcher_background_pine
        AppIconStyle.WISTERIA -> R.drawable.ic_launcher_background_wisteria
        AppIconStyle.TEAL -> R.drawable.ic_launcher_background_teal
        AppIconStyle.INK -> R.drawable.ic_launcher_background_ink
    }

val AppIconStyle.iconForegroundRes: Int
    get() = when (this) {
        AppIconStyle.CINNABAR -> R.drawable.ic_launcher_foreground
        AppIconStyle.INDIGO -> R.drawable.ic_launcher_foreground_indigo
        AppIconStyle.PINE -> R.drawable.ic_launcher_foreground_pine
        AppIconStyle.WISTERIA -> R.drawable.ic_launcher_foreground_wisteria
        AppIconStyle.TEAL -> R.drawable.ic_launcher_foreground_teal
        AppIconStyle.INK -> R.drawable.ic_launcher_foreground_ink
    }
