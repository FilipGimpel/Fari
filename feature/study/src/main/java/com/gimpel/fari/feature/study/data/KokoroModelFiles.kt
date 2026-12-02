package com.gimpel.fari.feature.study.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

internal object KokoroModelFiles {
    const val MODEL_VERSION = "kokoro-multi-lang-v1_0-f7b96bb6"

    private const val MODEL_DIRECTORY = "kokoro-multi-lang-v1_0"
    private const val MANIFEST_FILE = ".snapshot-manifest.json"
    private const val MODEL_REVISION = "f7b96bb6bef5c5da4d3aa4f4e0498fbbf62dc78b"
    private const val MODEL_BASE_URL = "https://huggingface.co/csukuangfj/kokoro-multi-lang-v1_0"
    private const val TREE_URL = "$MODEL_BASE_URL/tree/$MODEL_REVISION?recursive=true&expand=false"
    private const val FILES_URL = "$MODEL_BASE_URL/resolve/$MODEL_REVISION/"

    private const val MAX_FILE_COUNT = 500
    private const val MAX_FILE_BYTES = 350_000_000L
    private const val MAX_SNAPSHOT_BYTES = 450_000_000L
    private const val PROGRESS_STEP_BYTES = 1_000_000L

    private val requiredMinimumBytes = mapOf(
        "model.onnx" to 300_000_000L,
        "voices.bin" to 28_000_000L,
        "tokens.txt" to 500L,
        "lexicon-us-en.txt" to 5_000_000L,
        "lexicon-gb-en.txt" to 5_000_000L,
        "lexicon-zh.txt" to 2_000_000L,
        "phone-zh.fst" to 50_000L,
        "date-zh.fst" to 50_000L,
        "number-zh.fst" to 50_000L,
        "LICENSE" to 10_000L,
        "espeak-ng-data/phontab" to 1_000L,
        "espeak-ng-data/phondata" to 1_000_000L,
        "espeak-ng-data/phonindex" to 1_000L,
        "espeak-ng-data/intonations" to 1_000L,
        "dict/hmm_model.utf8" to 100_000L,
        "dict/idf.utf8" to 5_000_000L,
        "dict/jieba.dict.utf8" to 4_000_000L,
        "dict/stop_words.utf8" to 5_000L,
        "dict/user.dict.utf8" to 500_000L,
    )

    private val requiredSnapshotPaths = requiredMinimumBytes.keys + listOf(
        "dict/README.md",
        "dict/generate_user_dict.py",
    )

    fun installedDirectory(context: Context): File? =
        File(root(context), MODEL_DIRECTORY).takeIf { isInstalled(context) }

    fun isInstalled(context: Context): Boolean {
        val directory = File(root(context), MODEL_DIRECTORY)
        val installedVersion = File(directory, ".installed-version")
        return installedVersion.isFile && installedVersion.readText() == MODEL_VERSION &&
            runCatching { validateRequiredAssets(directory) }.isSuccess
    }

    fun stagingDirectory(context: Context): File = File(root(context), "$MODEL_DIRECTORY.staging")

    suspend fun downloadSnapshot(
        context: Context,
        onProgress: suspend (doneBytes: Long, totalBytes: Long) -> Unit,
    ) {
        val root = root(context)
        check(root.mkdirs() || root.isDirectory) { "Could not create the voice model directory." }

        val staging = stagingDirectory(context)
        staging.deleteRecursively()
        check(staging.mkdirs() || staging.isDirectory) { "Could not prepare the voice model directory." }

        val files = snapshotFiles()
        val totalBytes = validateManifest(files)
        writeSnapshotManifest(staging, files)
        onProgress(0L, totalBytes)

        var completedBytes = 0L
        for (file in files) {
            currentCoroutineContext().ensureActive()
            val destination = safeFile(staging, file.path)
            val parent = destination.parentFile
            check(parent != null && (parent.isDirectory || parent.mkdirs())) {
                "Could not create a directory for ${file.path}."
            }
            downloadFile(file, destination, completedBytes, totalBytes, onProgress)
            completedBytes += file.size
        }
        onProgress(totalBytes, totalBytes)
    }

