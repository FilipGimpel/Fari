package com.gimpel.fari.feature.study.domain

import com.gimpel.fari.core.domain.model.StudyCard

enum class StudySide { FRONT, BACK }

data class StudyStep(
    val cardIndex: Int,
    val side: StudySide,
)

data class StudySession(
    val cards: List<StudyCard>,
    val steps: List<StudyStep>,
)
