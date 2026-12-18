package com.yibi.ledger

import com.yibi.ledger.domain.EntryType
import com.yibi.ledger.domain.PaymentNotificationParser
import com.yibi.ledger.domain.PaymentSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PaymentNotificationParserTest {

    @Test
    fun wechatExpenseNotificationIsParsed() {
        val result = PaymentNotificationParser.parse(
            packageName = "com.tencent.mm",
            title = "微信支付",
            text = "已支付¥28.00",
            bigText = null,
            postedAt = 1_700_000_000_000L,
        )
        assertNotNull(result)
        assertEquals(PaymentSource.WECHAT, result!!.source)
        assertEquals(EntryType.EXPENSE, result.type)
        assertEquals(2800L, result.amountCents)
        assertEquals(1_700_000_000_000L, result.occurredAt)
    }

    @Test
    fun wechatMerchantIsExtracted() {
        val result = PaymentNotificationParser.parse(
            packageName = "com.tencent.mm",
            title = "微信支付",
            text = "微信支付凭证：向瑞幸咖啡付款¥9.90",
            bigText = null,
            postedAt = 1000L,
        )
        assertNotNull(result)
        assertEquals(990L, result!!.amountCents)
        assertEquals("瑞幸咖啡", result.merchant)
        assertEquals(EntryType.EXPENSE, result.type)
    }

    @Test
    fun wechatCollectionIsIncome() {
        val result = PaymentNotificationParser.parse(
            packageName = "com.tencent.mm",
            title = "微信支付",
            text = "收款到账¥100.00",
            bigText = null,
            postedAt = 1000L,
        )
        assertNotNull(result)
        assertEquals(EntryType.INCOME, result!!.type)
        assertEquals(10000L, result.amountCents)
    }

    @Test
    fun wechatChatMessageIsIgnored() {
        val result = PaymentNotificationParser.parse(
            packageName = "com.tencent.mm",
            title = "张三",
            text = "张三: 转你20元",
            bigText = null,
            postedAt = 1000L,
        )
        assertNull(result)
    }

    @Test
    fun alipayExpenseAndRefundAreParsed() {
        val expense = PaymentNotificationParser.parse(
            packageName = "com.eg.android.AlipayGphone",
            title = "支付宝",
            text = "你已成功付款12.00元",
            bigText = null,
            postedAt = 1000L,
        )
        assertNotNull(expense)
        assertEquals(PaymentSource.ALIPAY, expense!!.source)
        assertEquals(EntryType.EXPENSE, expense.type)
        assertEquals(1200L, expense.amountCents)

        val refund = PaymentNotificationParser.parse(
            packageName = "com.eg.android.AlipayGphone",
            title = "支付助手",
            text = "退款成功 ¥15.50 已原路退回",
            bigText = null,
            postedAt = 1000L,
        )
        assertNotNull(refund)
        assertEquals(EntryType.INCOME, refund!!.type)
        assertEquals(1550L, refund.amountCents)
    }

    @Test
    fun alipayCollectionIsIncome() {
        val result = PaymentNotificationParser.parse(
            packageName = "com.eg.android.AlipayGphone",
            title = "支付宝",
            text = "你有一笔收款到账100元",
            bigText = null,
            postedAt = 1000L,
        )
        assertNotNull(result)
        assertEquals(EntryType.INCOME, result!!.type)
        assertEquals(10000L, result.amountCents)
    }

    @Test
    fun bankNotificationWithGroupedAmountIsParsed() {
        val expense = PaymentNotificationParser.parse(
            packageName = "com.icbc",
            title = "工商银行",
            text = "您尾号1234的储蓄卡12月18日消费人民币1,234.50元，余额5000元",
            bigText = null,
            postedAt = 1000L,
        )
        assertNotNull(expense)
        assertEquals(PaymentSource.BANK, expense!!.source)
        assertEquals(EntryType.EXPENSE, expense.type)
        assertEquals(123450L, expense.amountCents)

        val income = PaymentNotificationParser.parse(
            packageName = "cmb.pb",
            title = "招商银行",
            text = "您好，您账户12月18日入账人民币8000.00元",
            bigText = null,
            postedAt = 1000L,
        )
        assertNotNull(income)
        assertEquals(EntryType.INCOME, income!!.type)
        assertEquals(800000L, income.amountCents)
    }

    @Test
    fun promotionAndPromoAmountsAreIgnored() {
        assertNull(
            PaymentNotificationParser.parse(
                packageName = "com.eg.android.AlipayGphone",
                title = "支付宝",
                text = "支付宝送你一张消费券，满20减5元",
                bigText = null,
                postedAt = 1000L,
            )
        )
        assertNull(
            PaymentNotificationParser.parse(
                packageName = "com.tencent.mm",
                title = "微信支付",
                text = "立减金5元已到账，点击领取",
                bigText = null,
                postedAt = 1000L,
            )
        )
    }

    @Test
    fun amountWithoutCurrencyUnitAfterCueIsParsed() {
        val result = PaymentNotificationParser.parse(
            packageName = "com.eg.android.AlipayGphone",
            title = "支付宝",
            text = "付款成功 25",
            bigText = null,
            postedAt = 1000L,
        )
        assertNotNull(result)
        assertEquals(2500L, result!!.amountCents)
        assertEquals(EntryType.EXPENSE, result.type)
    }

    @Test
    fun unknownPackageIsIgnored() {
        assertNull(
            PaymentNotificationParser.parse(
                packageName = "com.example.chat",
                title = "好友",
                text = "已支付¥28.00",
                bigText = null,
                postedAt = 1000L,
            )
        )
    }
}