    suspend fun prepareAndInstall(
        context: Context,
        onProgress: suspend (doneBytes: Long, totalBytes: Long) -> Unit,
    ) {
        val staging = stagingDirectory(context)
        check(staging.isDirectory) { "The downloaded Kokoro model files are missing." }

        val files = readSnapshotManifest(staging)
        val totalBytes = validateManifest(files)
        onProgress(0L, totalBytes)
        var checkedBytes = 0L
        var lastReportedBytes = 0L
        for (file in files) {
            currentCoroutineContext().ensureActive()
            val asset = safeFile(staging, file.path)
            check(asset.isFile && asset.length() == file.size) {
                "The Kokoro snapshot is missing or has an incomplete ${file.path}."
            }
            checkedBytes += file.size
            if (checkedBytes - lastReportedBytes >= PROGRESS_STEP_BYTES) {
                onProgress(checkedBytes, totalBytes)
                lastReportedBytes = checkedBytes
            }
        }
        validateRequiredAssets(staging)
        onProgress(totalBytes, totalBytes)

        check(File(staging, MANIFEST_FILE).delete()) { "The Kokoro snapshot manifest could not be removed." }
        File(staging, ".installed-version").writeText(MODEL_VERSION)
        val installed = File(root(context), MODEL_DIRECTORY)
        val previous = File(root(context), "$MODEL_DIRECTORY.old")
        previous.deleteRecursively()
        if (installed.exists()) {
            check(installed.renameTo(previous)) { "The previous voice model could not be replaced." }
        }
        if (!staging.renameTo(installed)) {
            if (previous.exists()) previous.renameTo(installed)
            error("The verified Kokoro model could not be installed.")
        }
        check(isInstalled(context)) { "The installed Kokoro model did not pass validation." }
        previous.deleteRecursively()
    }

    private suspend fun snapshotFiles(): List<SnapshotFile> {
        val connection = openConnection(TREE_URL)
        try {
            connection.connect()
            check(connection.responseCode in 200..299) {
                "Could not read the Kokoro model file list (HTTP ${connection.responseCode})."
            }
            val response = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val entries = JSONArray(response)
            val files = buildList {
                for (index in 0 until entries.length()) {
                    currentCoroutineContext().ensureActive()
                    val entry = entries.getJSONObject(index)
                    if (entry.optString("type") != "file") continue
                    val path = entry.optString("path")
                    if (path == ".gitattributes") continue
                    add(SnapshotFile(path = path, size = entry.optLong("size", -1L)))
                }
            }
            validateManifest(files)
            return files
        } finally {
            connection.disconnect()
        }
    }

    private fun writeSnapshotManifest(directory: File, files: List<SnapshotFile>) {
        val manifest = JSONArray()
        files.forEach { file ->
            manifest.put(JSONObject().put("path", file.path).put("size", file.size))
        }
        File(directory, MANIFEST_FILE).writeText(manifest.toString())
    }

    private fun readSnapshotManifest(directory: File): List<SnapshotFile> {
        val manifestFile = File(directory, MANIFEST_FILE)
        check(manifestFile.isFile) { "The downloaded Kokoro snapshot manifest is missing." }
        val entries = JSONArray(manifestFile.readText())
        return buildList {
            for (index in 0 until entries.length()) {
                val entry = entries.getJSONObject(index)
                add(SnapshotFile(entry.getString("path"), entry.getLong("size")))
            }
        }
    }

