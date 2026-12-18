package com.yibi.ledger.domain

/**
 * Mineral palette shared by category seals, charts and category pickers.
 * Values are the light-theme ARGB colors; dark-theme variants are mapped through [darkVariant].
 */
object MineralPalette {
    const val CINNABAR = 0xFFC2452D
    const val PINE = 0xFF2F6B57
    const val INDIGO = 0xFF35577A
    const val OCHRE = 0xFF9A6B22
    const val ROUGE = 0xFFA6515F
    const val AZURITE = 0xFF336B7E
    const val MOSS = 0xFF58672B
    const val WALNUT = 0xFF7C5A42
    const val PLUM = 0xFF6E4D73
    const val INK_GRAY = 0xFF6B6156

    val CHOICES: List<Long> = listOf(
        CINNABAR, PINE, INDIGO, OCHRE, ROUGE, AZURITE, MOSS, WALNUT, PLUM, INK_GRAY,
    )

    private val DARK_VARIANTS: Map<Long, Long> = mapOf(
        CINNABAR to 0xFFE0705B,
        PINE to 0xFF6FB79A,
        INDIGO to 0xFF7FA6CC,
        OCHRE to 0xFFD6AC68,
        ROUGE to 0xFFD48A96,
        AZURITE to 0xFF7DB9CC,
        MOSS to 0xFFA7B46A,
        WALNUT to 0xFFC39A7C,
        PLUM to 0xFFB991BF,
        INK_GRAY to 0xFFA99D8E,
    )

    fun darkVariant(lightColor: Long): Long = DARK_VARIANTS[lightColor] ?: lightColor

    fun nextUnused(used: Collection<Long>): Long = CHOICES.firstOrNull { it !in used } ?: INK_GRAY
}