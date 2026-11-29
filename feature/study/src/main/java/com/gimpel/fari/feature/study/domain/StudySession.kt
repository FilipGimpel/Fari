package com.gimpel.fari.feature.study.domain

import com.gimpel.fari.core.domain.model.StudyCard

internal enum class StudySide { FRONT, BACK }

internal data class StudyStep(
    val cardIndex: Int,
    val side: StudySide,
)

internal data class StudySession(
    val cards: List<StudyCard>,
    val steps: List<StudyStep>,
)
