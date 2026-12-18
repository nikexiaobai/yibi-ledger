package com.yibi.ledger.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.yibi.ledger.domain.Category
import com.yibi.ledger.domain.DefaultCategories
import com.yibi.ledger.domain.EntryDraft
import com.yibi.ledger.domain.EntrySource
import com.yibi.ledger.domain.EntryType
import com.yibi.ledger.domain.LearnedRule
import com.yibi.ledger.domain.LedgerEntry
import java.util.UUID

sealed interface CategorySaveResult {
    data class Success(val category: Category) : CategorySaveResult
    data class Error(val message: String) : CategorySaveResult
}

/** Previous state of a learned rule (or its absence) before a save, used to make undo exact. */
data class LearnedRuleSnapshot(
    val phrase: String,
    val type: EntryType,
    val categoryId: String?,
    val hits: Int,
    val updatedAt: Long,
)

data class SaveOutcome(
    val ids: List<Long>,
    val ruleSnapshots: List<LearnedRuleSnapshot>,
)

/**
 * Local-only persistence layer backed by SQLite. All money is stored as integer cents.
 * Records are never deleted when their category is removed; they are reassigned to
 * [Category.UNCATEGORIZED_ID] ("未分类") instead.
 */
class LedgerRepository(context: Context) {
    private val helper = LedgerDatabase(context.applicationContext)

    // ---------------------------------------------------------------------------------------------
    // Categories
    // ---------------------------------------------------------------------------------------------

