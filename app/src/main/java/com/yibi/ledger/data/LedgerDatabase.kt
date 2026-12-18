package com.yibi.ledger.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.yibi.ledger.domain.DefaultCategories

class LedgerDatabase(context: Context) : SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_CATEGORIES (
                id TEXT PRIMARY KEY NOT NULL,
                name TEXT NOT NULL,
                type TEXT NOT NULL,
                glyph TEXT NOT NULL DEFAULT '',
                color INTEGER NOT NULL,
                keywords TEXT NOT NULL DEFAULT '',
                is_built_in INTEGER NOT NULL DEFAULT 0,
                sort_order INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE $TABLE_TRANSACTIONS (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                type TEXT NOT NULL,
                amount_cents INTEGER NOT NULL,
                category_id TEXT NOT NULL DEFAULT '',
                note TEXT NOT NULL DEFAULT '',
                occurred_at INTEGER NOT NULL,
                created_at INTEGER NOT NULL,
                source TEXT NOT NULL DEFAULT 'manual',
                raw_text TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX idx_transactions_occurred ON $TABLE_TRANSACTIONS(occurred_at DESC)"
        )
        db.execSQL(
            "CREATE INDEX idx_transactions_category ON $TABLE_TRANSACTIONS(category_id)"
        )
        db.execSQL(
            """
            CREATE TABLE $TABLE_LEARNED (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                phrase TEXT NOT NULL,
                type TEXT NOT NULL,
                category_id TEXT NOT NULL,
                hits INTEGER NOT NULL DEFAULT 1,
                updated_at INTEGER NOT NULL,
                UNIQUE(phrase, type)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_learned_type ON $TABLE_LEARNED(type)")
        db.execSQL("CREATE UNIQUE INDEX idx_categories_unique_name ON $TABLE_CATEGORIES(type, lower(name))")
        seedDefaultCategories(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Version 1 is the initial schema. Future migrations go here.
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(false)
    }

    fun seedDefaultCategories(db: SQLiteDatabase) {
        val now = System.currentTimeMillis()
        for (category in DefaultCategories.DEFAULT_CATEGORIES) {
            val values = ContentValues().apply {
                put("id", category.id)
                put("name", category.name)
                put("type", category.type.key)
                put("glyph", category.glyph)
                put("color", category.color)
                put("keywords", category.keywords.joinToString(","))
                put("is_built_in", if (category.isBuiltIn) 1 else 0)
                put("sort_order", category.sortOrder)
                put("created_at", now)
            }
            db.insertWithOnConflict(TABLE_CATEGORIES, null, values, SQLiteDatabase.CONFLICT_IGNORE)
        }
    }

    companion object {
        const val DB_NAME = "yibi_ledger.db"
        const val DB_VERSION = 1
        const val TABLE_CATEGORIES = "categories"
        const val TABLE_TRANSACTIONS = "transactions"
        const val TABLE_LEARNED = "learned_rules"
    }
}