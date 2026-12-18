package com.yibi.ledger.domain

import java.time.LocalDate

enum class EntryType(val key: String, val label: String) {
    EXPENSE("expense", "支出"),
    INCOME("income", "收入");

    companion object {
        fun fromKey(key: String): EntryType = entries.firstOrNull { it.key == key } ?: EXPENSE
    }
}

enum class EntrySource(val key: String) {
    MANUAL("manual"),
    VOICE("voice"),
    TEXT("text"),
    NOTIFICATION("notification");

    companion object {
        fun fromKey(key: String): EntrySource = entries.firstOrNull { it.key == key } ?: MANUAL
    }
}

data class Category(
    val id: String,
    val name: String,
    val type: EntryType,
    /** Curated seal character; empty means derive from the first character of [name]. */
    val glyph: String = "",
    val color: Long = 0xFF6B6156,
    val keywords: List<String> = emptyList(),
    val isBuiltIn: Boolean = false,
    val sortOrder: Int = 0,
) {
    val sealChar: String
        get() = glyph.ifBlank {
            name.trim().firstOrNull { it.isLetterOrDigit() }?.toString()?.uppercase() ?: "账"
        }

    companion object {
        const val UNCATEGORIZED_ID = ""

        fun uncategorized(type: EntryType): Category = Category(
            id = UNCATEGORIZED_ID,
            name = "未分类",
            type = type,
            glyph = "未",
            color = 0xFF6B6156,
            keywords = emptyList(),
            isBuiltIn = false,
            sortOrder = Int.MAX_VALUE,
        )
    }
}

data class LedgerEntry(
    val id: Long = 0L,
    val type: EntryType,
    val amountCents: Long,
    val categoryId: String,
    val note: String,
    val occurredAt: Long,
    val createdAt: Long,
    val source: EntrySource = EntrySource.MANUAL,
    val rawText: String = "",
)

data class LearnedRule(
    val phrase: String,
    val type: EntryType,
    val categoryId: String,
    val hits: Int = 1,
    val updatedAt: Long = 0L,
)

/**
 * A mutable draft used by the voice-preview flow and the manual entry editor.
 */
data class EntryDraft(
    val id: Long? = null,
    val type: EntryType = EntryType.EXPENSE,
    val amountCents: Long = 0L,
    val categoryId: String = "",
    val note: String = "",
    val occurredAt: Long = 0L,
    val source: EntrySource = EntrySource.MANUAL,
    val createdAt: Long = 0L,
    val rawText: String = "",
    val autoClassified: Boolean = false,
    val classificationReason: String = "",
    val categoryNeedsReview: Boolean = false,
    val dateInferred: Boolean = false,
    /** True only when the user explicitly chose/changed the category; used to decide what to learn. */
    val userPickedCategory: Boolean = false,
)

enum class PeriodType(val label: String, val currentLabel: String) {
    DAY("日", "今天"),
    WEEK("周", "本周"),
    MONTH("月", "本月"),
    YEAR("年", "今年"),
}

data class DateRange(val start: LocalDate, val end: LocalDate) {
    fun contains(date: LocalDate): Boolean = !date.isBefore(start) && !date.isAfter(end)
    val days: Int get() = (end.toEpochDay() - start.toEpochDay()).toInt() + 1
}

data class PeriodState(
    val type: PeriodType = PeriodType.MONTH,
    val anchor: LocalDate = LocalDate.now(),
    val followingCurrent: Boolean = true,
)

/**
 * null categoryId = all categories; [Category.UNCATEGORIZED_ID] = uncategorized only.
 * null dates = all time.
 */
data class HistoryFilter(
    val query: String = "",
    val type: EntryType? = null,
    val categoryId: String? = null,
    val startDate: LocalDate? = null,
    val endDate: LocalDate? = null,
) {
    val isActive: Boolean
        get() = query.isNotBlank() || type != null || categoryId != null || startDate != null || endDate != null

    val hasStructuredFilter: Boolean
        get() = type != null || categoryId != null || startDate != null || endDate != null
}

enum class ThemeMode(val key: String, val label: String) {
    SYSTEM("system", "跟随系统"),
    LIGHT("light", "浅色"),
    DARK("dark", "深色");

    companion object {
        fun fromKey(key: String?): ThemeMode = entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

/** Launcher icon colour sets. Each entry maps to a matching `<activity-alias>` in AndroidManifest.xml. */
enum class AppIconStyle(val key: String, val label: String, val componentName: String) {
    CINNABAR("cinnabar", "朱砂", "com.yibi.ledger.IconCinnabar"),
    INDIGO("indigo", "黛蓝", "com.yibi.ledger.IconIndigo"),
    PINE("pine", "松绿", "com.yibi.ledger.IconPine"),
    WISTERIA("wisteria", "墨紫", "com.yibi.ledger.IconWisteria"),
    TEAL("teal", "湖青", "com.yibi.ledger.IconTeal"),
    INK("ink", "玄墨", "com.yibi.ledger.IconInk");

    companion object {
        fun fromKey(key: String?): AppIconStyle = entries.firstOrNull { it.key == key } ?: CINNABAR
    }
}

data class AppSettings(
    val fontScale: Float = 1.0f,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    /** Monthly expense budget in cents; 0 means no budget set. */
    val monthlyBudgetCents: Long = 0L,
    val iconStyle: AppIconStyle = AppIconStyle.CINNABAR,
)

object FontScaleLimits {
    const val MIN = 0.8f
    const val MAX = 1.6f
    const val STEP = 0.05f
}