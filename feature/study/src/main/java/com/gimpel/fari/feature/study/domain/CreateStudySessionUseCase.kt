package com.gimpel.fari.feature.study.domain

import com.gimpel.fari.core.domain.model.CardOrder
import com.gimpel.fari.core.domain.model.RepetitionMode
import com.gimpel.fari.core.domain.model.SideOrder
import com.gimpel.fari.core.domain.model.StudyDeck
import kotlin.random.Random

internal class CreateStudySessionUseCase {
    operator fun invoke(deck: StudyDeck, random: Random = Random.Default): StudySession {
        val settings = deck.settings
        val matchingCards = if (settings.includedTags.isEmpty()) {
            deck.cards
        } else {
            deck.cards.filter { card -> card.tags.any(settings.includedTags::contains) }
        }
        val orderedCards = when (settings.cardOrder) {
            CardOrder.SORTED -> matchingCards.sortedBy { it.id }
            CardOrder.SHUFFLED -> matchingCards.sortedBy { it.id }.shuffled(random)
        }
        val sides = sideSequence(settings.sideOrder, settings.repetitionMode)
        val steps = buildList {
            orderedCards.indices.forEach { cardIndex ->
                sides.forEach { side -> add(StudyStep(cardIndex = cardIndex, side = side)) }
            }
        }
        return StudySession(cards = orderedCards, steps = steps)
    }

    private fun sideSequence(sideOrder: SideOrder, repetitionMode: RepetitionMode): List<StudySide> {
        val first = if (sideOrder == SideOrder.FRONT_THEN_BACK) StudySide.FRONT else StudySide.BACK
        val second = if (first == StudySide.FRONT) StudySide.BACK else StudySide.FRONT
        return when (repetitionMode) {
            RepetitionMode.NONE -> listOf(first, second)
            RepetitionMode.FIRST_SIDE_CONSECUTIVE -> listOf(first, first, second)
            RepetitionMode.FIRST_SIDE_AFTER_OTHER -> listOf(first, second, first)
        }
    }
}
