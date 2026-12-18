package com.yibi.ledger.domain

import java.math.BigDecimal
import java.math.RoundingMode

data class ParsedPayment(
    val source: PaymentSource,
    val type: EntryType,
    val amountCents: Long,
    val merchant: String,
    val occurredAt: Long,
    val rawText: String,
)

/**
 * Pure, deterministic parser for payment notifications from WeChat Pay, Alipay, UnionPay and
 * common bank apps. Deliberately conservative: anything that does not clearly look like a
 * completed transaction is ignored so chat messages and marketing never become ledger entries.
 */
object PaymentNotificationParser {
    private const val MAX_AMOUNT_CENTS = 100_000_000_00L // ¥100,000,000

    private val WECHAT_PACKAGES = setOf("com.tencent.mm")
    private val ALIPAY_PACKAGES = setOf("com.eg.android.AlipayGphone", "com.alipay.android.app")
    private val UNIONPAY_PACKAGES = setOf("com.unionpay", "com.unionpay.cloudpay")
    private val BANK_PACKAGES = setOf(
        "com.icbc",
        "com.icbc.im",
        "com.chinamworld.main",
        "com.android.bankabc",
        "com.chinamworld.bocmbci",
        "cmb.pb",
        "com.cmbchina.ccd.pluto.cmbActivity",
        "com.bankcomm.Bankcomm",
        "com.yitong.mbank.psbc",
        "com.pingan.paces.ccms",
        "com.ecitic.bank.mobile",
        "com.cebbank.mobile.cemb",
        "cn.com.cmbc.newmbank",
        "cn.com.spdb.mobilebank.per",
        "com.cib.cibmb",
        "com.hxb.mobile.client",
        "com.cgbchina.xpt",
        "com.bankofbeijing.mobilebanking",
    )

    private const val NAME_CHARS = "\\u4e00-\\u9fffA-Za-z0-9·&_\\-()（）"

    private val AMOUNT_PATTERNS = listOf(
        Regex("(?:¥|￥)\\s*(\\d[\\d,]*(?:\\.\\d{1,2})?)"),
        Regex("(?:人民币|RMB|CNY)\\s*(?:[¥￥]\\s*)?(\\d[\\d,]*(?:\\.\\d{1,2})?)", RegexOption.IGNORE_CASE),
        Regex("(\\d[\\d,]*(?:\\.\\d{1,2})?)\\s*(?:元|圆|块钱|块)"),
        Regex(
            "(?:支付成功|付款成功|已支付|已付款|消费|支出|扣款|收入|到账|退款|收款)[^\\d¥￥]{0,8}[¥￥]?(\\d[\\d,]*(?:\\.\\d{1,2})?)"
        ),
    )

    private val AMOUNT_EXCLUDE_PREFIX = Regex(
        "(?:余额|可用|额度|优惠|立减|满|原价|标价|定价|折扣|积分|红包金额|最高|最多|累计|限额)[^\\d]{0,4}$"
    )

    private val INCOME_CUES = listOf(
        "收款到账", "收款成功", "成功收款", "已收款", "收到一笔", "退款", "退货", "返现",
        "转入", "入账", "收入", "到账", "收款",
    )
    private val EXPENSE_CUES = listOf(
        "支付成功", "付款成功", "已支付", "已付款", "消费", "支出", "扣款", "已扣款",
        "扣费", "付款", "转出", "缴费", "还款", "支付",
    )

    private val DIRECTION_NOISE = listOf("收款方", "付款方", "交易对方")
    private val STRONG_INCOME_CUES = listOf(
        "收款到账", "收款成功", "成功收款", "已收款", "收到一笔", "退款", "入账", "收入", "转入",
    )
    private val STRONG_EXPENSE_CUES = listOf("支付成功", "付款成功", "已支付", "已付款", "扣款", "已扣款", "扣费", "支出")
    private val PROMO_CUES = listOf(
        "优惠券", "消费券", "立减金", "抽奖", "活动中奖", "领券", "待领取", "领取", "折扣券", "红包封面",
    )

    private val MERCHANT_PATTERNS = listOf(
        Regex("(?:^|[：:，,\\s])(?:向|在|于)\\s*([$NAME_CHARS]{2,24}?)\\s*(?:付款|支付|消费|购买|下单|转账)"),
        Regex("(?:商户|商家|收款方|交易对方|对方户名|付款给)[:：\\s]*([$NAME_CHARS]{2,24}?)(?=[，,。；;\\s¥￥]|$)"),
        Regex("(?:来自|收到来自)\\s*([$NAME_CHARS]{2,24}?)\\s*(?:的|付款|转账|收款)"),
    )

    private val GENERIC_MERCHANTS = setOf(
        "微信", "微信支付", "支付宝", "云闪付", "银行", "银行卡", "信用卡", "储蓄卡", "账户", "余额", "零钱", "付款方", "收款方",
    )

