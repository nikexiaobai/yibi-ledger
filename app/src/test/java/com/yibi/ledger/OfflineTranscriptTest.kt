package com.yibi.ledger

import com.yibi.ledger.domain.DefaultCategories
import com.yibi.ledger.domain.EntrySource
import com.yibi.ledger.domain.EntryType
import com.yibi.ledger.domain.LedgerParser
import com.yibi.ledger.domain.Money
import com.yibi.ledger.domain.ParseContext
import com.yibi.ledger.domain.ParseResult
import com.yibi.ledger.ui.record.VoiceTranscript
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class OfflineTranscriptTest {
    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")
    private val nowMillis: Long = LocalDate.of(2026, 12, 15)
        .atTime(10, 30)
        .atZone(zone)
        .toInstant()
        .toEpochMilli()
    private val context = ParseContext(
        categories = DefaultCategories.DEFAULT_CATEGORIES,
        now = nowMillis,
        zone = zone,
    )

    private fun success(text: String): ParseResult.Success {
        val result = LedgerParser.parse(VoiceTranscript.normalize(text), context, EntrySource.VOICE)
        assertTrue("Expected success for <$text> but was $result", result is ParseResult.Success)
        return result as ParseResult.Success
    }

    @Test
    fun recordedTranscriptCorpusPreservesAmountsCategoriesAndDirections() {
        val file = requireNotNull(javaClass.getResourceAsStream("/voice-transcripts.tsv"))
        val cases = file.bufferedReader().use { it.readLines().drop(1) }
        assertTrue(cases.isNotEmpty())
        for (row in cases) {
            val (phrase, transcript, expected) = row.split('\t')
            for (text in listOf(phrase, transcript)) {
                val drafts = success(text).drafts
                assertEquals(text, expected, drafts.joinToString(" ") {
                    "${it.categoryId} ${Money.plain(it.amountCents)}"
                })
                for (draft in drafts) {
                    assertEquals(text, DefaultCategories.BY_ID.getValue(draft.categoryId).type, draft.type)
                }
            }
        }
    }

    @Test
    fun normalizerCollapsesRecognizerSpacing() {
        assertEquals("打车18.5块", VoiceTranscript.normalize("<|zh|><|NEUTRAL|>打 车 18 ． 5 块"))
        assertEquals("", VoiceTranscript.normalize("<|zh|><|nospeech|>。"))
        assertEquals("午饭花了25块。", VoiceTranscript.normalize(" 午饭 花了 25 块。 "))
        assertEquals("买了一杯 coffee 32块", VoiceTranscript.normalize("买了一杯  coffee   32块"))
        assertEquals("打车18.5块", VoiceTranscript.normalize("打车 18.5块"))
        assertEquals("", VoiceTranscript.normalize("  \n\t "))
        assertEquals("", VoiceTranscript.normalize("。"))
        assertEquals("", VoiceTranscript.normalize(" ， 。 "))
    }

    @Test
    fun pausesKeepTheItemAndConsumeItOnlyOnce() {
        val result = success("买了一杯瑞幸咖啡，嗯，九块九。打车，花了，18.5块。")
        assertEquals(listOf(990L, 1850L), result.drafts.map { it.amountCents })
        assertEquals(listOf("一杯瑞幸咖啡", "打车"), result.drafts.map { it.note })
        assertEquals(listOf(DefaultCategories.EXPENSE_FOOD, DefaultCategories.EXPENSE_TRANSPORT),
            result.drafts.map { it.categoryId })
        assertTrue(result.drafts.all { it.source == EntrySource.VOICE && !it.categoryNeedsReview })
        assertEquals("打车", success("咖啡，打车18").drafts.single().note)
        assertEquals("", success("昨天喝咖啡，今天，18元").drafts.single().note)
    }

    @Test
    fun receiptSurvivesTwoPausesWithoutLeakingIntoTheNextExpense() {
        for (prefix in listOf("收到", "收到一笔", "收到了")) {
            val drafts = success("$prefix，朋友发的红包，二百元，发红包，五十元").drafts
            assertEquals(listOf(EntryType.INCOME, EntryType.EXPENSE), drafts.map { it.type })
            assertEquals(listOf(DefaultCategories.INCOME_GIFT, DefaultCategories.EXPENSE_SOCIAL),
                drafts.map { it.categoryId })
        }
    }

    @Test
    fun voiceOnlyGuessIsFlaggedAndNeverRewritesWhatWasHeard() {
        val result = success("大车21块，奶茶12块。")
        val first = result.drafts.first()
        assertEquals("大车21块，奶茶12块。", result.transcript)
        assertEquals("大车", first.note)
        assertEquals("大车21块", first.rawText)
        assertTrue(first.categoryNeedsReview)
        assertTrue(first.classificationReason.contains("打车"))
        assertEquals(DefaultCategories.EXPENSE_TRANSPORT, first.categoryId)
        assertFalse(result.drafts.last().categoryNeedsReview)
        val typed = LedgerParser.parse("大车21块", context) as ParseResult.Success
        assertEquals(DefaultCategories.EXPENSE_OTHER, typed.drafts.single().categoryId)
        assertTrue(typed.drafts.single().categoryNeedsReview)
    }

    @Test
    fun spokenDecimalWorksWithOrWithoutYuan() {
        for (price in listOf("9点9", "9点九元", "九点九", "9 . 9 块")) {
            val coffee = success("咖啡，$price。").drafts.single()
            assertEquals(price, 990L, coffee.amountCents)
            assertEquals(DefaultCategories.EXPENSE_FOOD, coffee.categoryId)
        }
    }

    @Test
    fun senseVoiceItnFoodAndTransportTranscripts() {
        val lunch = success("午饭花了25块。").drafts.single()
        assertEquals(2500L, lunch.amountCents)
        assertEquals(EntryType.EXPENSE, lunch.type)
        assertEquals(DefaultCategories.EXPENSE_FOOD, lunch.categoryId)
        assertEquals("午饭", lunch.note)

        val taxi = success("打车18.5块。").drafts.single()
        assertEquals(1850L, taxi.amountCents)
        assertEquals(DefaultCategories.EXPENSE_TRANSPORT, taxi.categoryId)
        assertEquals("打车", taxi.note)
    }

    @Test
    fun senseVoiceItnShoppingIncomeAndHealthTranscripts() {
        val market = success("超市买东西68.5块。").drafts.single()
        assertEquals(6850L, market.amountCents)
        assertEquals(DefaultCategories.EXPENSE_SHOPPING, market.categoryId)

        val salary = success("发工资8200。").drafts.single()
        assertEquals(820000L, salary.amountCents)
        assertEquals(EntryType.INCOME, salary.type)
        assertEquals(DefaultCategories.INCOME_SALARY, salary.categoryId)

        val medicine = success("买药68.5块。").drafts.single()
        assertEquals(6850L, medicine.amountCents)
        assertEquals(DefaultCategories.EXPENSE_HEALTH, medicine.categoryId)

        val gift = success("收到红包200。").drafts.single()
        assertEquals(20000L, gift.amountCents)
        assertEquals(EntryType.INCOME, gift.type)
        assertEquals(DefaultCategories.INCOME_GIFT, gift.categoryId)
    }

    @Test
    fun senseVoiceItnMultiItemTranscripts() {
        val two = success("午饭25块，打车18块。")
        assertEquals(2, two.drafts.size)
        assertEquals(2500L, two.drafts[0].amountCents)
        assertEquals(DefaultCategories.EXPENSE_FOOD, two.drafts[0].categoryId)
        assertEquals(1800L, two.drafts[1].amountCents)
        assertEquals(DefaultCategories.EXPENSE_TRANSPORT, two.drafts[1].categoryId)

        val dated = success("昨天午饭花了30，今天打车20。")
        assertEquals(2, dated.drafts.size)
        assertEquals(listOf(3000L, 2000L), dated.drafts.map { it.amountCents })
        assertEquals(listOf(DefaultCategories.EXPENSE_FOOD, DefaultCategories.EXPENSE_TRANSPORT), dated.drafts.map { it.categoryId })
    }
}
