package com.korakey.vendorassistant.ime.prediction

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class LearnedWordEntity(
    val word: String,
    val normalized: String,
    val frequency: Int,
    val lastUsedMs: Long,
    val source: String,
    val preferredCase: String,
    val contextTag: String,
    val rejectedCount: Int
)

data class NgramEntity(
    val contextKey: String,
    val nextWord: String,
    val frequency: Int,
    val lastUsedMs: Long,
    val rejectedCount: Int
)

class KoraLearningDbHelper(context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS learned_words (
                normalized TEXT PRIMARY KEY,
                word TEXT NOT NULL,
                frequency INTEGER NOT NULL DEFAULT 1,
                last_used_ms INTEGER NOT NULL,
                source TEXT NOT NULL DEFAULT 'auto',
                preferred_case TEXT NOT NULL,
                context_tag TEXT NOT NULL DEFAULT 'general',
                rejected_count INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS ngrams (
                context_key TEXT NOT NULL,
                next_word TEXT NOT NULL,
                frequency INTEGER NOT NULL DEFAULT 1,
                last_used_ms INTEGER NOT NULL,
                rejected_count INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (context_key, next_word)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_ngrams_context ON ngrams(context_key)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Future migrations
    }

    fun loadAllWords(): Map<String, LearnedWordEntity> {
        val map = HashMap<String, LearnedWordEntity>()
        val db = readableDatabase
        db.rawQuery("SELECT * FROM learned_words", null).use { c ->
            while (c.moveToNext()) {
                val norm = c.getString(c.getColumnIndexOrThrow("normalized"))
                map[norm] = LearnedWordEntity(
                    word = c.getString(c.getColumnIndexOrThrow("word")),
                    normalized = norm,
                    frequency = c.getInt(c.getColumnIndexOrThrow("frequency")),
                    lastUsedMs = c.getLong(c.getColumnIndexOrThrow("last_used_ms")),
                    source = c.getString(c.getColumnIndexOrThrow("source")),
                    preferredCase = c.getString(c.getColumnIndexOrThrow("preferred_case")),
                    contextTag = c.getString(c.getColumnIndexOrThrow("context_tag")),
                    rejectedCount = c.getInt(c.getColumnIndexOrThrow("rejected_count"))
                )
            }
        }
        return map
    }

    fun loadAllNgrams(): Map<String, MutableList<NgramEntity>> {
        val map = HashMap<String, MutableList<NgramEntity>>()
        val db = readableDatabase
        db.rawQuery("SELECT * FROM ngrams", null).use { c ->
            while (c.moveToNext()) {
                val key = c.getString(c.getColumnIndexOrThrow("context_key"))
                val item = NgramEntity(
                    contextKey = key,
                    nextWord = c.getString(c.getColumnIndexOrThrow("next_word")),
                    frequency = c.getInt(c.getColumnIndexOrThrow("frequency")),
                    lastUsedMs = c.getLong(c.getColumnIndexOrThrow("last_used_ms")),
                    rejectedCount = c.getInt(c.getColumnIndexOrThrow("rejected_count"))
                )
                map.getOrPut(key) { ArrayList() }.add(item)
            }
        }
        return map
    }

    fun upsertWord(entity: LearnedWordEntity) {
        val cv = ContentValues().apply {
            put("normalized", entity.normalized)
            put("word", entity.word)
            put("frequency", entity.frequency)
            put("last_used_ms", entity.lastUsedMs)
            put("source", entity.source)
            put("preferred_case", entity.preferredCase)
            put("context_tag", entity.contextTag)
            put("rejected_count", entity.rejectedCount)
        }
        writableDatabase.insertWithOnConflict("learned_words", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun upsertNgram(entity: NgramEntity) {
        val cv = ContentValues().apply {
            put("context_key", entity.contextKey)
            put("next_word", entity.nextWord)
            put("frequency", entity.frequency)
            put("last_used_ms", entity.lastUsedMs)
            put("rejected_count", entity.rejectedCount)
        }
        writableDatabase.insertWithOnConflict("ngrams", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun clearAll() {
        writableDatabase.delete("learned_words", null, null)
        writableDatabase.delete("ngrams", null, null)
    }

    companion object {
        private const val DB_NAME = "korakey_learning.db"
        private const val DB_VERSION = 1
    }
}
