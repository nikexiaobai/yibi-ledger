package com.yibi.ledger

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToLog
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.semantics.SemanticsActions
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yibi.ledger.domain.DateTimes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.runner.RunWith

private class ClearDataRule : TestWatcher() {
    override fun starting(description: Description) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.deleteDatabase("yibi_ledger.db")
        context.getSharedPreferences("yibi_settings", Context.MODE_PRIVATE).edit().clear().commit()
    }
}

@RunWith(AndroidJUnit4::class)
class LedgerUiTest {
    private val composeRule = createAndroidComposeRule<MainActivity>()
    @get:Rule
    val chain: RuleChain = RuleChain.outerRule(ClearDataRule()).around(composeRule)

    private fun waitForText(text: String, substring: Boolean = false, timeout: Long = 10_000) {
        composeRule.waitUntil(timeout) {
            composeRule.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitForDesc(desc: String, substring: Boolean = false, timeout: Long = 10_000) {
        composeRule.waitUntil(timeout) {
            composeRule.onAllNodesWithContentDescription(desc, substring = substring).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun click(text: String, substring: Boolean = false) {
        waitForText(text, substring)
        val node = composeRule.onAllNodesWithText(text, substring = substring).onFirst()
        runCatching { node.performScrollTo() }
        composeRule.waitForIdle()
        val config = node.fetchSemanticsNode().config
        if (config.contains(SemanticsActions.OnClick)) {
            node.performClick()
        } else {
            node.performTouchInput { click() }
        }
        composeRule.waitForIdle()
    }

    private fun clickDesc(desc: String, substring: Boolean = false) {
        waitForDesc(desc, substring)
        val node = composeRule.onAllNodesWithContentDescription(desc, substring = substring).onFirst()
        runCatching { node.performScrollTo() }
        composeRule.waitForIdle()
        val config = node.fetchSemanticsNode().config
        if (config.contains(SemanticsActions.OnClick)) {
            node.performClick()
        } else {
            node.performTouchInput { click() }
        }
        composeRule.waitForIdle()
    }

    private fun waitAfterSaveAndScrollTo(text: String) {
        composeRule.waitForIdle()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodes(androidx.compose.ui.test.hasScrollAction()).fetchSemanticsNodes().isNotEmpty()
        }
        scrollMainToText(text)
        waitForText(text)
    }

    private fun waitForHome() {
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText("账本").fetchSemanticsNodes().isNotEmpty() &&
                (composeRule.onAllNodesWithText("这一页还空着").fetchSemanticsNodes().isNotEmpty() ||
                    composeRule.onAllNodesWithText("本月支出").fetchSemanticsNodes().isNotEmpty())
        }
    }

    private fun scrollMainToText(text: String) {
        try {
            composeRule.onAllNodes(androidx.compose.ui.test.hasScrollAction()).onFirst().performScrollToNode(hasText(text))
        } catch (_: Throwable) {
            composeRule.onNodeWithText(text).performScrollTo()
        }
        composeRule.waitForIdle()
    }

    private fun scrollMainToTop() {
        try {
            composeRule.onAllNodes(androidx.compose.ui.test.hasScrollAction()).onFirst().performScrollToIndex(0)
        } catch (_: Throwable) {
        }
        composeRule.waitForIdle()
    }

    private fun switchToTextIfNeeded() {
        if (composeRule.onAllNodesWithText("文字").fetchSemanticsNodes().isNotEmpty()) {
            click("文字")
        }
        waitForDesc("输入记账内容")
    }

    private fun openTextCapture() {
        waitForHome()
        if (composeRule.onAllNodesWithText("说一句，记一笔").fetchSemanticsNodes().isNotEmpty()) {
            click("说一句，记一笔")
        } else {
            clickDesc("记一笔，语音记账，也可以打字")
        }
        waitForText("记一笔")
        switchToTextIfNeeded()
    }

    private fun enterTextAndPreview(text: String) {
        composeRule.onNodeWithContentDescription("输入记账内容").performTextInput(text)
        composeRule.waitForIdle()
        click("整理成账单")
    }

    @Test
    fun transcriptRetryAndCancelPreserveEditedDraftUntilSuccessfulReparse() {
        openTextCapture()
        enterTextAndPreview("大车21块")
        waitForText("待核对")
        composeRule.onNodeWithContentDescription("金额").performTextReplacement("23")
        click("改原文")
        waitForDesc("记账原文")
        composeRule.onNodeWithContentDescription("记账原文").performTextReplacement("只有文字")
        click("重新整理")
        waitForText("没有听出金额", substring = true)
        click("返回原草稿")
        waitForText("23")
        waitForText("待核对")

        click("改原文")
        waitForDesc("记账原文")
        composeRule.onNodeWithContentDescription("记账原文").performTextReplacement("打车，21块，午饭，25元")
        click("重新整理")
        waitForText("记这 2 笔？")
        waitForText("交通")
        waitForText("餐饮")
        assertTrue(composeRule.onAllNodesWithText("待核对").fetchSemanticsNodes().isEmpty())
        click("确认记 2 笔")
        waitForText("已记 2 笔", substring = true)
    }

    @Test
    fun textFlowMultiItemsAutoClassifyAndUndo() {
        openTextCapture()
        enterTextAndPreview("昨天午饭花了25块，打车18.5")
        waitForText("记这 2 笔？")
        waitForText("餐饮")
        waitForText("交通")
        waitForText("昨天 · ", substring = true)
        waitForText("共 2 笔", substring = true)
        click("确认记 2 笔")
        waitForText("已记 2 笔", substring = true)
        waitAfterSaveAndScrollTo("最近账目")
        assertTrue(composeRule.onAllNodesWithText("餐饮").fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeRule.onAllNodesWithText("交通").fetchSemanticsNodes().isNotEmpty())
        click("撤销")
        waitForText("已撤销")
        waitForText("这一页还空着")
    }

    @Test
    fun manualEntryEditDeleteAndRestore() {
        waitForHome()
        click("手动记一笔")
        waitForText("手动记一笔")
        waitForDesc("金额")
        composeRule.onNodeWithContentDescription("金额").performTextInput("36.5")
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("备注").performTextInput("牛肉面")
        composeRule.waitForIdle()
        click("未分类")
        waitForText("选择分类")
        click("餐饮")
        waitForText("记上")
        click("记上")
        waitForText("已记 1 笔 · 支出 ¥36.50")
        waitAfterSaveAndScrollTo("最近账目")
        assertTrue(composeRule.onAllNodesWithText("牛肉面").fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeRule.onAllNodesWithText("¥36.50", substring = true).fetchSemanticsNodes().isNotEmpty())

        click("牛肉面")
        waitForText("编辑记录")
        composeRule.onNodeWithContentDescription("金额").performTextReplacement("40")
        composeRule.waitForIdle()
        click("保存修改")
        waitForText("已保存修改")
        scrollMainToText("牛肉面")
        waitForText("¥40.00", substring = true)

        click("牛肉面")
        waitForText("编辑记录")
        click("删除这笔账目")
        waitForText("已删除 · 牛肉面 ¥40.00")
        waitForText("这一页还空着")
        click("撤销")
        waitForText("已恢复")
        waitAfterSaveAndScrollTo("牛肉面")
    }

    @Test
    fun customCategoryKeywordLearningAndFreeDelete() {
        waitForHome()
        // Create a custom category with a keyword for voice/text auto-classification
        clickDesc("设置")
        waitForText("设置")
        click("分类管理")
        waitForText("CATEGORIES")
        click("＋ 新建支出分类")
        waitForText("新建分类")
        composeRule.onNodeWithContentDescription("分类名称").performTextInput("宠物")
        composeRule.onNodeWithContentDescription("分类关键词").performTextInput("猫粮、狗粮")
        composeRule.waitForIdle()
        click("保存")
        waitForText("宠物")
        assertTrue(composeRule.onAllNodesWithText("关键字：猫粮、狗粮").fetchSemanticsNodes().isNotEmpty())
        clickDesc("返回")
        waitForText("设置")
        clickDesc("返回")
        waitForHome()

        // Keyword auto-classification
        if (composeRule.onAllNodesWithText("说一句，记一笔").fetchSemanticsNodes().isNotEmpty()) {
            click("说一句，记一笔")
        } else {
            clickDesc("记一笔，语音记账，也可以打字")
        }
        waitForText("记一笔")
        switchToTextIfNeeded()
        enterTextAndPreview("猫粮80")
        waitForText("记这一笔？")
        waitForText("宠物")
        click("记上")
        waitForText("已记 1 笔 · 支出 ¥80.00")
        waitAfterSaveAndScrollTo("最近账目")

        // Delete the category; record should survive and move to 未分类
        clickDesc("设置")
        waitForText("设置")
        click("分类管理")
        waitForText("宠物")
        click("宠物")
        waitForText("编辑分类")
        click("删除分类")
        waitForText("删除分类「宠物」？")
        waitForText("该分类下有 1 笔记录", substring = true)
        click("删除并移到未分类")
        waitForText("已删除分类「宠物」", substring = true)
        waitForText("餐饮")
        assertTrue(composeRule.onAllNodesWithText("宠物").fetchSemanticsNodes().isEmpty())
        clickDesc("返回")
        waitForText("设置")
        clickDesc("返回")
        waitAfterSaveAndScrollTo("猫粮")
        assertTrue(composeRule.onAllNodesWithText("未分类").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun historySearchFilterAndPeriods() {
        openTextCapture()
        val bookDate = DateTimes.fullDate(DateTimes.today().minusDays(10))
        enterTextAndPreview("${bookDate}买书45，昨天午饭25，今天打车18.5，今天工资到账8000，前天买菜40")
        waitForText("记这 5 笔？")
        click("确认记 5 笔")
        waitForText("已记 5 笔", substring = true)
        composeRule.waitForIdle()

        // Period switching on home
        click("年")
        waitForText("十二个月")
        scrollMainToText("按月查看")
        waitForText("按月查看")
        scrollMainToTop()
        click("月")
        scrollMainToText("最近账目")
        waitForText("最近账目")
        scrollMainToTop()
        click("周")
        waitForText("七日支出")
        click("日")
        waitForText("今日支出", substring = true)

        // History tab
        click("明细")
        waitForText("共 5 笔")
        // Search by keyword
        composeRule.onNodeWithContentDescription("搜索记录").performTextInput("奶茶")
        composeRule.waitForIdle()
        waitForText("没找到“奶茶”")
        click("清除搜索")
        waitForText("共 5 笔")
        // Search by amount prefix
        composeRule.onNodeWithContentDescription("搜索记录").performTextReplacement("8000")
        composeRule.waitForIdle()
        waitForText("共 1 笔")
        waitForText("工资")
        // Search by date text
        composeRule.onNodeWithContentDescription("搜索记录").performTextReplacement(bookDate)
        composeRule.waitForIdle()
        waitForText("共 1 笔")
        waitForText("买书")
        // Clear search and filter by 今天 + 支出
        clickDesc("清除搜索")
        waitForText("共 5 笔")
        clickDesc("筛选", substring = true)
        waitForText("筛选")
        click("今天")
        click("支出")
        click("应用筛选")
        waitForText("共 1 笔")
        waitForText("打车")
        // Removable chip to remove time filter; type=支出 remains -> 4 expense entries
        click("今天")
        waitForText("共 4 笔")
        click("清除全部")
        waitForText("共 5 笔")
    }

    @Test
    fun fontScalePresetsAndPersistence() {
        waitForHome()
        clickDesc("设置")
        waitForText("显示大小")
        waitForText("100%")
        click("大字 140%")
        waitForText("140%")
        composeRule.waitForIdle()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val prefs = context.getSharedPreferences("yibi_settings", Context.MODE_PRIVATE)
        assertEquals(1.4f, prefs.getFloat("font_scale", 1f), 0.001f)
        click("+5%")
        waitForText("145%")
        click("恢复 100%")
        waitForText("100%")
        assertEquals(1.0f, prefs.getFloat("font_scale", 1f), 0.001f)

        // Continuous slider semantics action
        val slider = composeRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))
        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(1.25f) }
        composeRule.waitForIdle()
        waitForText("125%")
    }

    @Test
    fun learnedCategoryFromCorrectionAndPickerOnlyShowsExistingCategories() {
        waitForHome()
        // Create a category without keywords
        clickDesc("设置")
        waitForText("设置")
        click("分类管理")
        waitForText("CATEGORIES")
        click("＋ 新建支出分类")
        waitForText("新建分类")
        composeRule.onNodeWithContentDescription("分类名称").performTextInput("咖啡")
        composeRule.waitForIdle()
        click("保存")
        waitForText("咖啡")
        clickDesc("返回")
        waitForText("设置")
        clickDesc("返回")
        waitForHome()

        // "阿萨姆32" initially falls back to 其他; user corrects to 咖啡 and saves
        clickDesc("记一笔，语音记账，也可以打字")
        waitForText("记一笔")
        switchToTextIfNeeded()
        enterTextAndPreview("阿萨姆32")
        waitForText("记这一笔？")
        waitForText("其他")
        click("更改 ›")
        waitForText("选择分类")
        click("咖啡")
        waitForText("记上")
        waitForText("咖啡")
        click("记上")
        waitForText("已记 1 笔 · 支出 ¥32.00")
        // Undo should also revert the learned rule created by this save.
        click("撤销")
        waitForText("已撤销")
        composeRule.waitForIdle()

        // Redo the correction, this time keeping it
        clickDesc("记一笔，语音记账，也可以打字")
        waitForText("记一笔")
        switchToTextIfNeeded()
        enterTextAndPreview("阿萨姆32")
        waitForText("记这一笔？")
        waitForText("其他") // learned rule was reverted by undo
        click("更改 ›")
        waitForText("选择分类")
        click("咖啡")
        waitForText("记上")
        click("记上")
        waitForText("已记 1 笔 · 支出 ¥32.00")
        composeRule.waitForIdle()

        // Next time the same phrase is remembered automatically
        clickDesc("记一笔，语音记账，也可以打字")
        waitForText("记一笔")
        switchToTextIfNeeded()
        enterTextAndPreview("阿萨姆32")
        waitForText("记这一笔？")
        waitForText("沿用上次的分类")
        waitForText("咖啡")
        // Overwrite closes; draft discarded
        composeRule.onAllNodesWithContentDescription("关闭").onFirst().performClick()
        composeRule.waitForIdle()
        waitForText("放弃这笔草稿？")
        click("放弃")
        composeRule.waitForIdle()

        // The category picker only chooses among existing categories; it never creates one inline.
        clickDesc("记一笔，语音记账，也可以打字")
        waitForText("记一笔")
        switchToTextIfNeeded()
        enterTextAndPreview("猫砂45")
        waitForText("记这一笔？")
        click("更改 ›")
        waitForText("选择分类")
        waitForText("只会在现有分类里归类，不会自己新建分类", substring = true)
        assertTrue(composeRule.onAllNodesWithText("＋ 新建分类").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("新建分类").fetchSemanticsNodes().isEmpty())
        click("其他")
        waitForText("记上")
        waitForText("其他")
        click("记上")
        waitForText("已记 1 笔 · 支出 ¥45.00")
    }

    @Test
    fun monthlyBudgetSetEditClearAndLiveRemaining() {
        waitForHome()
        // Set a budget from Settings.
        clickDesc("设置")
        waitForText("设置")
        click("每月预算")
        waitForText("每月预算")
        composeRule.onNodeWithContentDescription("预算金额").performTextInput("3000")
        composeRule.waitForIdle()
        click("保存预算")
        waitForText("每月 ¥3,000.00", substring = true)
        clickDesc("返回")
        waitForHome()
        waitForText("本月预算")
        waitForText("还剩")
        waitForText("¥3,000.00", substring = true)

        // Adding an expense reduces the remaining live.
        openTextCapture()
        enterTextAndPreview("午饭28")
        waitForText("记这一笔？")
        click("记上")
        waitForText("已记 1 笔", substring = true)
        waitForText("¥2,972.00", substring = true)

        // Editing the budget updates the remaining live.
        click("本月预算")
        waitForText("保存预算")
        composeRule.onNodeWithContentDescription("预算金额").performTextReplacement("5000")
        composeRule.waitForIdle()
        click("保存预算")
        waitForText("¥4,972.00", substring = true)

        // Clearing removes the budget block.
        click("本月预算")
        waitForText("清除预算", substring = true)
        click("清除预算", substring = true)
        waitForText("设置每月预算")
    }

    @Test
    fun captureHeaderXGuardsTypedDraftWithDiscardConfirm() {
        openTextCapture()
        composeRule.onNodeWithContentDescription("输入记账内容").performTextInput("午饭28")
        composeRule.waitForIdle()
        clickDesc("关闭")
        waitForText("放弃这笔草稿？")
        click("继续填写")
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithText("午饭28").fetchSemanticsNodes().isNotEmpty())
        clickDesc("关闭")
        waitForText("放弃这笔草稿？")
        click("放弃")
        waitForHome()
    }

    @Test
    fun reselectingTodayInDatePickerDoesNotMarkDraftDirty() {
        waitForHome()
        click("手动记一笔")
        waitForText("手动记一笔")
        composeRule.onNodeWithContentDescription("金额").performTextInput("36.5")
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("备注").performTextInput("牛肉面")
        composeRule.waitForIdle()
        click("记上")
        waitForText("已记 1 笔", substring = true)
        click("牛肉面")
        waitForText("编辑记录")
        clickDesc("更改日期")
        waitForText("选择日期")
        click("今天 · ${DateTimes.monthDay(DateTimes.today())}")
        waitForText("编辑记录")
        clickDesc("关闭")
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithText("放弃修改？").fetchSemanticsNodes().isEmpty())
        waitForHome()
    }
}
