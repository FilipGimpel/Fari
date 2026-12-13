package com.gimpel.fari.core.domain.model

sealed interface TtsModelStatus {
    data object Missing : TtsModelStatus
    data object Ready : TtsModelStatus
    data object NoInternetConnection : TtsModelStatus
    data object WaitingForMobileData : TtsModelStatus
    data class Downloading(val progress: Float?) : TtsModelStatus
    data class Preparing(val progress: Float?) : TtsModelStatus
    data class Failed(val message: String) : TtsModelStatus
}
