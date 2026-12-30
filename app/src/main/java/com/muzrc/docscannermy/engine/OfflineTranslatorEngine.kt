package com.muzrc.docscannermy.engine

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.languageid.LanguageIdentificationOptions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import com.muzrc.docscannermy.data.AppErrorLogger
import com.muzrc.docscannermy.data.OfflineTranslateTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

sealed interface OfflineTranslateOutcome {
    data class Success(
        val translatedText: String,
        val sourceLangLabel: String,
        val targetLangLabel: String,
        val elapsedMs: Long
    ) : OfflineTranslateOutcome

    data class Failure(val userMessage: String) : OfflineTranslateOutcome
}

/**
 * Enjin Terjemahan Dokumen 100% Luar Talian (ML Kit On-Device Translation + Language ID):
 * - Tidak memerlukan kunci API BYOK atau bayaran.
 * - Mengesan bahasa sumber teks OCR secara automatik (Inggeris, Melayu, Indonesia, Cina, Jepun, Arab, dll.).
 * - Memuat turun pek bahasa (~30 MB) sekali sahaja pada penggunaan pertama, selepas itu berjalan 100% offline.
 */
object OfflineTranslatorEngine {

    suspend fun translateOffline(
        inputText: String,
        target: OfflineTranslateTarget
    ): OfflineTranslateOutcome = withContext(Dispatchers.IO) {
        val cleanText = inputText.trim()
        if (cleanText.isBlank()) {
            return@withContext OfflineTranslateOutcome.Failure("Tiada teks untuk diterjemahkan.")
        }

        val startMs = System.currentTimeMillis()
        val targetCode = when (target) {
            OfflineTranslateTarget.BM -> TranslateLanguage.MALAY
            OfflineTranslateTarget.EN -> TranslateLanguage.ENGLISH
        }

        val detectedTag = identifyLanguageTag(cleanText)
        val sourceCode = resolveSourceLanguage(detectedTag, targetCode)

        if (sourceCode == targetCode) {
            return@withContext OfflineTranslateOutcome.Success(
                translatedText = cleanText,
                sourceLangLabel = languageDisplayName(sourceCode),
                targetLangLabel = languageDisplayName(targetCode),
                elapsedMs = System.currentTimeMillis() - startMs
            )
        }

        val options = TranslatorOptions.Builder()
            .setSourceLanguage(sourceCode)
            .setTargetLanguage(targetCode)
            .build()
        val translator = Translation.getClient(options)

        try {
            // Benarkan muat turun model sekali sahaja melalui Wi-Fi atau data mudah alih apabila pengguna memilihnya
            val conditions = DownloadConditions.Builder().build()
            translator.downloadModelIfNeeded(conditions).await()

            // Terjemah mengikut perenggan supaya struktur baris dokumen kekal kemas
            val paragraphs = cleanText.split("\n")
            val translatedLines = mutableListOf<String>()
            for (line in paragraphs) {
                val trimmed = line.trim()
                if (trimmed.isEmpty()) {
                    translatedLines.add("")
                } else {
                    translatedLines.add(translator.translate(trimmed).await())
                }
            }

            OfflineTranslateOutcome.Success(
                translatedText = translatedLines.joinToString("\n"),
                sourceLangLabel = languageDisplayName(sourceCode),
                targetLangLabel = languageDisplayName(targetCode),
                elapsedMs = System.currentTimeMillis() - startMs
            )
        } catch (e: Exception) {
            AppErrorLogger.logError("OFFLINE_TRANSLATE", "Terjemahan offline gagal ($sourceCode -> $targetCode).", e)
            OfflineTranslateOutcome.Failure(
                "Gagal menterjemah secara offline. Pastikan sambungan internet tersedia sekali sahaja untuk memuat turun pek bahasa (${languageDisplayName(sourceCode)} -> ${languageDisplayName(targetCode)})."
            )
        } finally {
            runCatching { translator.close() }
        }
    }

    private suspend fun identifyLanguageTag(text: String): String {
        val identifier = LanguageIdentification.getClient(
            LanguageIdentificationOptions.Builder()
                .setConfidenceThreshold(0.35f)
                .build()
        )
        return try {
            identifier.identifyLanguage(text.take(600)).await()
        } catch (e: Exception) {
            AppErrorLogger.logWarn("OFFLINE_TRANSLATE", "Gagal mengesan bahasa secara automatik.", e)
            "und"
        } finally {
            runCatching { identifier.close() }
        }
    }

    private fun resolveSourceLanguage(detectedTag: String, targetCode: String): String {
        if (detectedTag != "und" && detectedTag.isNotBlank()) {
            val baseTag = detectedTag.substringBefore('-').lowercase()
            val mapped = TranslateLanguage.fromLanguageTag(baseTag)
            if (mapped != null) {
                return mapped
            }
        }
        return if (targetCode == TranslateLanguage.MALAY) {
            TranslateLanguage.ENGLISH
        } else {
            TranslateLanguage.MALAY
        }
    }

    private fun languageDisplayName(code: String): String = when (code) {
        TranslateLanguage.MALAY -> "Bahasa Melayu"
        TranslateLanguage.ENGLISH -> "Inggeris"
        TranslateLanguage.INDONESIAN -> "Indonesia"
        TranslateLanguage.CHINESE -> "Cina"
        TranslateLanguage.JAPANESE -> "Jepun"
        TranslateLanguage.KOREAN -> "Korea"
        TranslateLanguage.ARABIC -> "Arab"
        TranslateLanguage.THAI -> "Thai"
        TranslateLanguage.TAMIL -> "Tamil"
        else -> code.uppercase()
    }
}
