package com.muzrc.docscannermy.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Storan sejarah imbasan tempatan (tiada had padam 30 hari — pengguna kawal sepenuhnya).
 * Menyimpan salinan gambar yang telah diproses dalam filesDir/scans/ bersama teks OCR.
 */
class ScanHistoryStore(context: Context) {

    private val appContext = context.applicationContext
    private val scansDir = File(appContext.filesDir, "scans").apply { mkdirs() }
    private val indexFile = File(scansDir, "scans_index.json")
    private val lock = Any()

    private val _historyFlow = MutableStateFlow<List<ScanSessionItem>>(emptyList())
    val historyFlow: StateFlow<List<ScanSessionItem>> = _historyFlow.asStateFlow()

    suspend fun reload(): List<ScanSessionItem> = withContext(Dispatchers.IO) {
        val loaded = readIndexInternal()
        _historyFlow.value = loaded
        loaded
    }

    suspend fun saveSession(
        title: String,
        jpegPages: List<ByteArray>,
        extractedText: String,
        filterUsed: ImageFilterMode,
        savedGalleryUri: String? = null
    ): Result<ScanSessionItem> = withContext(Dispatchers.IO) {
        runCatching {
            require(jpegPages.isNotEmpty()) { "Tiada halaman imej untuk disimpan." }
            val sessionId = UUID.randomUUID().toString().take(12)
            val now = System.currentTimeMillis()
            val sessionFolder = File(scansDir, sessionId).apply { mkdirs() }

            val paths = mutableListOf<String>()
            jpegPages.forEachIndexed { index, bytes ->
                val imgFile = File(sessionFolder, "page_${index + 1}.jpg")
                FileOutputStream(imgFile, false).use { out ->
                    out.write(bytes)
                    out.flush()
                }
                paths.add(imgFile.absolutePath)
            }

            val item = ScanSessionItem(
                id = sessionId,
                title = title.trim().ifBlank { "Imbasan Dokumen" },
                imagePaths = paths,
                extractedText = extractedText.trim(),
                filterUsed = filterUsed,
                createdAtMillis = now,
                savedGalleryUri = savedGalleryUri
            )

            synchronized(lock) {
                val current = readIndexInternal().toMutableList()
                current.add(0, item)
                writeIndexInternal(current)
                _historyFlow.value = current
            }
            item
        }.onFailure { err ->
            AppErrorLogger.logError("HISTORY_STORE", "Gagal menyimpan sesi imbasan tempatan.", err)
        }
    }

    suspend fun updateSessionText(sessionId: String, newText: String): Boolean = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val current = readIndexInternal().toMutableList()
            val idx = current.indexOfFirst { it.id == sessionId }
            if (idx == -1) return@withContext false
            current[idx] = current[idx].copy(extractedText = newText.trim())
            writeIndexInternal(current)
            _historyFlow.value = current
            true
        }
    }

    suspend fun deleteSession(sessionId: String): Boolean = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val current = readIndexInternal().toMutableList()
            val removed = current.removeAll { it.id == sessionId }
            if (removed) {
                File(scansDir, sessionId).deleteRecursively()
                writeIndexInternal(current)
                _historyFlow.value = current
            }
            removed
        }
    }

    suspend fun clearAllHistory() = withContext(Dispatchers.IO) {
        synchronized(lock) {
            scansDir.listFiles()?.forEach { child ->
                if (child.isDirectory) child.deleteRecursively()
            }
            writeIndexInternal(emptyList())
            _historyFlow.value = emptyList()
        }
    }

    fun createExportFile(fileName: String): File {
        val dir = File(appContext.cacheDir, "exports").apply { mkdirs() }
        return File(dir, fileName)
    }

    fun getTotalStorageBytes(): Long {
        return runCatching {
            scansDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }.getOrDefault(0L)
    }

    private fun readIndexInternal(): List<ScanSessionItem> {
        if (!indexFile.exists() || indexFile.length() == 0L) return emptyList()
        return runCatching {
            val raw = indexFile.readText(Charsets.UTF_8)
            val arr = JSONArray(raw)
            val result = mutableListOf<ScanSessionItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").trim()
                if (id.isEmpty()) continue
                val pathsArr = obj.optJSONArray("imagePaths") ?: JSONArray()
                val validPaths = mutableListOf<String>()
                for (p in 0 until pathsArr.length()) {
                    val path = pathsArr.optString(p, "")
                    if (path.isNotBlank() && File(path).exists()) {
                        validPaths.add(path)
                    }
                }
                if (validPaths.isEmpty()) continue
                result.add(
                    ScanSessionItem(
                        id = id,
                        title = obj.optString("title", "Imbasan Dokumen"),
                        imagePaths = validPaths,
                        extractedText = obj.optString("extractedText", ""),
                        filterUsed = ImageFilterMode.fromName(obj.optString("filterUsed", null)),
                        createdAtMillis = obj.optLong("createdAtMillis", 0L),
                        savedGalleryUri = obj.optString("savedGalleryUri", "").takeIf { it.isNotBlank() }
                    )
                )
            }
            result.sortedByDescending { it.createdAtMillis }
        }.onFailure { err ->
            AppErrorLogger.logError("HISTORY_STORE", "Gagal membaca indeks sejarah imbasan.", err)
        }.getOrDefault(emptyList())
    }

    private fun writeIndexInternal(items: List<ScanSessionItem>) {
        runCatching {
            val arr = JSONArray()
            for (item in items) {
                val obj = JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("imagePaths", JSONArray(item.imagePaths))
                    put("extractedText", item.extractedText)
                    put("filterUsed", item.filterUsed.name)
                    put("createdAtMillis", item.createdAtMillis)
                    put("savedGalleryUri", item.savedGalleryUri.orEmpty())
                }
                arr.put(obj)
            }
            indexFile.writeText(arr.toString(2), Charsets.UTF_8)
        }.onFailure { err ->
            AppErrorLogger.logError("HISTORY_STORE", "Gagal menulis indeks sejarah imbasan.", err)
        }
    }
}