    private suspend fun downloadFile(
        file: SnapshotFile,
        destination: File,
        completedBytes: Long,
        totalBytes: Long,
        onProgress: suspend (doneBytes: Long, totalBytes: Long) -> Unit,
    ) {
        val temporary = File(destination.parentFile, "${destination.name}.part")
        temporary.delete()
        val connection = openConnection(FILES_URL + Uri.encode(file.path, "/"))
        var installed = false
        try {
            connection.connect()
            check(connection.responseCode in 200..299) {
                "Could not download ${file.path} (HTTP ${connection.responseCode})."
            }
            connection.inputStream.use { input ->
                FileOutputStream(temporary).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var copied = 0L
                    var lastReportedBytes = 0L
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        copied += read
                        check(copied <= file.size) { "The downloaded ${file.path} is larger than expected." }
                        output.write(buffer, 0, read)
                        val doneBytes = completedBytes + copied
                        if (doneBytes - lastReportedBytes >= PROGRESS_STEP_BYTES) {
                            onProgress(doneBytes, totalBytes)
                            lastReportedBytes = doneBytes
                        }
                    }
                    output.fd.sync()
                    check(copied == file.size) { "The downloaded ${file.path} is incomplete." }
                }
            }
            check(temporary.renameTo(destination)) { "The downloaded ${file.path} could not be saved." }
            installed = true
        } finally {
            connection.disconnect()
            if (!installed) temporary.delete()
        }
    }

    private fun validateManifest(files: List<SnapshotFile>): Long {
        check(files.isNotEmpty() && files.size <= MAX_FILE_COUNT) {
            "The Kokoro model snapshot contains an unexpected number of files."
        }
        files.forEach { file ->
            validateRelativePath(file.path)
            check(file.size in 0L..MAX_FILE_BYTES) { "The Kokoro snapshot contains an oversized file." }
        }
        val paths = files.mapTo(hashSetOf(), SnapshotFile::path)
        check(paths.size == files.size) { "The Kokoro snapshot contains duplicate file paths." }
        check(paths.containsAll(requiredSnapshotPaths)) { "The Kokoro snapshot is missing required model assets." }
        check(files.any { it.path.startsWith("espeak-ng-data/lang/") } &&
            files.any { it.path.startsWith("espeak-ng-data/voices/") }
        ) { "The Kokoro snapshot does not contain the eSpeak language data." }

        val totalBytes = files.sumOf(SnapshotFile::size)
        check(totalBytes in 1L..MAX_SNAPSHOT_BYTES) { "The Kokoro model snapshot is larger than expected." }
        requiredMinimumBytes.forEach { (path, minimumBytes) ->
            val file = files.first { it.path == path }
            check(file.size >= minimumBytes) { "The Kokoro snapshot contains an incomplete $path." }
        }
        return totalBytes
    }

    private fun validateRequiredAssets(directory: File) {
        requiredMinimumBytes.forEach { (path, minimumBytes) ->
            val file = safeFile(directory, path)
            check(file.isFile && file.length() >= minimumBytes) {
                "The Kokoro snapshot is missing or has an incomplete $path."
            }
        }
        check(File(directory, "dict/pos_dict").isDirectory) { "The Kokoro dictionary files are incomplete." }
        check(File(directory, "espeak-ng-data/lang").isDirectory &&
            File(directory, "espeak-ng-data/voices").isDirectory
        ) { "The Kokoro eSpeak language data is incomplete." }
    }

    private fun safeFile(root: File, path: String): File {
        validateRelativePath(path)
        val canonicalRoot = root.canonicalFile
        val destination = File(canonicalRoot, path).canonicalFile
        check(destination.path.startsWith(canonicalRoot.path + File.separator)) {
            "The Kokoro snapshot contains an invalid file path."
        }
        return destination
    }

    private fun validateRelativePath(path: String) {
        check(path.isNotBlank() && !path.startsWith('/') && '\\' !in path &&
            path.split('/').none { it.isBlank() || it == "." || it == ".." }
        ) { "The Kokoro snapshot contains an invalid file path." }
    }

    private fun openConnection(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 60_000
            instanceFollowRedirects = true
            requestMethod = "GET"
        }

    private fun root(context: Context) = File(context.noBackupFilesDir, "speech-models")

    private data class SnapshotFile(val path: String, val size: Long)
}
