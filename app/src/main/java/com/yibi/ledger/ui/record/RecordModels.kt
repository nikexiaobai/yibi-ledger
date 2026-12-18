package com.yibi.ledger.ui.record

import com.yibi.ledger.domain.Category
import com.yibi.ledger.domain.DateTimes
import com.yibi.ledger.domain.EntryDraft
import com.yibi.ledger.domain.EntrySource
import com.yibi.ledger.domain.EntryType
import com.yibi.ledger.domain.LedgerEntry
import com.yibi.ledger.domain.Money
import com.yibi.ledger.domain.PendingPayment
import java.time.LocalDate
import java.time.ZoneId

sealed interface RecordRequest {
    /** Opens the voice/text capture flow. */
    data class New(val startInText: Boolean = false) : RecordRequest

    /** Opens the empty manual entry editor. */
    data object ManualNew : RecordRequest

    /** Opens an existing record for editing. */
    data class Edit(val entry: LedgerEntry) : RecordRequest

    /** Reviews drafts captured from payment notifications before saving them. */
    data class PendingDrafts(
        val drafts: List<EntryDraft>,
        val payments: List<PendingPayment>,
    ) : RecordRequest
}

data class EditableDraft(
    val uid: Long,
    val id: Long? = null,
    val type: EntryType = EntryType.EXPENSE,
    val amountText: String = "",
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
    val userPickedCategory: Boolean = false,
) {
    val amountCents: Long get() = Money.parseInput(amountText) ?: 0L
    val amountInvalid: Boolean get() = amountCents <= 0L
    val date: LocalDate get() = DateTimes.toLocalDate(occurredAt, ZoneId.systemDefault())

    fun toEntryDraft(): EntryDraft = EntryDraft(
        id = id,
        type = type,
        amountCents = amountCents,
        categoryId = categoryId,
        note = note.trim(),
        occurredAt = occurredAt,
        source = source,
        createdAt = createdAt,
        rawText = rawText,
        autoClassified = autoClassified,
        classificationReason = classificationReason,
        categoryNeedsReview = categoryNeedsReview,
        dateInferred = dateInferred,
        userPickedCategory = userPickedCategory,
    )
}

fun draftFromParsed(
    uid: Long,
    draft: EntryDraft,
    source: EntrySource,
): EditableDraft = EditableDraft(
    uid = uid,
    type = draft.type,
    amountText = Money.inputDisplay(draft.amountCents),
    categoryId = draft.categoryId,
    note = draft.note,
    occurredAt = if (draft.occurredAt > 0L) draft.occurredAt else System.currentTimeMillis(),
    source = source,
    rawText = draft.rawText,
    autoClassified = draft.autoClassified,
    classificationReason = draft.classificationReason,
    categoryNeedsReview = draft.categoryNeedsReview,
    dateInferred = draft.dateInferred,
)

fun draftFromEntry(uid: Long, entry: LedgerEntry): EditableDraft = EditableDraft(
    uid = uid,
    id = entry.id,
    type = entry.type,
    amountText = Money.inputDisplay(entry.amountCents),
    categoryId = entry.categoryId,
    note = entry.note,
    occurredAt = entry.occurredAt,
    source = entry.source,
    createdAt = entry.createdAt,
    rawText = entry.rawText,
    autoClassified = false,
    classificationReason = "",
    dateInferred = false,
    userPickedCategory = true,
)

fun blankDraft(uid: Long, type: EntryType = EntryType.EXPENSE): EditableDraft = EditableDraft(
    uid = uid,
    type = type,
    amountText = "",
    categoryId = Category.UNCATEGORIZED_ID,
    note = "",
    occurredAt = System.currentTimeMillis(),
    source = EntrySource.MANUAL,
    rawText = "",
)

fun occurredAtForSelectedDate(date: LocalDate, today: LocalDate = DateTimes.today()): Long =
    if (date == today) {
        System.currentTimeMillis()
    } else {
        DateTimes.atNoonMillis(date)
    }

fun resolveCategory(categoryId: String, categories: List<Category>, type: EntryType): Category =
    if (categoryId.isEmpty()) {
        Category.uncategorized(type)
    } else {
        categories.firstOrNull { it.id == categoryId && it.type == type } ?: Category.uncategorized(type)
    }