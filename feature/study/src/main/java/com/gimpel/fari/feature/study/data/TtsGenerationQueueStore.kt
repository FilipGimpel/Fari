package com.gimpel.fari.feature.study.data

import android.content.SharedPreferences

internal data class TtsGenerationQueueLedger(
    val deckIds: List<Long> = emptyList(),
    val pausedDeckId: Long? = null,
)

internal interface TtsGenerationQueueStore {
    fun read(): TtsGenerationQueueLedger

    fun write(ledger: TtsGenerationQueueLedger)
}

internal class SharedPreferencesTtsGenerationQueueStore(
    private val preferences: SharedPreferences,
) : TtsGenerationQueueStore {
    override fun read(): TtsGenerationQueueLedger {
        val deckIds = preferences.getString(KEY_DECK_IDS, null)
            .orEmpty()
            .split(',')
            .mapNotNull { it.toLongOrNull() }
            .distinct()
        val pausedDeckId = if (preferences.contains(KEY_PAUSED_DECK_ID)) {
            preferences.getLong(KEY_PAUSED_DECK_ID, NO_PAUSED_DECK)
                .takeUnless { it == NO_PAUSED_DECK }
        } else {
            null
        }
        return TtsGenerationQueueLedger(deckIds, pausedDeckId)
    }

    override fun write(ledger: TtsGenerationQueueLedger) {
        val editor = preferences.edit()
            .putString(KEY_DECK_IDS, ledger.deckIds.distinct().joinToString(","))
        if (ledger.pausedDeckId == null) {
            editor.remove(KEY_PAUSED_DECK_ID)
        } else {
            editor.putLong(KEY_PAUSED_DECK_ID, ledger.pausedDeckId)
        }
        check(editor.commit()) { "Could not persist the speech generation queue." }
    }

    private companion object {
        const val KEY_DECK_IDS = "deck_ids"
        const val KEY_PAUSED_DECK_ID = "paused_deck_id"
        const val NO_PAUSED_DECK = Long.MIN_VALUE
    }
}
