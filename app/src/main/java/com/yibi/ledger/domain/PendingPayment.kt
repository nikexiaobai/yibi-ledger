package com.yibi.ledger.domain

/** Payment notification channel that produced a pending draft. */
enum class PaymentSource(val key: String, val label: String) {
    WECHAT("wechat", "微信支付"),
    ALIPAY("alipay", "支付宝"),
    UNIONPAY("unionpay", "云闪付"),
    BANK("bank", "银行通知");

    companion object {
        fun fromKey(key: String?): PaymentSource = entries.firstOrNull { it.key == key } ?: BANK
    }
}

/** A payment parsed from a system notification, waiting for the user to confirm in the app. */
data class PendingPayment(
    val id: String,
    val source: PaymentSource,
    val type: EntryType,
    val amountCents: Long,
    val merchant: String,
    val occurredAt: Long,
    val rawText: String,
    val packageName: String,
    val createdAt: Long,
) {
    val sourceLabel: String get() = source.label
    val note: String get() = merchant.ifBlank { source.label }
}
