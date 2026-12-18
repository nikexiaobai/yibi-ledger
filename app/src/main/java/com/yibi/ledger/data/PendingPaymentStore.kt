package com.yibi.ledger.data

import android.content.Context
import android.content.SharedPreferences
import com.yibi.ledger.domain.EntryType
import com.yibi.ledger.domain.PaymentSource
import com.yibi.ledger.domain.PendingPayment
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.math.abs

/**
 * In-process queue of payment notifications waiting for confirmation, persisted as JSON so a
 * notification received while the app is in the background is not lost when the process dies.
 */
object PendingPaymentStore {
    private const val PREFS_NAME = "yibi_pending_payments"
    private const val KEY_PAYMENTS = "pending_payments"
    private const val MAX_PENDING = 50
    private const val SAME_TEXT_DEDUPE_MS = 5 * 60_000L
    private const val SAME_AMOUNT_DEDUPE_MS = 15_000L

    private lateinit var prefs: SharedPreferences
    private var initialized = false

    private val _payments = MutableStateFlow<List<PendingPayment>>(emptyList())
    val payments: StateFlow<List<PendingPayment>> = _payments.asStateFlow()

    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _payments.value = loadLocked()
        initialized = true
    }

    /** Adds a payment unless an equivalent notification was already queued. */
    @Synchronized
    fun add(context: Context, payment: PendingPayment): Boolean {
        init(context)
        val current = _payments.value
        if (current.any { isDuplicate(it, payment) }) return false
        val updated = (current + payment).sortedBy { it.occurredAt }.takeLast(MAX_PENDING)
        _payments.value = updated
        saveLocked(updated)
        return true
    }

    @Synchronized
    fun remove(context: Context, ids: Set<String>) {
        init(context)
        if (ids.isEmpty()) return
        val updated = _payments.value.filterNot { it.id in ids }
        if (updated.size == _payments.value.size) return
        _payments.value = updated
        saveLocked(updated)
    }

    @Synchronized
    fun restore(context: Context, items: List<PendingPayment>) {
        init(context)
        if (items.isEmpty()) return
        val updated = (_payments.value + items)
            .distinctBy { it.id }
            .sortedBy { it.occurredAt }
            .takeLast(MAX_PENDING)
        _payments.value = updated
        saveLocked(updated)
    }

    @Synchronized
    fun clear(context: Context) {
        init(context)
        _payments.value = emptyList()
        prefs.edit().remove(KEY_PAYMENTS).commit()
    }

    private fun isDuplicate(existing: PendingPayment, incoming: PendingPayment): Boolean {
        if (existing.packageName != incoming.packageName ||
            existing.amountCents != incoming.amountCents ||
            existing.type != incoming.type
        ) return false
        val delta = abs(existing.occurredAt - incoming.occurredAt)
        return (existing.rawText == incoming.rawText && delta <= SAME_TEXT_DEDUPE_MS) ||
            delta <= SAME_AMOUNT_DEDUPE_MS
    }

    private fun saveLocked(list: List<PendingPayment>) {
        val array = JSONArray()
        for (payment in list) {
            array.put(
                JSONObject().apply {
                    put("id", payment.id)
                    put("source", payment.source.key)
                    put("type", payment.type.key)
                    put("amountCents", payment.amountCents)
                    put("merchant", payment.merchant)
                    put("occurredAt", payment.occurredAt)
                    put("rawText", payment.rawText)
                    put("packageName", payment.packageName)
                    put("createdAt", payment.createdAt)
                }
            )
        }
        prefs.edit().putString(KEY_PAYMENTS, array.toString()).commit()
    }

    private fun loadLocked(): List<PendingPayment> {
        val raw = prefs.getString(KEY_PAYMENTS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    runCatching {
                        val obj = array.getJSONObject(i)
                        add(
                            PendingPayment(
                                id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                                source = PaymentSource.fromKey(obj.optString("source")),
                                type = EntryType.fromKey(obj.optString("type")),
                                amountCents = obj.optLong("amountCents"),
                                merchant = obj.optString("merchant"),
                                occurredAt = obj.optLong("occurredAt"),
                                rawText = obj.optString("rawText"),
                                packageName = obj.optString("packageName"),
                                createdAt = obj.optLong("createdAt"),
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun newId(): String = UUID.randomUUID().toString()
}
