package com.gimpel.fari.feature.deckimport.data

import android.content.ContentResolver
import android.net.Uri
import com.gimpel.fari.core.domain.model.ImportFileLocation
import com.gimpel.fari.feature.deckimport.domain.AnkiExportSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

class AndroidAnkiExportSource(
    private val contentResolver: ContentResolver,
    private val ioDispatcher: CoroutineDispatcher,
) : AnkiExportSource {
    override suspend fun read(location: ImportFileLocation): String = withContext(ioDispatcher) {
        contentResolver.openInputStream(Uri.parse(location.value))
            ?.bufferedReader(Charsets.UTF_8)
            ?.use { it.readText() }
            ?: error("Unable to open the selected file.")
    }
}
