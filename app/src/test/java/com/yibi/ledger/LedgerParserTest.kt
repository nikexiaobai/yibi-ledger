package com.yibi.ledger

import com.yibi.ledger.domain.Category
import com.yibi.ledger.domain.DateTimes
import com.yibi.ledger.domain.DefaultCategories
import com.yibi.ledger.domain.EntryType
import com.yibi.ledger.domain.LearnedRule
import com.yibi.ledger.domain.LedgerParser
import com.yibi.ledger.domain.ParseContext
import com.yibi.ledger.domain.ParseResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class LedgerParserTest {
    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")
    private val nowMillis: Long = LocalDate.of(2026, 12, 15)
        .atTime(10, 30)
        .atZone(zone)
        .toInstant()
        .toEpochMilli()
    private val today: LocalDate = LocalDate.of(2026, 12, 15)

    private fun context(
        categories: List<Category> = DefaultCategories.DEFAULT_CATEGORIES,
        learned: List<LearnedRule> = emptyList(),
    ) = ParseContext(categories = categories, learnedRules = learned, now = nowMillis, zone = zone)

    private fun success(text: String, ctx: ParseContext = context()): ParseResult.Success {
        val result = LedgerParser.parse(text, ctx)
        assertTrue("Expected success for <$text> but was $result", result is ParseResult.Success)
        return result as ParseResult.Success
    }

    private fun single(text: String, ctx: ParseContext = context()) = success(text, ctx).drafts.single()

    private fun assertDraft(
        text: String,
        amountCents: Long,
        type: EntryType,
        categoryId: String,
        note: String? = null,
        ctx: ParseContext = context(),
    ) {
        val draft = single(text, ctx)
        assertEquals("amount for <$text>", amountCents, draft.amountCents)
        assertEquals("type for <$text>", type, draft.type)
        assertEquals("category for <$text>", categoryId, draft.categoryId)
        if (note != null) assertEquals("note for <$text>", note, draft.note)
    }

    @Test
    fun modelBeforePriceOnlyPauseIsNotASeparateExpense() {
        assertDraft("买了小米14，3000元", 300000, EntryType.EXPENSE, DefaultCategories.EXPENSE_SHOPPING, "小米14")
        assertDraft("买了一部小米14，花了三千块", 300000, EntryType.EXPENSE, DefaultCategories.EXPENSE_SHOPPING, "一部小米14")
        assertEquals(listOf(1500L, 1800L), success("买苹果15，打车18").drafts.map { it.amountCents })
        assertDraft("房租１，２００元", 120000, EntryType.EXPENSE, DefaultCategories.EXPENSE_HOME, "房租")
    }

    @Test
    fun summaryDoesNotBecomeAnExtraDimeOrEntry() {
        for (text in listOf("早饭10元午饭25元一共35元", "早饭十元，午饭二十五块一共三十五块",
            "早饭10块，午饭25块，一共35，余额还有300元")) {
            assertEquals(text, listOf(1000L, 2500L), success(text).drafts.map { it.amountCents })
        }
        assertEquals(listOf(800L, 3000L), success("早餐8元，三杯咖啡，每杯十块，合计30元").drafts.map { it.amountCents })
    }

    @Test
    fun minorUnitsIncludeFenAndTimesStayOutOfPrices() {
        assertDraft("水电费一百二十三块四毛五分", 12345, EntryType.EXPENSE, DefaultCategories.EXPENSE_HOME, "水电费")
        assertDraft("买水1元6角8分", 168, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD)
        assertEquals(25L, single("两毛五分").amountCents)
        assertEquals(52L, single("5角2分").amountCents)
        for (time in listOf("八点三十分", "8点30分", "8:30", "8点30，", "八点半")) {
            assertDraft("早上${time}坐地铁5元", 500, EntryType.EXPENSE, DefaultCategories.EXPENSE_TRANSPORT, "坐地铁")
        }
    }

    @Test
    fun correctionOnlyUpdatesTheLastPriceOnTheSameDay() {
        val drafts = success("午饭25块，打车18，不对，是28块，买菜20元").drafts
        assertEquals(listOf(2500L, 2800L, 2000L), drafts.map { it.amountCents })
        assertEquals("打车", drafts[1].note)
        assertEquals(DefaultCategories.EXPENSE_TRANSPORT, drafts[1].categoryId)
        assertEquals(2, success("昨天午饭25，今天改成30").drafts.size)
        assertEquals(2, success("午饭25，打车改成30").drafts.size)
    }

    @Test
    fun commandsLearningAndCustomKeywordsHavePredictablePriority() {
        val custom = Category("office", "工作餐", EntryType.EXPENSE, keywords = listOf("咖啡"))
        val income = Category("teaching", "代课", EntryType.INCOME, keywords = listOf("补课费"))
        val ctx = context(DefaultCategories.DEFAULT_CATEGORIES + custom + income, listOf(
            LearnedRule("餐饮补给", EntryType.EXPENSE, custom.id)
        ))
        assertEquals(custom.id, single("咖啡12", ctx).categoryId)
        assertEquals(custom.id, single("餐饮补给12", ctx).categoryId)
        assertEquals(income.id, single("补课费，200元", ctx).categoryId)
        assertEquals(EntryType.EXPENSE, single("支付补课费200元", ctx).type)
        val drafts = success("打车18元咖啡25，记到娱乐", ctx).drafts
        assertEquals(listOf(DefaultCategories.EXPENSE_TRANSPORT, DefaultCategories.EXPENSE_FUN), drafts.map { it.categoryId })
        assertEquals(DefaultCategories.EXPENSE_TRANSPORT, single("去医院打车花了35块").categoryId)
        assertEquals(DefaultCategories.EXPENSE_OTHER, single("交通银行还款500块").categoryId)
    }

    @Test
    fun basicFoodUtterances() {
        assertDraft("午饭花了25块", 2500, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "午饭")
        assertDraft("买奶茶12", 1200, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "奶茶")
        assertDraft("奶茶花了12", 1200, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "奶茶")
        assertDraft("花了25块买奶茶", 2500, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "奶茶")
        assertDraft("花了25买奶茶", 2500, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "奶茶")
        assertDraft("早餐8元", 800, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "早餐")
        assertDraft("点外卖35", 3500, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "外卖")
        assertDraft("和同事吃火锅花了180", 18000, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "和同事吃火锅")
        assertDraft("买水果28.5", 2850, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "水果")
        assertDraft("KFC 30元", 3000, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "kfc")
    }

    @Test
    fun transportShoppingHousingAndMore() {
        assertDraft("打车18", 1800, EntryType.EXPENSE, DefaultCategories.EXPENSE_TRANSPORT, "打车")
        assertDraft("地铁3块", 300, EntryType.EXPENSE, DefaultCategories.EXPENSE_TRANSPORT, "地铁")
        assertDraft("公交2元", 200, EntryType.EXPENSE, DefaultCategories.EXPENSE_TRANSPORT, "公交")
        assertDraft("滴滴 26.5元", 2650, EntryType.EXPENSE, DefaultCategories.EXPENSE_TRANSPORT, "滴滴")
        assertDraft("买衣服200", 20000, EntryType.EXPENSE, DefaultCategories.EXPENSE_SHOPPING, "衣服")
        assertDraft("超市买牛奶68", 6800, EntryType.EXPENSE, DefaultCategories.EXPENSE_SHOPPING, "超市买牛奶")
        assertDraft("苹果手机6000", 600000, EntryType.EXPENSE, DefaultCategories.EXPENSE_SHOPPING, "苹果手机")
        assertDraft("小米14手机3000元", 300000, EntryType.EXPENSE, DefaultCategories.EXPENSE_SHOPPING, "小米14手机")
        assertDraft("交房租2000", 200000, EntryType.EXPENSE, DefaultCategories.EXPENSE_HOME, "交房租")
        assertDraft("充话费100", 10000, EntryType.EXPENSE, DefaultCategories.EXPENSE_HOME, "充话费")
        assertDraft("交电费150", 15000, EntryType.EXPENSE, DefaultCategories.EXPENSE_HOME, "交电费")
        assertDraft("看电影45", 4500, EntryType.EXPENSE, DefaultCategories.EXPENSE_FUN, "看电影")
        assertDraft("健身房月卡300", 30000, EntryType.EXPENSE, DefaultCategories.EXPENSE_FUN, null)
        assertDraft("医院挂号50", 5000, EntryType.EXPENSE, DefaultCategories.EXPENSE_HEALTH, "医院挂号")
        assertDraft("买药30", 3000, EntryType.EXPENSE, DefaultCategories.EXPENSE_HEALTH, "买药")
        assertDraft("买书60", 6000, EntryType.EXPENSE, DefaultCategories.EXPENSE_STUDY, "买书")
        assertDraft("网课199", 19900, EntryType.EXPENSE, DefaultCategories.EXPENSE_STUDY, "网课")
        assertDraft("给妈妈买礼物300", 30000, EntryType.EXPENSE, DefaultCategories.EXPENSE_SOCIAL, "给妈妈买礼物")
        assertDraft("随礼500", 50000, EntryType.EXPENSE, DefaultCategories.EXPENSE_SOCIAL, "随礼")
        assertDraft("发红包200", 20000, EntryType.EXPENSE, DefaultCategories.EXPENSE_SOCIAL, "发红包")
        assertDraft("快递费12", 1200, EntryType.EXPENSE, DefaultCategories.EXPENSE_OTHER, "快递费")
    }

    @Test
    fun incomeUtterances() {
        assertDraft("工资到账八千", 800000, EntryType.INCOME, DefaultCategories.INCOME_SALARY, "工资")
        assertDraft("发工资1万2", 1200000, EntryType.INCOME, DefaultCategories.INCOME_SALARY, "发工资")
        assertDraft("收到工资8000", 800000, EntryType.INCOME, DefaultCategories.INCOME_SALARY, "工资")
        assertDraft("年终奖20000", 2000000, EntryType.INCOME, DefaultCategories.INCOME_BONUS, "年终奖")
        assertDraft("利息50", 5000, EntryType.INCOME, DefaultCategories.INCOME_INVEST, "利息")
        assertDraft("基金收益300", 30000, EntryType.INCOME, DefaultCategories.INCOME_INVEST, "基金收益")
        assertDraft("兼职收入2000", 200000, EntryType.INCOME, DefaultCategories.INCOME_PARTTIME, "兼职")
        assertDraft("收到红包200", 20000, EntryType.INCOME, DefaultCategories.INCOME_GIFT, "红包")
        assertDraft("收红包200", 20000, EntryType.INCOME, DefaultCategories.INCOME_GIFT, null)
        assertDraft("报销500", 50000, EntryType.INCOME, DefaultCategories.INCOME_OTHER, "报销")
        assertDraft("闲鱼卖东西200", 20000, EntryType.INCOME, DefaultCategories.INCOME_OTHER, "闲鱼卖东西")
        assertDraft("卖了旧手机500", 50000, EntryType.INCOME, DefaultCategories.INCOME_OTHER, "卖了旧手机")
        assertDraft("朋友还我500", 50000, EntryType.INCOME, DefaultCategories.INCOME_OTHER, "朋友还我")
        assertDraft("退款80", 8000, EntryType.INCOME, DefaultCategories.INCOME_OTHER, "退款")
    }

    @Test
    fun directionAmbiguitiesResolveByContext() {
        assertDraft("工资花了50", 5000, EntryType.EXPENSE, DefaultCategories.EXPENSE_OTHER, "工资")
        assertDraft("工资买手机5000", 500000, EntryType.EXPENSE, DefaultCategories.EXPENSE_SHOPPING, "工资买手机")
        assertDraft("买手机退款500", 50000, EntryType.INCOME, DefaultCategories.INCOME_OTHER, "手机退款")
        assertDraft("退款到账后买手机5000", 500000, EntryType.EXPENSE, DefaultCategories.EXPENSE_SHOPPING, null)
        assertDraft("收到朋友给的红包200", 20000, EntryType.INCOME, DefaultCategories.INCOME_GIFT, null)
        assertDraft("还款2000", 200000, EntryType.EXPENSE, DefaultCategories.EXPENSE_OTHER, "还款")
        assertDraft("借给朋友500", 50000, EntryType.EXPENSE, DefaultCategories.EXPENSE_OTHER, "借给朋友")
        assertDraft("借给我500", 50000, EntryType.INCOME, DefaultCategories.INCOME_OTHER, "借给我")
        assertDraft("外卖35", 3500, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "外卖")
        assertDraft("卖二手书30", 3000, EntryType.INCOME, DefaultCategories.INCOME_OTHER, "卖二手书")
    }

    @Test
    fun arabicAndChineseAmounts() {
        assertDraft("房租两千三", 230000, EntryType.EXPENSE, DefaultCategories.EXPENSE_HOME, "房租")
        assertDraft("打车十八块五", 1850, EntryType.EXPENSE, DefaultCategories.EXPENSE_TRANSPORT, "打车")
        assertDraft("奶茶二十", 2000, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "奶茶")
        assertDraft("午饭十五块八", 1580, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "午饭")
        assertDraft("买面包十二块五", 1250, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "面包")
        assertDraft("咖啡两块五", 250, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "咖啡")
        assertDraft("停车三块五毛", 350, EntryType.EXPENSE, DefaultCategories.EXPENSE_TRANSPORT, "停车")
        assertDraft("买菜三块五毛二", 352, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "买菜")
        assertDraft("零食五毛", 50, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "零食")
        assertDraft("书一百零五", 10500, EntryType.EXPENSE, DefaultCategories.EXPENSE_STUDY, "书")
        assertDraft("玩具两百五", 25000, EntryType.EXPENSE, DefaultCategories.EXPENSE_SHOPPING, "玩具")
        assertDraft("工资一万二", 1200000, EntryType.INCOME, DefaultCategories.INCOME_SALARY, "工资")
        assertDraft("工资1万2", 1200000, EntryType.INCOME, DefaultCategories.INCOME_SALARY, "工资")
        assertDraft("收入1.5万", 1500000, EntryType.INCOME, DefaultCategories.INCOME_OTHER, null)
        assertDraft("午饭12块5", 1250, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "午饭")
        assertDraft("午饭12块50", 1250, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "午饭")
        assertDraft("午饭12块55", 1255, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "午饭")
        assertDraft("午饭12块5毛2", 1252, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "午饭")
        assertDraft("午饭十块半", 1050, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "午饭")
        assertDraft("加油200.50元", 20050, EntryType.EXPENSE, DefaultCategories.EXPENSE_TRANSPORT, "加油")
        assertDraft("买书¥45", 4500, EntryType.EXPENSE, DefaultCategories.EXPENSE_STUDY, "买书")
        assertDraft("房租1,200元", 120000, EntryType.EXPENSE, DefaultCategories.EXPENSE_HOME, "房租")
        assertDraft("工资8千", 800000, EntryType.INCOME, DefaultCategories.INCOME_SALARY, "工资")
        assertDraft("年终奖1万2千", 1200000, EntryType.INCOME, DefaultCategories.INCOME_BONUS, "年终奖")
        assertDraft("工资一万两千", 1200000, EntryType.INCOME, DefaultCategories.INCOME_SALARY, "工资")
        assertDraft("工资一万零五百", 1050000, EntryType.INCOME, DefaultCategories.INCOME_SALARY, "工资")
        assertDraft("午饭25左右", 2500, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "午饭")
        assertDraft("午饭二十吧", 2000, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "午饭")
        assertDraft("工资八千多", 800000, EntryType.INCOME, DefaultCategories.INCOME_SALARY, "工资")
        assertDraft("花了三十块钱", 3000, EntryType.EXPENSE, DefaultCategories.EXPENSE_OTHER, "")
        assertDraft("收入200", 20000, EntryType.INCOME, DefaultCategories.INCOME_OTHER, "")
    }

    @Test
    fun quantitiesAndMeasuresAreNotAmounts() {
        assertDraft("买2杯咖啡30", 3000, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "2杯咖啡")
        assertDraft("买了3件衣服300", 30000, EntryType.EXPENSE, DefaultCategories.EXPENSE_SHOPPING, "3件衣服")
        assertDraft("一块蛋糕20", 2000, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "一块蛋糕")
        assertDraft("苹果25一斤", 2500, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "苹果一斤")
        assertDraft("买2个苹果10", 1000, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "2个苹果")
        assertDraft("下午3点买咖啡28", 2800, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "3点买咖啡")
        assertDraft("iPhone15 8000元", 800000, EntryType.EXPENSE, DefaultCategories.EXPENSE_SHOPPING, "iphone15")
        assertDraft("买花20", 2000, EntryType.EXPENSE, DefaultCategories.EXPENSE_OTHER, "买花")
        assertDraft("一点点奶茶12", 1200, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "一点点奶茶")
        assertDraft("三明治25", 2500, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "三明治")
        assertDraft("五花肉30", 3000, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "五花肉")
        assertDraft("十二点五元", 1250, EntryType.EXPENSE, DefaultCategories.EXPENSE_OTHER, "")
    }

    @Test
    fun datesAreParsedAndRemovedFromNotes() {
        val todayResult = single("今天午饭25")
        assertEquals(nowMillis, todayResult.occurredAt)
        assertTrue(todayResult.dateInferred)
        assertEquals("午饭", todayResult.note)

        val yesterday = single("昨天打车23")
        assertEquals(DateTimes.atNoonMillis(today.minusDays(1), zone), yesterday.occurredAt)
        assertTrue(yesterday.dateInferred)
        assertEquals("打车", yesterday.note)

        val dayBefore = single("前天买菜50")
        assertEquals(DateTimes.atNoonMillis(today.minusDays(2), zone), dayBefore.occurredAt)
        assertEquals("买菜", dayBefore.note)

        val explicit = single("12月1日午饭25")
        assertEquals(DateTimes.atNoonMillis(LocalDate.of(2026, 12, 1), zone), explicit.occurredAt)
        assertTrue(explicit.dateInferred)
        assertEquals("午饭", explicit.note)

        val chineseDate = single("十二月一号房租2000")
        assertEquals(DateTimes.atNoonMillis(LocalDate.of(2026, 12, 1), zone), chineseDate.occurredAt)
        assertEquals("房租", chineseDate.note)

        val lastYear = single("2025年11月8日买书45")
        assertEquals(DateTimes.atNoonMillis(LocalDate.of(2025, 11, 8), zone), lastYear.occurredAt)
        assertEquals("买书", lastYear.note)

        val lastNight = single("昨晚吃火锅花了180")
        assertEquals(DateTimes.atNoonMillis(today.minusDays(1), zone), lastNight.occurredAt)
        assertEquals("火锅", lastNight.note)
        assertEquals(DefaultCategories.EXPENSE_FOOD, lastNight.categoryId)

        val noDate = single("午饭25")
        assertEquals(nowMillis, noDate.occurredAt)
        assertFalse(noDate.dateInferred)
    }

    @Test
    fun multipleItemsInOneUtterance() {
        val punctuation = success("午饭25块，打车18块").drafts
        assertEquals(2, punctuation.size)
        assertEquals(2500, punctuation[0].amountCents)
        assertEquals(DefaultCategories.EXPENSE_FOOD, punctuation[0].categoryId)
        assertEquals("午饭", punctuation[0].note)
        assertEquals(1800, punctuation[1].amountCents)
        assertEquals(DefaultCategories.EXPENSE_TRANSPORT, punctuation[1].categoryId)
        assertEquals("打车", punctuation[1].note)

        val bare = success("午饭25，打车18").drafts
        assertEquals(listOf(2500L, 1800L), bare.map { it.amountCents })
        assertEquals(listOf("午饭", "打车"), bare.map { it.note })

        val spacesAndUnits = success("午饭25块 打车18块").drafts
        assertEquals(listOf(2500L, 1800L), spacesAndUnits.map { it.amountCents })
        assertEquals(listOf("午饭", "打车"), spacesAndUnits.map { it.note })

        val spacesBare = success("午饭 25 打车 18").drafts
        assertEquals(listOf(2500L, 1800L), spacesBare.map { it.amountCents })
        assertEquals(listOf("午饭", "打车"), spacesBare.map { it.note })

        val conjunction = success("午饭25块和打车18块").drafts
        assertEquals(listOf(2500L, 1800L), conjunction.map { it.amountCents })
        assertEquals(listOf("午饭", "打车"), conjunction.map { it.note })

        val mixed = success("收到工资8000，交房租2500，午饭花了30").drafts
        assertEquals(3, mixed.size)
        assertEquals(EntryType.INCOME, mixed[0].type)
        assertEquals(DefaultCategories.INCOME_SALARY, mixed[0].categoryId)
        assertEquals(800000, mixed[0].amountCents)
        assertEquals(EntryType.EXPENSE, mixed[1].type)
        assertEquals(DefaultCategories.EXPENSE_HOME, mixed[1].categoryId)
        assertEquals(250000, mixed[1].amountCents)
        assertEquals(DefaultCategories.EXPENSE_FOOD, mixed[2].categoryId)
        assertEquals(3000, mixed[2].amountCents)
        assertEquals(listOf("工资", "交房租", "午饭"), mixed.map { it.note })

        val fruits = success("买苹果10块和香蕉5块").drafts
        assertEquals(listOf(1000L, 500L), fruits.map { it.amountCents })
        assertEquals(listOf("苹果", "香蕉"), fruits.map { it.note })

        val noConjunction = success("午饭25块打车18块").drafts
        assertEquals(listOf(2500L, 1800L), noConjunction.map { it.amountCents })
        assertEquals(listOf("午饭", "打车"), noConjunction.map { it.note })
    }

    @Test
    fun datesFlowAcrossClauses() {
        val inherited = success("昨天午饭25，打车18").drafts
        assertEquals(2, inherited.size)
        assertEquals(DateTimes.atNoonMillis(today.minusDays(1), zone), inherited[0].occurredAt)
        assertEquals(DateTimes.atNoonMillis(today.minusDays(1), zone), inherited[1].occurredAt)
        assertTrue(inherited.all { it.dateInferred })

        val switched = success("昨天午饭25，今天打车18").drafts
        assertEquals(DateTimes.atNoonMillis(today.minusDays(1), zone), switched[0].occurredAt)
        assertEquals(nowMillis, switched[1].occurredAt)

        val dateOnlyFirst = success("昨天，午饭25，打车18").drafts
        assertEquals(DateTimes.atNoonMillis(today.minusDays(1), zone), dateOnlyFirst[0].occurredAt)
        assertEquals(DateTimes.atNoonMillis(today.minusDays(1), zone), dateOnlyFirst[1].occurredAt)
        assertTrue(dateOnlyFirst.all { it.dateInferred })
    }

    @Test
    fun customCategoryKeywordsAndNameMatching() {
        val pet = Category(
            id = "cat_pet",
            name = "宠物",
            type = EntryType.EXPENSE,
            glyph = "宠",
            color = 0xFF7C5A42,
            keywords = listOf("猫粮", "狗粮", "猫砂", "宠物医院"),
            isBuiltIn = false,
            sortOrder = 20,
        )
        val ctx = context(categories = DefaultCategories.DEFAULT_CATEGORIES + pet)

        val catFood = single("猫粮80", ctx)
        assertEquals("cat_pet", catFood.categoryId)
        assertEquals("猫粮", catFood.note)
        assertTrue(catFood.autoClassified)
        assertTrue(catFood.classificationReason.contains("猫粮"))

        val hospital = single("宠物医院200", ctx)
        assertEquals("cat_pet", hospital.categoryId)
        assertEquals("宠物医院", hospital.note)

        val nameMention = single("宠物零食50", ctx)
        assertEquals("cat_pet", nameMention.categoryId)
        assertTrue(nameMention.classificationReason.contains("宠物"))

        val bought = single("买猫砂60", ctx)
        assertEquals("cat_pet", bought.categoryId)
        assertEquals("猫砂", bought.note)

        // The default medical keyword still works when not overridden.
        assertEquals(DefaultCategories.EXPENSE_HEALTH, single("医院挂号50", ctx).categoryId)
    }

    @Test
    fun learnedRulesOverrideDefaultKeywords() {
        val rules = listOf(
            LearnedRule(phrase = "奶茶", type = EntryType.EXPENSE, categoryId = DefaultCategories.EXPENSE_FUN, hits = 3, updatedAt = 2L),
            LearnedRule(phrase = "瑞幸", type = EntryType.EXPENSE, categoryId = DefaultCategories.EXPENSE_SOCIAL, hits = 1, updatedAt = 1L),
            LearnedRule(phrase = "红包", type = EntryType.INCOME, categoryId = DefaultCategories.INCOME_GIFT, hits = 5, updatedAt = 3L),
        )
        val ctx = context(learned = rules)

        val milkTea = single("买奶茶15", ctx)
        assertEquals(DefaultCategories.EXPENSE_FUN, milkTea.categoryId)
        assertEquals("奶茶", milkTea.note)
        assertTrue(milkTea.classificationReason.contains("上次"))

        // Type-scoped: an income rule for 红包 must not affect an expense utterance.
        val redPacket = single("发红包200", ctx)
        assertEquals(EntryType.EXPENSE, redPacket.type)
        assertEquals(DefaultCategories.EXPENSE_SOCIAL, redPacket.categoryId)

        val received = single("红包200", ctx)
        // No income signal -> default expense, so the income learned rule does not fire.
        assertEquals(EntryType.EXPENSE, received.type)
    }

    @Test
    fun longerKeywordBeatsShorterLearnedPhrase() {
        val rules = listOf(
            LearnedRule(phrase = "苹果", type = EntryType.EXPENSE, categoryId = DefaultCategories.EXPENSE_FUN, hits = 5, updatedAt = 10L),
        )
        val ctx = context(learned = rules)
        // Keyword "苹果手机" (4 chars) is more specific than learned "苹果" (2 chars).
        assertDraft("买苹果手机6000", 600000, EntryType.EXPENSE, DefaultCategories.EXPENSE_SHOPPING, ctx = ctx)
        // When the learned phrase is at least as long as the keyword, the user's choice wins.
        val teaRules = listOf(
            LearnedRule(phrase = "奶茶", type = EntryType.EXPENSE, categoryId = DefaultCategories.EXPENSE_FUN, hits = 5, updatedAt = 10L),
        )
        assertDraft("奶茶15", 1500, EntryType.EXPENSE, DefaultCategories.EXPENSE_FUN, ctx = context(learned = teaRules))
    }

    @Test
    fun classificationFallsBackGracefullyWhenCategoriesAreDeleted() {
        val withoutFood = DefaultCategories.DEFAULT_CATEGORIES.filterNot { it.id == DefaultCategories.EXPENSE_FOOD }
        val other = single("午饭25", context(categories = withoutFood))
        assertEquals(DefaultCategories.EXPENSE_OTHER, other.categoryId)
        assertTrue(other.autoClassified)

        val withoutFoodAndOther = withoutFood.filterNot { it.id == DefaultCategories.EXPENSE_OTHER }
        val uncategorized = single("午饭25", context(categories = withoutFoodAndOther))
        assertEquals("", uncategorized.categoryId)
        assertFalse(uncategorized.autoClassified)

        // A recreated category named 餐饮 should pick up the built-in lexicon even with no custom keywords.
        val recreated = Category(
            id = "custom_food",
            name = "餐饮",
            type = EntryType.EXPENSE,
            glyph = "餐",
            color = 0xFFC2452D,
            keywords = emptyList(),
            isBuiltIn = false,
            sortOrder = 0,
        )
        val ctx = context(categories = (withoutFoodAndOther + recreated))
        val parsed = single("午饭25", ctx)
        assertEquals("custom_food", parsed.categoryId)
    }

    @Test
    fun noteCleanupStaysNatural() {
        assertDraft("昨天中午和朋友吃火锅花了320", 32000, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "和朋友吃火锅")
        assertDraft("去超市买了牛奶和面包花了68.5", 6850, EntryType.EXPENSE, DefaultCategories.EXPENSE_SHOPPING, "去超市买了牛奶和面包")
        assertDraft("交电费150", 15000, EntryType.EXPENSE, DefaultCategories.EXPENSE_HOME, "交电费")
        assertDraft("买花20", 2000, EntryType.EXPENSE, DefaultCategories.EXPENSE_OTHER, "买花")
        assertDraft("买菜50", 5000, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "买菜")
        assertDraft("午饭25", 2500, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "午饭")
        assertDraft("打车18块5", 1850, EntryType.EXPENSE, DefaultCategories.EXPENSE_TRANSPORT, "打车")
        assertDraft("发红包给朋友200", 20000, EntryType.EXPENSE, DefaultCategories.EXPENSE_SOCIAL, "发红包给朋友")
        assertDraft("和牛火锅320", 32000, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "和牛火锅")
    }

    @Test
    fun failureCases() {
        assertTrue(LedgerParser.parse("", context()) is ParseResult.Failure)
        assertTrue(LedgerParser.parse("   ", context()) is ParseResult.Failure)
        assertTrue(LedgerParser.parse("今天天气不错", context()) is ParseResult.Failure)
        assertTrue(LedgerParser.parse("买了2杯奶茶", context()) is ParseResult.Failure)
        assertTrue(LedgerParser.parse("下午3点开会", context()) is ParseResult.Failure)
        assertTrue(LedgerParser.parse("5分钟", context()) is ParseResult.Failure)
        assertTrue(LedgerParser.parse("2号线", context()) is ParseResult.Failure)
        assertTrue(LedgerParser.parse("你好", context()) is ParseResult.Failure)
        assertTrue(LedgerParser.parse("午饭多少", context()) is ParseResult.Failure)
        assertTrue(LedgerParser.parse("3杯奶茶", context()) is ParseResult.Failure)
        val failure = LedgerParser.parse("今天天气不错", context()) as ParseResult.Failure
        assertEquals(LedgerParser.NO_AMOUNT_MESSAGE, failure.message)
        assertNotNull(failure.transcript)
    }

    @Test
    fun hardeningGoldCases() {
        // Amounts & protection
        assertDraft("午饭十八块五", 1850, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "午饭")
        assertDraft("午饭两百五", 25000, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "午饭")
        assertDraft("买手机1万2", 1200000, EntryType.EXPENSE, DefaultCategories.EXPENSE_SHOPPING, "手机")
        assertDraft("午饭100块5", 10050, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "午饭")
        assertDraft("买菜十块零五", 1050, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "买菜")
        assertDraft("买菜十块零五分", 1005, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "买菜")
        assertDraft("咖啡25块5", 2550, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "咖啡")
        assertDraft("午饭一百五块", 15000, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "午饭")
        assertDraft("买电脑1万零5", 1000500, EntryType.EXPENSE, DefaultCategories.EXPENSE_SHOPPING, "电脑")
        assertDraft("买手机1.2万", 1200000, EntryType.EXPENSE, DefaultCategories.EXPENSE_SHOPPING, "手机")
        assertDraft("买了一块蛋糕25", 2500, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "一块蛋糕")
        assertDraft("买衣服原价100实付80", 8000, EntryType.EXPENSE, DefaultCategories.EXPENSE_SHOPPING, "衣服")
        assertDraft("给10086充话费50", 5000, EntryType.EXPENSE, DefaultCategories.EXPENSE_HOME, "给10086充话费")
        assertDraft("买了iPhone 16花了5999", 599900, EntryType.EXPENSE, DefaultCategories.EXPENSE_SHOPPING, "iphone16")
        assertDraft("咖啡25，余额还剩500", 2500, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "咖啡")
        assertDraft("咖啡25余额还剩500", 2500, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "咖啡")
        val splitWithUnit = success("午饭25块5打车18").drafts
        assertEquals(listOf(2550L, 1800L), splitWithUnit.map { it.amountCents })
        assertEquals(listOf("午饭", "打车"), splitWithUnit.map { it.note })

        val coffeeAndCake = success("咖啡25，余额还剩500").drafts
        assertEquals(1, coffeeAndCake.size)

        // Promo / foreign currency / long numbers / quantity block
        val promo = LedgerParser.parse("买衣服满100减20", context())
        assertTrue(promo is ParseResult.Failure)
        assertEquals(LedgerParser.PROMOTION_MESSAGE, (promo as ParseResult.Failure).message)

        val foreign = LedgerParser.parse("咖啡5美元", context())
        assertTrue(foreign is ParseResult.Failure)
        assertEquals(LedgerParser.FOREIGN_CURRENCY_MESSAGE, (foreign as ParseResult.Failure).message)

        assertTrue(LedgerParser.parse("订单12345678", context()) is ParseResult.Failure)
        assertTrue(LedgerParser.parse("买了25块巧克力", context()) is ParseResult.Failure)
        assertTrue(LedgerParser.parse("花了0元", context()) is ParseResult.Failure)
        assertTrue(LedgerParser.parse("买衣服满100减20", context()) is ParseResult.Failure)
    }

    @Test
    fun hardeningDirectionCases() {
        assertDraft("工资8000", 800000, EntryType.INCOME, DefaultCategories.INCOME_SALARY, "工资")
        assertDraft("用工资买了咖啡25", 2500, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "用工资买了咖啡")
        assertDraft("给员工发工资8000", 800000, EntryType.EXPENSE, DefaultCategories.EXPENSE_OTHER, "给员工发工资")
        assertDraft("退给客户50", 5000, EntryType.EXPENSE, DefaultCategories.EXPENSE_OTHER, "退给客户")
        assertDraft("向小王借了100", 10000, EntryType.INCOME, DefaultCategories.INCOME_OTHER, "向小王借")
        assertDraft("报销到账300", 30000, EntryType.INCOME, DefaultCategories.INCOME_OTHER, "报销")
        assertDraft("报销打车费300", 30000, EntryType.EXPENSE, DefaultCategories.EXPENSE_TRANSPORT, "报销打车费")
        assertDraft("把100块奖金捐了", 10000, EntryType.EXPENSE, DefaultCategories.EXPENSE_OTHER, "把奖金捐")
        assertDraft("帮朋友还信用卡2000", 200000, EntryType.EXPENSE, DefaultCategories.EXPENSE_OTHER, null)
    }

    @Test
    fun hardeningMultiItemCases() {
        val noPunctuation = success("午饭25打车18").drafts
        assertEquals(listOf(2500L, 1800L), noPunctuation.map { it.amountCents })
        assertEquals(listOf("午饭", "打车"), noPunctuation.map { it.note })
        assertEquals(listOf(DefaultCategories.EXPENSE_FOOD, DefaultCategories.EXPENSE_TRANSPORT), noPunctuation.map { it.categoryId })

        val chineseNumbers = success("午饭二十五，打车十八").drafts
        assertEquals(listOf(2500L, 1800L), chineseNumbers.map { it.amountCents })
        assertEquals(listOf("午饭", "打车"), chineseNumbers.map { it.note })

        val withHe = success("昨天午饭25和打车18").drafts
        assertEquals(listOf(2500L, 1800L), withHe.map { it.amountCents })
        assertEquals(listOf("午饭", "打车"), withHe.map { it.note })
        assertTrue(withHe.all { it.dateInferred })
        assertEquals(DateTimes.atNoonMillis(today.minusDays(1), zone), withHe[0].occurredAt)

        val incomePair = success("收入工资8000和奖金1000").drafts
        assertEquals(2, incomePair.size)
        assertEquals(listOf(EntryType.INCOME, EntryType.INCOME), incomePair.map { it.type })
        assertEquals(listOf(DefaultCategories.INCOME_SALARY, DefaultCategories.INCOME_BONUS), incomePair.map { it.categoryId })
        assertEquals(listOf(800000L, 100000L), incomePair.map { it.amountCents })
        assertEquals(listOf("工资", "奖金"), incomePair.map { it.note })

        val shoppingPair = success("买书45和本子12").drafts
        assertEquals(listOf(4500L, 1200L), shoppingPair.map { it.amountCents })
        assertEquals(listOf("买书", "本子"), shoppingPair.map { it.note })

        val sharedAmount = success("买了咖啡和蛋糕一共45").drafts
        assertEquals(1, sharedAmount.size)
        assertEquals(4500, sharedAmount[0].amountCents)
        assertEquals("咖啡和蛋糕", sharedAmount[0].note)
        assertEquals(DefaultCategories.EXPENSE_FOOD, sharedAmount[0].categoryId)

        val heNiu = success("买和牛火锅25").drafts
        assertEquals(1, heNiu.size)
        assertEquals("和牛火锅", heNiu[0].note)

        val mixed = success("工资8000交房租2500").drafts
        assertEquals(2, mixed.size)
        assertEquals(EntryType.INCOME, mixed[0].type)
        assertEquals(EntryType.EXPENSE, mixed[1].type)
        assertEquals(DefaultCategories.EXPENSE_HOME, mixed[1].categoryId)
    }

    @Test
    fun hardeningDateAndMetaCases() {
        val meta = single("今天帮我记昨天午饭25")
        assertEquals(DateTimes.atNoonMillis(today.minusDays(1), zone), meta.occurredAt)
        assertEquals("午饭", meta.note)
        assertTrue(meta.dateInferred)

        val filler = single("嗯那个昨天打车花了18块钱")
        assertEquals(DateTimes.atNoonMillis(today.minusDays(1), zone), filler.occurredAt)
        assertEquals("打车", filler.note)
        assertEquals(1800, filler.amountCents)

        val bookDate = single("3月5号买书45")
        assertEquals(DateTimes.atNoonMillis(LocalDate.of(2026, 3, 5), zone), bookDate.occurredAt)
        assertEquals("买书", bookDate.note)
        assertTrue(bookDate.dateInferred)

        val bigAgo = single("大前天买菜30")
        assertEquals(DateTimes.atNoonMillis(today.minusDays(3), zone), bigAgo.occurredAt)

        val lastNightSnack = single("昨晚宵夜35")
        assertEquals(DateTimes.atNoonMillis(today.minusDays(1), zone), lastNightSnack.occurredAt)
        assertEquals(DefaultCategories.EXPENSE_FOOD, lastNightSnack.categoryId)

        val explicitCategory = Category(
            id = "cat_lunchbox",
            name = "工作餐",
            type = EntryType.EXPENSE,
            glyph = "餐",
            color = 0xFF9A6B22,
            keywords = emptyList(),
            isBuiltIn = false,
            sortOrder = 30,
        )
        val ctx = context(categories = DefaultCategories.DEFAULT_CATEGORIES + explicitCategory)
        val mentioned = single("午饭25记工作餐", ctx)
        assertEquals("cat_lunchbox", mentioned.categoryId)
        assertEquals("午饭", mentioned.note)

        val twoMentioned = success("午饭25记工作餐，打车18", ctx).drafts
        assertEquals(listOf("cat_lunchbox", DefaultCategories.EXPENSE_TRANSPORT), twoMentioned.map { it.categoryId })
    }

    @Test
    fun strictBareNumbersDoNotSwallowModels() {
        val model = single("小米14手机3000元")
        assertEquals(300000, model.amountCents)
        assertEquals("小米14手机", model.note)
        assertEquals(DefaultCategories.EXPENSE_SHOPPING, model.categoryId)

        val iPhone = single("iPhone15 8000元")
        assertEquals(800000, iPhone.amountCents)
        assertEquals("iphone15", iPhone.note)

        val iphoneWithSpaces = single("买了iPhone 16花了5999")
        assertEquals(599900, iphoneWithSpaces.amountCents)
        assertEquals(DefaultCategories.EXPENSE_SHOPPING, iphoneWithSpaces.categoryId)
    }

    @Test
    fun reviewRegressionsAmountsAndNouns() {
        assertDraft("买五花肉30", 3000, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "五花肉")
        assertDraft("买三明治25", 2500, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "三明治")
        assertDraft("买二手手机500", 50000, EntryType.EXPENSE, DefaultCategories.EXPENSE_SHOPPING, "二手手机")
        assertTrue(LedgerParser.parse("买二手书", context()) is ParseResult.Failure)
        assertDraft("买八角5块", 500, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "八角")
        assertDraft("买三角尺5块", 500, EntryType.EXPENSE, DefaultCategories.EXPENSE_OTHER, "三角尺")
        assertDraft("买一块五花肉30", 3000, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "一块五花肉")
        assertDraft("两块排骨30", 3000, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "两块排骨")
        assertDraft("一块炸鸡15", 1500, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "一块炸鸡")
        assertDraft("一块儿吃饭花了80", 8000, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "一块儿吃饭")
        assertDraft("买2对耳环30", 3000, EntryType.EXPENSE, DefaultCategories.EXPENSE_SHOPPING, "2对耳环")
        assertDraft("买拿铁18", 1800, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "拿铁")

        assertEquals(1250, single("午饭十二块五买咖啡").amountCents)
        assertEquals(150, single("一块五买瓶水").amountCents)
        assertDraft("吃饭十几块", 1000, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "吃饭")
        assertDraft("打车二十几块", 2000, EntryType.EXPENSE, DefaultCategories.EXPENSE_TRANSPORT, "打车")
        assertDraft("饭费几百块", 10000, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "饭费")
        assertDraft("收入两百五万", 250000000, EntryType.INCOME, DefaultCategories.INCOME_OTHER, null)

        assertTrue(LedgerParser.parse("咖啡$5", context()) is ParseResult.Failure)
        assertTrue(LedgerParser.parse("午饭€5", context()) is ParseResult.Failure)
    }

    @Test
    fun reviewRegressionsDirection() {
        assertDraft("妈妈给我转了1000", 100000, EntryType.INCOME, DefaultCategories.INCOME_OTHER, "妈妈给我转")
        assertDraft("朋友给我转了500", 50000, EntryType.INCOME, DefaultCategories.INCOME_OTHER, null)
        assertDraft("微信转我500", 50000, EntryType.INCOME, DefaultCategories.INCOME_OTHER, null)
        assertDraft("发我500", 50000, EntryType.INCOME, DefaultCategories.INCOME_OTHER, null)
        assertDraft("借我500", 50000, EntryType.INCOME, DefaultCategories.INCOME_OTHER, null)
        assertDraft("收到还款2000", 200000, EntryType.INCOME, DefaultCategories.INCOME_OTHER, "还款")
        assertDraft("收房租2000", 200000, EntryType.INCOME, DefaultCategories.INCOME_OTHER, "收房租")
        assertDraft("支付利息50", 5000, EntryType.EXPENSE, DefaultCategories.EXPENSE_OTHER, "利息")
        assertDraft("给员工发奖金8000", 800000, EntryType.EXPENSE, DefaultCategories.EXPENSE_OTHER, "给员工发奖金")
        assertDraft("支付宝收款500", 50000, EntryType.INCOME, DefaultCategories.INCOME_OTHER, "收款")
        assertDraft("收微信红包200", 20000, EntryType.INCOME, DefaultCategories.INCOME_GIFT, "收微信红包")
        assertDraft("领了红包200", 20000, EntryType.INCOME, DefaultCategories.INCOME_GIFT, "领了红包")
        assertDraft("卖旧手机500", 50000, EntryType.INCOME, DefaultCategories.INCOME_OTHER, "卖旧手机")
        assertDraft("外卖35", 3500, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "外卖")
        assertDraft("收利息50", 5000, EntryType.INCOME, DefaultCategories.INCOME_INVEST, "收利息")
    }

    @Test
    fun reviewRegressionsMultiWhitespaceAndProtection() {
        val three = success("午饭25块打车18买水3").drafts
        assertEquals(listOf(2500L, 1800L, 300L), three.map { it.amountCents })
        assertEquals(listOf("午饭", "打车", "买水"), three.map { it.note })

        val morning = success("早饭8元午饭25打车18").drafts
        assertEquals(listOf(800L, 2500L, 1800L), morning.map { it.amountCents })
        assertEquals(
            listOf(DefaultCategories.EXPENSE_FOOD, DefaultCategories.EXPENSE_FOOD, DefaultCategories.EXPENSE_TRANSPORT),
            morning.map { it.categoryId },
        )

        val tea = success("午饭25打车18块奶茶20块").drafts
        assertEquals(listOf(2500L, 1800L, 2000L), tea.map { it.amountCents })
        assertEquals(listOf("午饭", "打车", "奶茶"), tea.map { it.note })

        val refuel = success("午饭25加油200").drafts
        assertEquals(listOf(2500L, 20000L), refuel.map { it.amountCents })
        assertEquals(listOf(DefaultCategories.EXPENSE_FOOD, DefaultCategories.EXPENSE_TRANSPORT), refuel.map { it.categoryId })
        assertEquals(listOf("午饭", "加油"), refuel.map { it.note })

        assertDraft("小米14 5999", 599900, EntryType.EXPENSE, DefaultCategories.EXPENSE_SHOPPING, "小米14")
        assertDraft("iPhone15 5999", 599900, EntryType.EXPENSE, DefaultCategories.EXPENSE_SHOPPING, "iphone15")
        assertDraft("小米14 3000元", 300000, EntryType.EXPENSE, DefaultCategories.EXPENSE_SHOPPING, "小米14")
        val apple = single("苹果15 6000元")
        assertEquals(600000, apple.amountCents)
        assertEquals("苹果15", apple.note)

        assertDraft("还信用卡欠款2000", 200000, EntryType.EXPENSE, DefaultCategories.EXPENSE_OTHER, "还信用卡欠款")
        assertDraft("余额充值100", 10000, EntryType.EXPENSE, DefaultCategories.EXPENSE_OTHER, "余额充值")
        assertDraft("交剩余房租1000", 100000, EntryType.EXPENSE, DefaultCategories.EXPENSE_HOME, "交剩余房租")
        assertDraft("收到欠款500", 50000, EntryType.INCOME, DefaultCategories.INCOME_OTHER, "欠款")

        assertDraft("午饭25微信支付", 2500, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "午饭")
        assertDraft("交房租2000微信", 200000, EntryType.EXPENSE, DefaultCategories.EXPENSE_HOME, "交房租")
        assertDraft("交100电费", 10000, EntryType.EXPENSE, DefaultCategories.EXPENSE_HOME, "交电费")
        assertDraft("充100话费", 10000, EntryType.EXPENSE, DefaultCategories.EXPENSE_HOME, "充话费")
        assertDraft("打车18支付宝", 1800, EntryType.EXPENSE, DefaultCategories.EXPENSE_TRANSPORT, "打车")
        assertDraft("午饭25 微信", 2500, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "午饭")
        val thanks = single("昨天午饭25谢谢")
        assertEquals(2500, thanks.amountCents)
        assertEquals("午饭", thanks.note)
        assertTrue(thanks.dateInferred)
        assertEquals(DateTimes.atNoonMillis(today.minusDays(1), zone), thanks.occurredAt)

        assertDraft("午饭25.", 2500, EntryType.EXPENSE, DefaultCategories.EXPENSE_FOOD, "午饭")
        val plus = success("午饭25+打车18").drafts
        assertEquals(listOf(2500L, 1800L), plus.map { it.amountCents })
    }

    @Test
    fun reviewRegressionsTotalsPromosAndDates() {
        val lunchDinner = success("午饭25，晚饭30，一共花了55").drafts
        assertEquals(2, lunchDinner.size)
        assertEquals(listOf(2500L, 3000L), lunchDinner.map { it.amountCents })
        assertEquals(listOf("午饭", "晚饭"), lunchDinner.map { it.note })

        val totalFirst = success("一共花了55，午饭25，晚饭30").drafts
        assertEquals(listOf(2500L, 3000L), totalFirst.map { it.amountCents })

        val onlyTotal = success("一共花了55").drafts
        assertEquals(1, onlyTotal.size)
        assertEquals(5500, onlyTotal[0].amountCents)

        val mismatch = success("午饭25，晚饭30，一共花了60").drafts
        assertEquals(listOf(2500L, 3000L), mismatch.map { it.amountCents })

        // Run-on total glued after items with no separator must not become a third entry.
        val glued = success("午饭25打车18一共43").drafts
        assertEquals(2, glued.size)
        assertEquals(listOf(2500L, 1800L), glued.map { it.amountCents })
        val gluedWords = success("午饭25打车18总共43").drafts
        assertEquals(2, gluedWords.size)
        assertEquals(listOf(2500L, 1800L), gluedWords.map { it.amountCents })

        val promo1 = LedgerParser.parse("买衣服满100立减20", context())
        assertTrue(promo1 is ParseResult.Failure)
        assertEquals(LedgerParser.PROMOTION_MESSAGE, (promo1 as ParseResult.Failure).message)

        val promoMixed = LedgerParser.parse("打车18，买衣服满100减20", context())
        assertTrue(promoMixed is ParseResult.Failure)
        assertEquals(LedgerParser.PROMOTION_MESSAGE, (promoMixed as ParseResult.Failure).message)

        assertDraft("买衣服原价100打8折实付80", 8000, EntryType.EXPENSE, DefaultCategories.EXPENSE_SHOPPING, "衣服")

        val future = single("12月22日打车18")
        assertEquals(DateTimes.atNoonMillis(LocalDate.of(2025, 12, 22), zone), future.occurredAt)
        val future2 = single("12月23日打车18")
        assertEquals(DateTimes.atNoonMillis(LocalDate.of(2025, 12, 23), zone), future2.occurredAt)
        val dec1 = single("12月1日打车18")
        assertEquals(DateTimes.atNoonMillis(LocalDate.of(2026, 12, 1), zone), dec1.occurredAt)

        val lastNight2 = single("昨晚上吃饭花了80")
        assertEquals(DateTimes.atNoonMillis(today.minusDays(1), zone), lastNight2.occurredAt)
        assertEquals("吃饭", lastNight2.note)
    }

    @Test
    fun transcriptAndRawTextArePreserved() {
        val result = success(" 午饭花了25块 ")
        assertEquals("午饭花了25块", result.transcript)
        val draft = result.drafts.single()
        assertEquals("午饭花了25块", draft.rawText)
        assertTrue(draft.autoClassified)
    }
}
