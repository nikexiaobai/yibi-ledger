package com.yibi.ledger.notify

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.yibi.ledger.data.PendingPaymentStore
import com.yibi.ledger.domain.PaymentNotificationParser
import com.yibi.ledger.domain.PendingPayment

/**
 * Reads notifications from supported payment / bank apps and turns recognized transactions into
 * pending drafts. Everything stays on-device; nothing is uploaded and no network permission is used.
 */
class PaymentNotificationListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn?.notification ?: return
        if (sbn.packageName == packageName) return
        if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val extraLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.mapNotNull { it?.toString() }
            .orEmpty()

        val parsed = PaymentNotificationParser.parse(
            packageName = sbn.packageName,
            title = title,
            text = text,
            bigText = bigText,
            postedAt = sbn.postTime,
            extraLines = extraLines,
        ) ?: return

        val now = System.currentTimeMillis()
        PendingPaymentStore.add(
            this,
            PendingPayment(
                id = PendingPaymentStore.newId(),
                source = parsed.source,
                type = parsed.type,
                amountCents = parsed.amountCents,
                merchant = parsed.merchant,
                occurredAt = parsed.occurredAt.takeIf { it > 0L } ?: now,
                rawText = parsed.rawText,
                packageName = sbn.packageName,
                createdAt = now,
            ),
        )
    }
}
