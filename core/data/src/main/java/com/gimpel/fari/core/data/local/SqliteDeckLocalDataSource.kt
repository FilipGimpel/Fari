package com.gimpel.fari.core.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray

/** Keeps the existing Fari SQLite schema behind the local data-source boundary. */
class SqliteDeckLocalDataSource(
    context: Context,
    databaseName: String = "fari-library.db",
) :
    SQLiteOpenHelper(context, databaseName, null, DATABASE_VERSION),
    DeckLocalDataSource {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE decks (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL UNIQUE,
                front_language_code TEXT,
                back_language_code TEXT
            )""".trimIndent(),
        )
        db.execSQL(
            """CREATE TABLE cards (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                deck_id INTEGER NOT NULL REFERENCES decks(id) ON DELETE CASCADE,
                fields_json TEXT NOT NULL,
                tags_json TEXT NOT NULL,
                note_type TEXT,
                guid TEXT
            )""".trimIndent(),
        )
        db.execSQL("CREATE INDEX cards_deck_id_index ON cards(deck_id)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS cards")
        db.execSQL("DROP TABLE IF EXISTS decks")
        onCreate(db)
    }

    override fun getDeckSummaries(): List<LocalDeckSummary> {
        val result = mutableListOf<LocalDeckSummary>()
        readableDatabase.rawQuery(
            """SELECT decks.name, COUNT(cards.id), decks.id,
                      decks.front_language_code, decks.back_language_code
               FROM decks LEFT JOIN cards ON cards.deck_id = decks.id
               GROUP BY decks.id ORDER BY decks.name COLLATE NOCASE""".trimIndent(),
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result += LocalDeckSummary(
                    name = cursor.getString(0),
                    cardCount = cursor.getInt(1),
                    id = cursor.getLong(2),
                    frontLanguageCode = cursor.getString(3),
                    backLanguageCode = cursor.getString(4),
                )
            }
        }
        return result
    }

    override fun getStudyDeck(deckId: Long): LocalStudyDeck? {
        val deck = readableDatabase.query(
            "decks",
            arrayOf("id", "name", "front_language_code", "back_language_code"),
            "id = ?",
            arrayOf(deckId.toString()),
            null,
            null,
            null,
        ).use { cursor ->
            if (!cursor.moveToFirst()) return null
            LocalStudyDeck(
                id = cursor.getLong(0),
                name = cursor.getString(1),
                frontLanguageCode = cursor.getString(2),
                backLanguageCode = cursor.getString(3),
                cards = emptyList(),
            )
        }
        val cards = mutableListOf<LocalStudyCard>()
        readableDatabase.query(
            "cards",
            arrayOf("id", "fields_json"),
            "deck_id = ?",
            arrayOf(deckId.toString()),
            null,
            null,
            "id ASC",
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val fields = JSONArray(cursor.getString(1))
                cards += LocalStudyCard(
                    id = cursor.getLong(0),
                    fields = List(fields.length()) { index -> fields.optString(index) },
                )
            }
        }
        return deck.copy(cards = cards)
    }

    /** Replaces same-named decks atomically so retries do not duplicate cards. */
    override fun replaceDecks(decks: List<LocalDeck>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            decks.forEach { deck ->
                val existingId = findDeckId(db, deck.name)
                val deckValues = ContentValues().apply {
                    put("name", deck.name)
                    put("front_language_code", deck.frontLanguageCode)
                    put("back_language_code", deck.backLanguageCode)
                }
                val deckId = existingId ?: db.insertOrThrow("decks", null, deckValues)
                if (existingId != null) db.update("decks", deckValues, "id = ?", arrayOf(deckId.toString()))
                db.delete("cards", "deck_id = ?", arrayOf(deckId.toString()))
                deck.cards.forEach { card ->
                    db.insertOrThrow(
                        "cards",
                        null,
                        ContentValues().apply {
                            put("deck_id", deckId)
                            put("fields_json", JSONArray(card.fields).toString())
                            put("tags_json", JSONArray(card.tags).toString())
                            put("note_type", card.noteType)
                            put("guid", card.guid)
                        },
                    )
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun findDeckId(db: SQLiteDatabase, name: String): Long? = db.query(
        "decks",
        arrayOf("id"),
        "name = ?",
        arrayOf(name),
        null,
        null,
        null,
    ).use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else null }

    private companion object {
        const val DATABASE_VERSION = 3
    }
}
