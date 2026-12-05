package com.gimpel.fari.core.data.local

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log
import com.gimpel.fari.core.domain.model.CardOrder
import com.gimpel.fari.core.domain.model.RepetitionMode
import com.gimpel.fari.core.domain.model.SideOrder
import org.json.JSONArray

/** Keeps the existing Fari SQLite schema behind the local data-source boundary. */
class SqliteDeckLocalDataSource(
    context: Context,
    databaseName: String = "fari-library.db",
) :
    SQLiteOpenHelper(context, databaseName, null, DATABASE_VERSION),
    DeckLocalDataSource {

    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
    }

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
        db.execSQL(
            """CREATE TABLE deck_playback_settings (
                deck_id INTEGER PRIMARY KEY REFERENCES decks(id) ON DELETE CASCADE,
                card_order TEXT NOT NULL DEFAULT '${CARD_ORDER_SORTED}',
                side_order TEXT NOT NULL DEFAULT '${SIDE_ORDER_FRONT_THEN_BACK}',
                auto_play INTEGER NOT NULL DEFAULT 0,
                side_pause_millis INTEGER NOT NULL DEFAULT 1000,
                card_pause_millis INTEGER NOT NULL DEFAULT 2000,
                included_tags_json TEXT NOT NULL DEFAULT '[]',
                repetition_mode TEXT NOT NULL DEFAULT '${REPETITION_MODE_NONE}'
            )""".trimIndent(),
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS deck_playback_settings")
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
        val tagCountsByDeck = mutableMapOf<Long, MutableMap<String, Int>>()
        readableDatabase.rawQuery("SELECT deck_id, tags_json FROM cards", null).use { cursor ->
            while (cursor.moveToNext()) {
                val counts = tagCountsByDeck.getOrPut(cursor.getLong(0)) { mutableMapOf() }
                val tags = JSONArray(cursor.getString(1))
                for (index in 0 until tags.length()) {
                    val tag = tags.optString(index)
                    if (tag.isNotBlank()) counts[tag] = (counts[tag] ?: 0) + 1
                }
            }
        }
        return result.map { summary ->
            summary.copy(
                settings = readSettings(readableDatabase, summary.id),
                tagCounts = tagCountsByDeck[summary.id].orEmpty().toSortedMap(),
            )
        }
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
                settings = readSettings(readableDatabase, deckId),
            )
        }
        val cards = mutableListOf<LocalStudyCard>()
        readableDatabase.query(
            "cards",
            arrayOf("id", "fields_json", "tags_json", "note_type"),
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
                    tags = JSONArray(cursor.getString(2)).let { tags ->
                        List(tags.length()) { index -> tags.optString(index) }
                    },
                    isPlainText = cursor.getType(3) == Cursor.FIELD_TYPE_BLOB &&
                        cursor.getBlob(3).contentEquals(PLAIN_TEXT_NOTE_TYPE),
                )
            }
        }
        return deck.copy(cards = cards)
    }

    /** Replaces same-named decks atomically so retries do not duplicate cards. */
    override fun replaceDecks(decks: List<LocalDeck>) = writeTransaction { db ->
        decks.forEach { deck ->
            val existingId = findDeckId(db, deck.name)
            val deckValues = deck.toContentValues(deck.name)
            val deckId = existingId ?: db.insertOrThrow("decks", null, deckValues)
            if (existingId != null) db.update("decks", deckValues, "id = ?", arrayOf(deckId.toString()))
            db.delete("cards", "deck_id = ?", arrayOf(deckId.toString()))
            insertCards(db, deckId, deck.cards)
        }
    }

    override fun saveNewDeck(deck: LocalDeck): String = writeTransaction { db ->
        var name = deck.name
        var suffix = 2
        while (findDeckId(db, name) != null) {
            name = "${deck.name} ($suffix)"
            suffix++
        }
        val deckId = db.insertOrThrow("decks", null, deck.toContentValues(name))
        insertCards(db, deckId, deck.cards)
        name
    }

    private fun <T> writeTransaction(write: (SQLiteDatabase) -> T): T {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val result = write(db)
            db.setTransactionSuccessful()
            return result
        } finally {
            db.endTransaction()
        }
    }

    private fun LocalDeck.toContentValues(deckName: String) = ContentValues().apply {
        put("name", deckName)
        put("front_language_code", frontLanguageCode)
        put("back_language_code", backLanguageCode)
    }

    private fun insertCards(db: SQLiteDatabase, deckId: Long, cards: List<LocalCard>) {
        cards.forEach { card ->
            db.insertOrThrow(
                "cards",
                null,
                ContentValues().apply {
                    put("deck_id", deckId)
                    put("fields_json", JSONArray(card.fields).toString())
                    put("tags_json", JSONArray(card.tags).toString())
                    // A BLOB marker stays distinct from every imported Anki note-type string.
                    if (card.isPlainText) put("note_type", PLAIN_TEXT_NOTE_TYPE)
                    else put("note_type", card.noteType)
                    put("guid", card.guid)
                },
            )
        }
    }

    override fun updateDeckPlaybackSettings(deckId: Long, settings: LocalDeckPlaybackSettings) {
        val values = ContentValues().apply {
            put("deck_id", deckId)
            put("card_order", settings.cardOrder.toStorageValue())
            put("side_order", settings.sideOrder.toStorageValue())
            put("auto_play", if (settings.autoPlay) 1 else 0)
            put("side_pause_millis", settings.sidePauseMillis)
            put("card_pause_millis", settings.cardPauseMillis)
            put("included_tags_json", JSONArray(settings.includedTags).toString())
            put("repetition_mode", settings.repetitionMode.toStorageValue())
        }
        writableDatabase.insertWithOnConflict(
            "deck_playback_settings",
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    private fun readSettings(db: SQLiteDatabase, deckId: Long): LocalDeckPlaybackSettings =
        db.query(
            "deck_playback_settings",
            arrayOf("card_order", "side_order", "auto_play", "side_pause_millis", "card_pause_millis", "included_tags_json", "repetition_mode"),
            "deck_id = ?",
            arrayOf(deckId.toString()),
            null,
            null,
            null,
        ).use { cursor ->
            if (!cursor.moveToFirst()) return LocalDeckPlaybackSettings()
            val tags = JSONArray(cursor.getString(5))
            LocalDeckPlaybackSettings(
                cardOrder = parseCardOrder(cursor.getString(0)),
                sideOrder = parseSideOrder(cursor.getString(1)),
                autoPlay = cursor.getInt(2) != 0,
                sidePauseMillis = cursor.getLong(3),
                cardPauseMillis = cursor.getLong(4),
                includedTags = List(tags.length()) { index -> tags.optString(index) },
                repetitionMode = parseRepetitionMode(cursor.getString(6)),
            )
        }

    private fun CardOrder.toStorageValue(): String = when (this) {
        CardOrder.SORTED -> CARD_ORDER_SORTED
        CardOrder.SHUFFLED -> CARD_ORDER_SHUFFLED
    }

    private fun SideOrder.toStorageValue(): String = when (this) {
        SideOrder.FRONT_THEN_BACK -> SIDE_ORDER_FRONT_THEN_BACK
        SideOrder.BACK_THEN_FRONT -> SIDE_ORDER_BACK_THEN_FRONT
    }

    private fun RepetitionMode.toStorageValue(): String = when (this) {
        RepetitionMode.NONE -> REPETITION_MODE_NONE
        RepetitionMode.FIRST_FIRST_SECOND -> REPETITION_MODE_FIRST_FIRST_SECOND
        RepetitionMode.FIRST_SECOND_FIRST -> REPETITION_MODE_FIRST_SECOND_SECOND
    }

    private fun parseCardOrder(value: String): CardOrder = when (value) {
        CARD_ORDER_SORTED, "SORTED" -> CardOrder.SORTED
        CARD_ORDER_SHUFFLED, "SHUFFLED" -> CardOrder.SHUFFLED
        else -> CardOrder.SORTED.also { logUnknownSetting("card_order", value, CARD_ORDER_SORTED) }
    }

    private fun parseSideOrder(value: String): SideOrder = when (value) {
        SIDE_ORDER_FRONT_THEN_BACK, "FRONT_THEN_BACK" -> SideOrder.FRONT_THEN_BACK
        SIDE_ORDER_BACK_THEN_FRONT, "BACK_THEN_FRONT" -> SideOrder.BACK_THEN_FRONT
        else -> SideOrder.FRONT_THEN_BACK.also {
            logUnknownSetting("side_order", value, SIDE_ORDER_FRONT_THEN_BACK)
        }
    }

    private fun parseRepetitionMode(value: String): RepetitionMode = when (value) {
        REPETITION_MODE_NONE, "NONE" -> RepetitionMode.NONE
        REPETITION_MODE_FIRST_FIRST_SECOND, "FIRST_FIRST_SECOND", "FIRST_SIDE_CONSECUTIVE" ->
            RepetitionMode.FIRST_FIRST_SECOND
        REPETITION_MODE_FIRST_SECOND_SECOND, "FIRST_SECOND_SECOND", "FIRST_SIDE_AFTER_OTHER" ->
            RepetitionMode.FIRST_SECOND_FIRST
        else -> RepetitionMode.NONE.also {
            logUnknownSetting("repetition_mode", value, REPETITION_MODE_NONE)
        }
    }

    private fun logUnknownSetting(column: String, value: String, fallback: String) {
        Log.w(LOG_TAG, "Unknown $column value '$value'; using '$fallback'.")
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
        const val LOG_TAG = "SqliteDeckLocalDataSource"
        const val CARD_ORDER_SORTED = "sorted"
        const val CARD_ORDER_SHUFFLED = "shuffled"
        const val SIDE_ORDER_FRONT_THEN_BACK = "front_then_back"
        const val SIDE_ORDER_BACK_THEN_FRONT = "back_then_front"
        const val REPETITION_MODE_NONE = "none"
        const val REPETITION_MODE_FIRST_FIRST_SECOND = "first_first_second"
        const val REPETITION_MODE_FIRST_SECOND_SECOND = "first_second_second"
        const val DATABASE_VERSION = 4
        val PLAIN_TEXT_NOTE_TYPE = "fari:plain-text".encodeToByteArray()
    }
}