    fun sourceFor(packageName: String, title: String, text: String): PaymentSource? {
        val pkg = packageName.trim()
        val t = title.trim()
        val body = text.trim()
        return when {
            pkg in WECHAT_PACKAGES -> {
                val isPayChannel = t.contains("微信支付") ||
                    t.contains("微信收款助手") ||
                    t.contains("收款商业版") ||
                    (t.contains("微信") && (body.contains("支付凭证") || body.contains("收款到账") || body.contains("微信支付")))
                if (isPayChannel) PaymentSource.WECHAT else null
            }
            pkg in ALIPAY_PACKAGES -> {
                val isPayChannel = t.contains("支付宝") ||
                    t.contains("支付助手") ||
                    t.contains("交易提醒") ||
                    t.contains("账单") ||
                    t.contains("收款") ||
                    body.contains("支付宝")
                if (isPayChannel) PaymentSource.ALIPAY else null
            }
            pkg in UNIONPAY_PACKAGES -> PaymentSource.UNIONPAY
            pkg in BANK_PACKAGES -> PaymentSource.BANK
            t.contains("银行") || t.contains("信用卡") || t.contains("借记卡") || t.contains("储蓄卡") -> PaymentSource.BANK
            else -> null
        }
    }

    fun parse(
        packageName: String,
        title: String,
        text: String,
        bigText: String?,
        postedAt: Long,
        extraLines: List<String> = emptyList(),
    ): ParsedPayment? {
        val titleTrim = title.trim()
        val textTrim = text.trim()
        val bigTrim = bigText?.trim().orEmpty()
        val linesTrim = extraLines.map { it.trim() }.filter { it.isNotEmpty() }
        val parts = listOf(titleTrim, textTrim, bigTrim).filter { it.isNotEmpty() } + linesTrim
        if (parts.isEmpty()) return null

        val body = (listOf(bigTrim, textTrim, linesTrim.joinToString(" ")).maxByOrNull { it.length } ?: titleTrim).trim()
        val source = sourceFor(packageName, titleTrim, body) ?: return null

        val haystack = parts.joinToString(" ").lowercase()
        val directionText = DIRECTION_NOISE.fold(haystack) { acc, noise -> acc.replace(noise, "") }

        val hasIncome = INCOME_CUES.any { directionText.contains(it) }
        val hasExpense = EXPENSE_CUES.any { directionText.contains(it) }
        if (!hasIncome && !hasExpense) return null

        val hasStrongTransactionCue = STRONG_INCOME_CUES.any { directionText.contains(it) } ||
            STRONG_EXPENSE_CUES.any { directionText.contains(it) }
        if (PROMO_CUES.any { haystack.contains(it) } && !hasStrongTransactionCue) return null

        val type = when {
            directionText.contains("退款") || directionText.contains("退货") -> EntryType.INCOME
            directionText.contains("收款到账") || directionText.contains("收款成功") ||
                directionText.contains("成功收款") || directionText.contains("已收款") ||
                directionText.contains("收到一笔") || directionText.contains("转入") ||
                directionText.contains("入账") -> EntryType.INCOME
            hasIncome && !hasExpense -> EntryType.INCOME
            hasExpense -> EntryType.EXPENSE
            else -> EntryType.INCOME
        }

        val amountCents = extractAmountCents(listOf(bigTrim, textTrim, titleTrim, linesTrim.joinToString(" ")))
            ?: return null
        val merchant = extractMerchant(listOf(bigTrim, textTrim, titleTrim, linesTrim.joinToString(" ")))
        val rawText = parts.joinToString(" | ").take(200)

        return ParsedPayment(
            source = source,
            type = type,
            amountCents = amountCents,
            merchant = merchant,
            occurredAt = postedAt,
            rawText = rawText,
        )
    }

    private fun extractAmountCents(texts: List<String>): Long? {
        for (text in texts) {
            if (text.isBlank()) continue
            for (pattern in AMOUNT_PATTERNS) {
                for (match in pattern.findAll(text)) {
                    val prefix = text.substring(maxOf(0, match.range.first - 8), match.range.first)
                    if (AMOUNT_EXCLUDE_PREFIX.containsMatchIn(prefix)) continue
                    val raw = match.groupValues[1].replace(",", "")
                    val cents = runCatching {
                        BigDecimal(raw).movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact()
                    }.getOrNull() ?: continue
                    if (cents in 1..MAX_AMOUNT_CENTS) return cents
                }
            }
        }
        return null
    }

    private fun extractMerchant(texts: List<String>): String {
        for (text in texts) {
            if (text.isBlank()) continue
            for (pattern in MERCHANT_PATTERNS) {
                val match = pattern.find(text) ?: continue
                val raw = match.groupValues[1].trim().trimEnd('的', '，', ',', '。', '；', ';')
                if (raw.length in 2..24 && raw !in GENERIC_MERCHANTS && !raw.all { it.isDigit() }) {
                    return raw
                }
            }
        }
        return ""
    }
}
