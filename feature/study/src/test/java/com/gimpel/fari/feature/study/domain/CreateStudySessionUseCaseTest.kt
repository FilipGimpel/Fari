package com.gimpel.fari.feature.study.domain

import com.gimpel.fari.core.domain.model.CardOrder
import com.gimpel.fari.core.domain.model.DeckPlaybackSettings
import com.gimpel.fari.core.domain.model.RepetitionMode
import com.gimpel.fari.core.domain.model.SideOrder
import com.gimpel.fari.core.domain.model.StudyCard
import com.gimpel.fari.core.domain.model.StudyDeck
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Test

class CreateStudySessionUseCaseTest {
    private val createSession = CreateStudySessionUseCase()

    @Test
    fun `empty tag filter keeps all cards`() {
        val session = createSession(deck(cards()), random = Random(1))

        assertEquals(listOf(1L, 2L, 3L), session.cards.map(StudyCard::id))
    }

    @Test
    fun `selected tags use or matching`() {
        val settings = DeckPlaybackSettings(includedTags = setOf("greetings", "travel"))
        val session = createSession(deck(cards(), settings), random = Random(1))

        assertEquals(listOf(1L, 2L, 3L), session.cards.map(StudyCard::id))

        val greetingsOnly = createSession(deck(cards(), settings.copy(includedTags = setOf("greetings"))), random = Random(1))
        assertEquals(listOf(1L, 3L), greetingsOnly.cards.map(StudyCard::id))
    }

    @Test
    fun `shuffle contains each selected card once`() {
        val settings = DeckPlaybackSettings(cardOrder = CardOrder.SHUFFLED, includedTags = setOf("greetings"))
        val session = createSession(deck(cards(), settings), random = Random(23))

        assertEquals(setOf(1L, 3L), session.cards.map(StudyCard::id).toSet())
        assertEquals(2, session.cards.map(StudyCard::id).distinct().size)
        assertEquals(session.cards.indices.flatMap { listOf(it, it) }.toSet(), session.steps.map { it.cardIndex }.toSet())
    }

    @Test
    fun `direction and repetition build expected steps`() {
        val card = cards().first()
        fun sequence(sideOrder: SideOrder, repetition: RepetitionMode): List<StudySide> =
            createSession(
                deck(listOf(card), DeckPlaybackSettings(sideOrder = sideOrder, repetitionMode = repetition)),
            ).steps.map(StudyStep::side)

        assertEquals(listOf(StudySide.FRONT, StudySide.BACK), sequence(SideOrder.FRONT_THEN_BACK, RepetitionMode.NONE))
        assertEquals(
            listOf(StudySide.FRONT, StudySide.FRONT, StudySide.BACK),
            sequence(SideOrder.FRONT_THEN_BACK, RepetitionMode.FIRST_SIDE_CONSECUTIVE),
        )
        assertEquals(
            listOf(StudySide.FRONT, StudySide.BACK, StudySide.FRONT),
            sequence(SideOrder.FRONT_THEN_BACK, RepetitionMode.FIRST_SIDE_AFTER_OTHER),
        )
        assertEquals(
            listOf(StudySide.BACK, StudySide.BACK, StudySide.FRONT),
            sequence(SideOrder.BACK_THEN_FRONT, RepetitionMode.FIRST_SIDE_CONSECUTIVE),
        )
        assertEquals(
            listOf(StudySide.BACK, StudySide.FRONT, StudySide.BACK),
            sequence(SideOrder.BACK_THEN_FRONT, RepetitionMode.FIRST_SIDE_AFTER_OTHER),
        )
    }

    private fun deck(cards: List<StudyCard>, settings: DeckPlaybackSettings = DeckPlaybackSettings()) =
        StudyDeck(1L, "Italian", "it", "en", cards, settings)

    private fun cards() = listOf(
        StudyCard(1L, "ciao", "hello", setOf("greetings")),
        StudyCard(2L, "treno", "train", setOf("travel")),
        StudyCard(3L, "grazie", "thank you", setOf("greetings", "travel")),
    )
}