    fun getCategories(): List<Category> {
        val db = helper.readableDatabase
        val result = mutableListOf<Category>()
        db.query(
            LedgerDatabase.TABLE_CATEGORIES,
            CATEGORY_COLUMNS,
            null,
            null,
            null,
            null,
            "CASE type WHEN 'expense' THEN 0 ELSE 1 END, sort_order ASC, created_at ASC",
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(cursor.toCategory())
            }
        }
        return result
    }

    fun addCategory(
        name: String,
        type: EntryType,
        color: Long,
        keywords: List<String>,
    ): CategorySaveResult {
        val cleanName = validateName(name, type, excludeId = null)
            ?: return CategorySaveResult.Error(nameError(name, type))
        val db = helper.writableDatabase
        val now = System.currentTimeMillis()
        val nextOrder = maxSortOrder(db, type) + 1
        val category = Category(
            id = "cat_" + UUID.randomUUID().toString(),
            name = cleanName,
            type = type,
            glyph = "",
            color = color,
            keywords = keywords.map { DefaultCategories.normalizeKeyword(it) }.filter { it.isNotEmpty() }.distinct(),
            isBuiltIn = false,
            sortOrder = nextOrder,
        )
        val values = ContentValues().apply {
            put("id", category.id)
            put("name", category.name)
            put("type", category.type.key)
            put("glyph", category.glyph)
            put("color", category.color)
            put("keywords", category.keywords.joinToString(","))
            put("is_built_in", 0)
            put("sort_order", category.sortOrder)
            put("created_at", now)
        }
        val rowId = db.insert(LedgerDatabase.TABLE_CATEGORIES, null, values)
        return if (rowId == -1L) {
            CategorySaveResult.Error("保存失败，请再试一次")
        } else {
            CategorySaveResult.Success(category)
        }
    }

    fun updateCategory(
        id: String,
        name: String,
        color: Long,
        keywords: List<String>,
    ): CategorySaveResult {
        val db = helper.writableDatabase
        val existing = findCategory(db, id) ?: return CategorySaveResult.Error("分类不存在或已被删除")
        val cleanName = validateName(name, existing.type, excludeId = id)
        if (cleanName == null) {
            return CategorySaveResult.Error(nameError(name, existing.type))
        }
        val updated = existing.copy(
            name = cleanName,
            color = color,
            keywords = keywords.map { DefaultCategories.normalizeKeyword(it) }.filter { it.isNotEmpty() }.distinct(),
        )
        val values = ContentValues().apply {
            put("name", updated.name)
            put("color", updated.color)
            put("keywords", updated.keywords.joinToString(","))
        }
        val rows = db.update(LedgerDatabase.TABLE_CATEGORIES, values, "id = ?", arrayOf(id))
        return if (rows > 0) {
            CategorySaveResult.Success(updated)
        } else {
            CategorySaveResult.Error("保存失败，请再试一次")
        }
    }

    /** Deletes a category and moves its records to "未分类". Returns the number of reassigned records. */
    fun deleteCategory(id: String): Int {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val contentValues = ContentValues().apply {
                put("category_id", Category.UNCATEGORIZED_ID)
            }
            val reassigned = db.update(
                LedgerDatabase.TABLE_TRANSACTIONS,
                contentValues,
                "category_id = ?",
                arrayOf(id),
            )
            db.delete(LedgerDatabase.TABLE_LEARNED, "category_id = ?", arrayOf(id))
            db.delete(LedgerDatabase.TABLE_CATEGORIES, "id = ?", arrayOf(id))
            db.setTransactionSuccessful()
            return reassigned
        } finally {
            db.endTransaction()
        }
    }

    private fun maxSortOrder(db: SQLiteDatabase, type: EntryType): Int {
        db.rawQuery(
            "SELECT COALESCE(MAX(sort_order), -1) FROM ${LedgerDatabase.TABLE_CATEGORIES} WHERE type = ?",
            arrayOf(type.key),
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getInt(0) else -1
        }
    }

    private fun validateName(name: String, type: EntryType, excludeId: String?): String? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.length > 12) return null
        if (trimmed == RESERVED_UNCATEGORIZED_NAME) return null
        val db = helper.readableDatabase
        val args = mutableListOf(type.key, trimmed)
        var sql = "SELECT COUNT(*) FROM ${LedgerDatabase.TABLE_CATEGORIES} WHERE type = ? AND lower(name) = lower(?)"
        if (excludeId != null) {
            sql += " AND id != ?"
            args.add(excludeId)
        }
        db.rawQuery(sql, args.toTypedArray()).use { cursor ->
            if (cursor.moveToFirst() && cursor.getInt(0) > 0) return null
        }
        return trimmed
    }

    private fun nameError(name: String, type: EntryType): String {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return "给分类起个名字吧"
        if (trimmed.length > 12) return "名字最多 12 个字"
        if (trimmed == RESERVED_UNCATEGORIZED_NAME) return "「未分类」是系统保留名称，换一个名字试试"
        return "已有同名分类，换一个名字试试"
    }

    private fun findCategory(db: SQLiteDatabase, id: String): Category? {
        db.query(
            LedgerDatabase.TABLE_CATEGORIES,
            CATEGORY_COLUMNS,
            "id = ?",
            arrayOf(id),
            null,
            null,
            null,
            "1",
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.toCategory() else null
        }
    }

    private fun Cursor.toCategory(): Category = Category(
        id = string(0),
        name = string(1),
        type = EntryType.fromKey(string(2)),
        glyph = string(3),
        color = getLong(4),
        // Existing installations have a copy of the lexicon from their first run.
        // Refresh app-owned words without re-seeding deleted or renamed categories.
        keywords = if (getInt(6) == 1) {
            DefaultCategories.BY_ID[string(0)]?.keywords ?: DefaultCategories.parseKeywords(string(5))
        } else DefaultCategories.parseKeywords(string(5)),
        isBuiltIn = getInt(6) == 1,
        sortOrder = getInt(7),
    )

    // ---------------------------------------------------------------------------------------------
    // Entries
    // ---------------------------------------------------------------------------------------------

    fun getEntries(): List<LedgerEntry> {
        val db = helper.readableDatabase
        val result = mutableListOf<LedgerEntry>()
        db.query(
            LedgerDatabase.TABLE_TRANSACTIONS,
            ENTRY_COLUMNS,
            null,
            null,
            null,
            null,
            "occurred_at DESC, id DESC",
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(cursor.toEntry())
            }
        }
        return result
    }

    fun insertEntry(draft: EntryDraft, fallbackSource: EntrySource? = null): Long {
        val db = helper.writableDatabase
        val now = System.currentTimeMillis()
        val occurred = if (draft.occurredAt > 0L) draft.occurredAt else now
        val createdAt = if (draft.createdAt > 0L) draft.createdAt else now
        val source = fallbackSource ?: draft.source
        val categoryId = normalizeCategoryId(db, draft.categoryId, draft.type)
        val note = draft.note.trim().take(120)
        val values = ContentValues().apply {
            put("type", draft.type.key)
            put("amount_cents", draft.amountCents)
            put("category_id", categoryId)
            put("note", note)
            put("occurred_at", occurred)
            put("created_at", createdAt)
            put("source", source.key)
            put("raw_text", draft.rawText.trim().take(200))
        }
        val id = db.insert(LedgerDatabase.TABLE_TRANSACTIONS, null, values)
        if (id != -1L && draft.userPickedCategory && categoryId.isNotEmpty()) {
            val phrase = learnablePhrase(db, note, draft.type, categoryId)
            if (phrase != null) applyLearn(db, phrase, draft.type, categoryId, now)
        }
        return id
    }

    /**
     * Inserts a batch of drafts atomically. Only drafts whose category was explicitly chosen by the
     * user teach a learned rule, so accepting an automatic guess never pollutes future parses.
     */
    fun saveEntries(drafts: List<EntryDraft>, fallbackSource: EntrySource? = null): SaveOutcome {
        if (drafts.isEmpty()) return SaveOutcome(emptyList(), emptyList())
        val db = helper.writableDatabase
        val ids = mutableListOf<Long>()
        val snapshots = LinkedHashMap<Pair<String, EntryType>, LearnedRuleSnapshot?>()
        db.beginTransaction()
        try {
            val now = System.currentTimeMillis()
            for (draft in drafts) {
                val occurred = if (draft.occurredAt > 0L) draft.occurredAt else now
                val createdAt = if (draft.createdAt > 0L) draft.createdAt else now
                val source = fallbackSource ?: draft.source
                val categoryId = normalizeCategoryId(db, draft.categoryId, draft.type)
                val note = draft.note.trim().take(120)
                val values = ContentValues().apply {
                    put("type", draft.type.key)
                    put("amount_cents", draft.amountCents)
                    put("category_id", categoryId)
                    put("note", note)
                    put("occurred_at", occurred)
                    put("created_at", createdAt)
                    put("source", source.key)
                    put("raw_text", draft.rawText.trim().take(200))
                }
                val id = db.insertOrThrow(LedgerDatabase.TABLE_TRANSACTIONS, null, values)
                if (draft.userPickedCategory && categoryId.isNotEmpty()) {
                    val phrase = learnablePhrase(db, note, draft.type, categoryId)
                    if (phrase != null) {
                        val key = phrase to draft.type
                        if (!snapshots.containsKey(key)) {
                            snapshots[key] = snapshotRule(db, phrase, draft.type)
                        }
                        applyLearn(db, phrase, draft.type, categoryId, now)
                    }
                }
                ids.add(id)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        val snapshotList = snapshots.map { (key, previous) ->
            previous ?: LearnedRuleSnapshot(key.first, key.second, null, 0, 0)
        }
        return SaveOutcome(ids = ids, ruleSnapshots = snapshotList)
    }

    /** Reverts a save atomically: removes its rows and restores any learned rules it touched. */
    fun undoEntries(outcome: SaveOutcome) {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            for (id in outcome.ids) {
                db.delete(LedgerDatabase.TABLE_TRANSACTIONS, "id = ?", arrayOf(id.toString()))
            }
            for (snapshot in outcome.ruleSnapshots) {
                db.delete(
                    LedgerDatabase.TABLE_LEARNED,
                    "phrase = ? AND type = ?",
                    arrayOf(snapshot.phrase, snapshot.type.key),
                )
                if (snapshot.categoryId != null) {
                    val values = ContentValues().apply {
                        put("phrase", snapshot.phrase)
                        put("type", snapshot.type.key)
                        put("category_id", snapshot.categoryId)
                        put("hits", snapshot.hits)
                        put("updated_at", snapshot.updatedAt)
                    }
                    db.insert(LedgerDatabase.TABLE_LEARNED, null, values)
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun updateEntry(draft: EntryDraft): Boolean {
        val id = draft.id ?: return false
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val existing = getEntryById(db, id) ?: return false
            val categoryId = normalizeCategoryId(db, draft.categoryId, draft.type)
            val note = draft.note.trim().take(120)
            val contentChanged = existing.note != note ||
                existing.amountCents != draft.amountCents ||
                existing.type != draft.type ||
                existing.categoryId != categoryId
            val categoryChanged = existing.categoryId != categoryId
            // The original transcript only remains a truthful search key while the content it
            // described (item/amount/type/category) is unchanged.
            val rawText = if (contentChanged) "" else existing.rawText
            val values = ContentValues().apply {
                put("type", draft.type.key)
                put("amount_cents", draft.amountCents)
                put("category_id", categoryId)
                put("note", note)
                put("occurred_at", draft.occurredAt)
                put("raw_text", rawText)
            }
            val rows = db.update(LedgerDatabase.TABLE_TRANSACTIONS, values, "id = ?", arrayOf(id.toString()))
            if (rows > 0 && categoryChanged && draft.userPickedCategory && categoryId.isNotEmpty()) {
                val phrase = learnablePhrase(db, note, draft.type, categoryId)
                if (phrase != null) {
                    applyLearn(db, phrase, draft.type, categoryId, System.currentTimeMillis())
                }
            }
            db.setTransactionSuccessful()
            return rows > 0
        } finally {
            db.endTransaction()
        }
    }

    private fun getEntryById(db: SQLiteDatabase, id: Long): LedgerEntry? {
        db.query(
            LedgerDatabase.TABLE_TRANSACTIONS,
            ENTRY_COLUMNS,
            "id = ?",
            arrayOf(id.toString()),
            null,
            null,
            null,
            "1",
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.toEntry() else null
        }
    }

    fun deleteEntry(id: Long): Boolean {
        val db = helper.writableDatabase
        return db.delete(LedgerDatabase.TABLE_TRANSACTIONS, "id = ?", arrayOf(id.toString())) > 0
    }

    /** Restores a previously deleted entry (used by undo), preserving its original id. */
    fun restoreEntry(entry: LedgerEntry): Long {
        val db = helper.writableDatabase
        val categoryId = normalizeCategoryId(db, entry.categoryId, entry.type)
        val values = ContentValues().apply {
            put("id", entry.id)
            put("type", entry.type.key)
            put("amount_cents", entry.amountCents)
            put("category_id", categoryId)
            put("note", entry.note)
            put("occurred_at", entry.occurredAt)
            put("created_at", entry.createdAt)
            put("source", entry.source.key)
            put("raw_text", entry.rawText.take(200))
        }
        return db.insertWithOnConflict(
            LedgerDatabase.TABLE_TRANSACTIONS,
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    private fun normalizeCategoryId(db: SQLiteDatabase, categoryId: String, type: EntryType): String {
        if (categoryId.isEmpty()) return Category.UNCATEGORIZED_ID
        val category = findCategory(db, categoryId) ?: return Category.UNCATEGORIZED_ID
        return if (category.type == type) category.id else Category.UNCATEGORIZED_ID
    }

    private fun Cursor.string(index: Int): String = getString(index) ?: ""

    private fun Cursor.toEntry(): LedgerEntry = LedgerEntry(
        id = getLong(0),
        type = EntryType.fromKey(getString(1)),
        amountCents = getLong(2),
        categoryId = getString(3),
        note = getString(4),
        occurredAt = getLong(5),
        createdAt = getLong(6),
        source = EntrySource.fromKey(getString(7)),
        rawText = string(8),
    )

    // ---------------------------------------------------------------------------------------------
    // Learned rules
    // ---------------------------------------------------------------------------------------------

    fun getLearnedRules(): List<LearnedRule> {
        val db = helper.readableDatabase
        val result = mutableListOf<LearnedRule>()
        db.query(
            LedgerDatabase.TABLE_LEARNED,
            arrayOf("phrase", "type", "category_id", "hits", "updated_at"),
            null,
            null,
            null,
            null,
            "hits DESC, updated_at DESC",
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(
                    LearnedRule(
                        phrase = cursor.getString(0),
                        type = EntryType.fromKey(cursor.getString(1)),
                        categoryId = cursor.getString(2),
                        hits = cursor.getInt(3),
                        updatedAt = cursor.getLong(4),
                    )
                )
            }
        }
        return result
    }

    private fun learnablePhrase(
        db: SQLiteDatabase,
        note: String,
        type: EntryType,
        categoryId: String,
    ): String? {
        val phrase = normalizeLearnPhrase(note) ?: return null
        if (phrase.length !in 2..16) return null
        if (phrase in STOP_LEARN_PHRASES) return null
        // Only learn when the category still exists and belongs to the same direction.
        val category = findCategory(db, categoryId) ?: return null
        if (category.type != type) return null
        return phrase
    }

    private fun snapshotRule(db: SQLiteDatabase, phrase: String, type: EntryType): LearnedRuleSnapshot? {
        db.query(
            LedgerDatabase.TABLE_LEARNED,
            arrayOf("category_id", "hits", "updated_at"),
            "phrase = ? AND type = ?",
            arrayOf(phrase, type.key),
            null,
            null,
            null,
            "1",
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                return LearnedRuleSnapshot(
                    phrase = phrase,
                    type = type,
                    categoryId = cursor.getString(0),
                    hits = cursor.getInt(1),
                    updatedAt = cursor.getLong(2),
                )
            }
        }
        return null
    }

    private fun applyLearn(
        db: SQLiteDatabase,
        phrase: String,
        type: EntryType,
        categoryId: String,
        now: Long,
    ) {
        val existing = db.query(
            LedgerDatabase.TABLE_LEARNED,
            arrayOf("id", "category_id", "hits"),
            "phrase = ? AND type = ?",
            arrayOf(phrase, type.key),
            null,
            null,
            null,
            "1",
        ).use { cursor ->
            if (cursor.moveToFirst()) Triple(cursor.getLong(0), cursor.getString(1), cursor.getInt(2)) else null
        }
        if (existing != null) {
            val (id, oldCategory, hits) = existing
            val values = ContentValues().apply {
                put("category_id", categoryId)
                put("hits", if (oldCategory == categoryId) hits + 1 else 1)
                put("updated_at", now)
            }
            db.update(LedgerDatabase.TABLE_LEARNED, values, "id = ?", arrayOf(id.toString()))
        } else {
            val values = ContentValues().apply {
                put("phrase", phrase)
                put("type", type.key)
                put("category_id", categoryId)
                put("hits", 1)
                put("updated_at", now)
            }
            db.insert(LedgerDatabase.TABLE_LEARNED, null, values)
        }
    }

    fun getLearnedRuleCount(): Int {
        val db = helper.readableDatabase
        db.rawQuery("SELECT COUNT(*) FROM ${LedgerDatabase.TABLE_LEARNED}", null).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }

    private fun normalizeLearnPhrase(note: String): String? {
        val normalized = note.trim().lowercase()
        if (normalized.isEmpty()) return null
        return normalized
    }

    fun clearLearnedRules(): Int {
        val db = helper.writableDatabase
        return db.delete(LedgerDatabase.TABLE_LEARNED, null, null)
    }

    /** Deletes all entries/categories/rules and restores the 15 default categories. */
    fun resetAllData() {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            db.delete(LedgerDatabase.TABLE_TRANSACTIONS, null, null)
            db.delete(LedgerDatabase.TABLE_LEARNED, null, null)
            db.delete(LedgerDatabase.TABLE_CATEGORIES, null, null)
            helper.seedDefaultCategories(db)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun close() {
        helper.close()
    }

    companion object {
        private val CATEGORY_COLUMNS = arrayOf(
            "id", "name", "type", "glyph", "color", "keywords", "is_built_in", "sort_order",
        )
        private val ENTRY_COLUMNS = arrayOf(
            "id", "type", "amount_cents", "category_id", "note", "occurred_at", "created_at", "source", "raw_text",
        )
        private const val RESERVED_UNCATEGORIZED_NAME = "未分类"

        private val STOP_LEARN_PHRASES = setOf(
            "未备注", "一笔支出", "一笔收入", "支出", "收入", "消费", "记账", "其他", "其它",
        )
    }
}
