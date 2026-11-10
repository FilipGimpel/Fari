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
                name TEXT NOT NULL UNIQUE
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

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    override fun getDeckSummaries(): List<LocalDeckSummary> {
        val result = mutableListOf<LocalDeckSummary>()
        readableDatabase.rawQuery(
            """SELECT decks.name, COUNT(cards.id)
               FROM decks LEFT JOIN cards ON cards.deck_id = decks.id
               GROUP BY decks.id ORDER BY decks.name COLLATE NOCASE""".trimIndent(),
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result += LocalDeckSummary(cursor.getString(0), cursor.getInt(1))
            }
        }
        return result
    }

    /** Replaces same-named decks atomically so retries do not duplicate cards. */
    override fun replaceDecks(decks: List<LocalDeck>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            decks.forEach { deck ->
                val deckId = findDeckId(db, deck.name) ?: db.insertOrThrow(
                    "decks",
                    null,
                    ContentValues().apply { put("name", deck.name) },
                )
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
        const val DATABASE_VERSION = 1
    }
}
